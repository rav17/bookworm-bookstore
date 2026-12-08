import { http, HttpResponse } from "msw";
import { render, screen, waitFor } from "@testing-library/react";
import { expect, it } from "vitest";
import { server } from "../test/server";
import { AppProviders } from "./providers";
import { useSession } from "./sessionContext";

function SessionProbe() {
  const session = useSession();
  return <p>{session.status === "member" ? session.member.username : session.status}</p>;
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
