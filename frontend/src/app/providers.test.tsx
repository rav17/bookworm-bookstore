import { http, HttpResponse } from "msw";
import { render, screen, waitFor } from "@testing-library/react";
import { act } from "react";
import { SESSION_EXPIRED_EVENT } from "../shared/api/client";
import { createQueryClient } from "../shared/api/queryClient";
import { expect, it } from "vitest";
import { server } from "../test/server";
import { AppProviders } from "./providers";
import { useSession } from "./sessionContext";

const memberA = {
  id: "10000000-0000-0000-0000-000000000001",
  username: "member-a",
};
const memberB = {
  id: "10000000-0000-0000-0000-000000000002",
  username: "member-b",
};

function SessionProbe() {
  const session = useSession();
  return (
    <>
      <p>{session.status === "member" ? session.member.username : session.status}</p>
      {session.status === "guest" && session.notice ? <p role="status">{session.notice}</p> : null}
    </>
  );
}

it("bootstraps a guest session from the server without hiding unexpected errors", async () => {
  server.use(
    http.get("*/api/v1/members/me", () => HttpResponse.json(
      {
        type: "about:blank",
        title: "Authentication Required",
        status: 401,
        code: "AUTHENTICATION_REQUIRED",
        correlationId: "trace-guest",
      },
      { status: 401 },
    )),
  );

  render(
    <AppProviders>
      <SessionProbe />
    </AppProviders>,
  );

  await waitFor(() => expect(screen.getByText("guest")).toBeInTheDocument());
});

it("clears private data and prompts for sign-in when a protected request expires", async () => {
  server.use(
    http.get("*/api/v1/members/me", () => HttpResponse.json(memberA)),
  );
  const queryClient = createQueryClient();

  render(
    <AppProviders queryClient={queryClient}>
      <SessionProbe />
    </AppProviders>,
  );

  await waitFor(() => expect(screen.getByText(memberA.username)).toBeInTheDocument());
  await queryClient.fetchQuery({
    queryKey: ["private", "expired-session"],
    queryFn: async () => "member A data",
    meta: { private: true },
  });

  act(() => {
    window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
  });

  expect(await screen.findByRole("status")).toHaveTextContent(
    "Your session expired. Sign in again to continue.",
  );
  await waitFor(() => {
    expect(queryClient.getQueryCache().find({ queryKey: ["private", "expired-session"] })).toBeUndefined();
  });
});

it("cancels private requests and clears cached data before rendering another member", async () => {
  let currentMember = memberA;
  server.use(
    http.get("*/api/v1/members/me", () => HttpResponse.json(currentMember)),
  );
  const queryClient = createQueryClient();

  render(
    <AppProviders queryClient={queryClient}>
      <SessionProbe />
    </AppProviders>,
  );

  await waitFor(() => expect(screen.getByText(memberA.username)).toBeInTheDocument());
  await queryClient.fetchQuery({
    queryKey: ["private", "cached"],
    queryFn: async () => "member A data",
    meta: { private: true },
  });

  let markStarted: (() => void) | undefined;
  let resolvePending: ((value: string) => void) | undefined;
  let wasAborted = false;
  const pendingStarted = new Promise<void>((resolve) => {
    markStarted = resolve;
  });
  const response = new Promise<string>((resolve) => {
    resolvePending = resolve;
  });
  const pendingRequest = queryClient.fetchQuery({
    queryKey: ["private", "pending"],
    queryFn: async ({ signal }) => {
      signal.addEventListener("abort", () => {
        wasAborted = true;
      }, { once: true });
      markStarted?.();
      return response;
    },
    meta: { private: true },
  }).catch(() => undefined);
  await pendingStarted;

  await act(async () => {
    currentMember = memberB;
    await queryClient.invalidateQueries({ queryKey: ["session"] });
  });
  await waitFor(() => expect(screen.getByText(memberB.username)).toBeInTheDocument());

  expect(wasAborted).toBe(true);
  expect(queryClient.getQueryData(["private", "cached"])).toBeUndefined();
  expect(queryClient.getQueryCache().find({ queryKey: ["private", "pending"] })).toBeUndefined();

  resolvePending?.("late member A response");
  await pendingRequest;
  expect(queryClient.getQueryData(["private", "pending"])).toBeUndefined();
});
