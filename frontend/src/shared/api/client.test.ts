import { http, HttpResponse } from "msw";
import { expect, it, vi } from "vitest";
import { problem } from "../../test/fixtures";
import { server } from "../../test/server";
import { api, SESSION_EXPIRED_EVENT } from "./client";
import { toApiError } from "./errors";

const bookId = "40000000-0000-0000-0000-000000000001";

it("sends same-origin session credentials and propagates abort signals", async () => {
  const controller = new AbortController();
  const fetchSpy = vi.spyOn(globalThis, "fetch");
  let markRequestReceived: (() => void) | undefined;
  const requestReceived = new Promise<void>((resolve) => {
    markRequestReceived = resolve;
  });

  server.use(
    http.get("*/api/v1/books/:bookId", async ({ request }) => {
      markRequestReceived?.();
      await new Promise<void>((resolve) => {
        request.signal.addEventListener("abort", () => resolve(), { once: true });
      });
      return new HttpResponse(null, { status: 499 });
    }),
  );

  const pendingRequest = api.GET("/api/v1/books/{bookId}", {
    params: { path: { bookId } },
    signal: controller.signal,
  });
  await requestReceived;
  controller.abort();

  await expect(pendingRequest).rejects.toMatchObject({ name: "AbortError" });
  // MSW reconstructs intercepted requests and drops credentials, so assert on the request the client sent.
  const sentRequest = fetchSpy.mock.calls[0]?.[0];
  expect(sentRequest).toBeInstanceOf(Request);
  const request = sentRequest as Request;
  expect(new URL(request.url).origin).toBe(window.location.origin);
  expect(request.credentials).toBe("include");
  expect(request.signal.aborted).toBe(true);
});

it("converts typed Problem Details into an explicit API error", () => {
  const error = toApiError(404, {
    type: "about:blank",
    title: "Not Found",
    status: 404,
    detail: "The requested book was not found.",
    code: "NOT_FOUND",
    correlationId: "trace-123",
  });

  expect(error.status).toBe(404);
  expect(error.problem?.code).toBe("NOT_FOUND");
  expect(error.message).toBe("The requested book was not found.");
});

it("dispatches session expiry for a protected API response but preserves the response", async () => {
  let expired = false;
  const onExpired = () => {
    expired = true;
  };
  window.addEventListener(SESSION_EXPIRED_EVENT, onExpired, { once: true });
  server.use(
    http.get("*/api/v1/cart", () => HttpResponse.json(
      problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"),
      { status: 401 },
    )),
  );

  const result = await api.GET("/api/v1/cart");

  expect(result.response.status).toBe(401);
  expect(expired).toBe(true);
});
