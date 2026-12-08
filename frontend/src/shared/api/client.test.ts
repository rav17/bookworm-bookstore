import { http, HttpResponse } from "msw";
import { expect, it, vi } from "vitest";
import { server } from "../../test/server";
import { api } from "./client";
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
