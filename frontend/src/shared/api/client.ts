import createClient from "openapi-fetch";
import type { paths } from "./schema";
import { ensureCsrfToken } from "./csrf";

const unsafeMethods = new Set(["POST", "PUT", "PATCH", "DELETE"]);

export const api = createClient<paths>({
  baseUrl: window.location.origin,
  credentials: "include",
  // Resolve fetch per call so runtime instrumentation (for example MSW in tests) is honoured.
  fetch: (request) => globalThis.fetch(request),
});

api.use({
  async onRequest({ request }) {
    if (unsafeMethods.has(request.method.toUpperCase())) {
      request.headers.set("X-XSRF-TOKEN", await ensureCsrfToken(request.signal));
    }
    return request;
  },
});
