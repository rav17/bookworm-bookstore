import { http, HttpResponse } from "msw";
import { expect, it } from "vitest";
import { server } from "../../test/server";
import { api } from "./client";

const formatId = "60000000-0000-0000-0000-000000000001";

it("bootstraps the readable CSRF cookie before unsafe requests", async () => {
  document.cookie = "XSRF-TOKEN=; Path=/";
  let bootstrapCalls = 0;
  let receivedHeader: string | null = null;

  server.use(
    http.get("*/api/v1/csrf", () => {
      bootstrapCalls += 1;
      document.cookie = "XSRF-TOKEN=csrf-test-value; Path=/";
      return new HttpResponse(null, { status: 204 });
    }),
    http.put("*/api/v1/cart/items/:bookFormatId", ({ request }) => {
      receivedHeader = request.headers.get("X-XSRF-TOKEN");
      return HttpResponse.json({});
    }),
  );

  await api.PUT("/api/v1/cart/items/{bookFormatId}", {
    params: { path: { bookFormatId: formatId } },
    body: { quantity: 1 },
  });

  expect(bootstrapCalls).toBe(1);
  expect(receivedHeader).toBe("csrf-test-value");
});

it("rejects unsafe requests when CSRF bootstrap does not issue a cookie", async () => {
  document.cookie = "XSRF-TOKEN=; Path=/";
  server.use(
    http.get("*/api/v1/csrf", () => new HttpResponse(null, { status: 204 })),
  );

  await expect(
    api.PUT("/api/v1/cart/items/{bookFormatId}", {
      params: { path: { bookFormatId: formatId } },
      body: { quantity: 1 },
    }),
  ).rejects.toThrow("CSRF bootstrap did not issue an XSRF-TOKEN cookie.");
});
