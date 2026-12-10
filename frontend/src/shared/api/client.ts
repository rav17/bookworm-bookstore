import createClient from "openapi-fetch";
import type { paths } from "./schema";
import { ensureCsrfToken } from "./csrf";

const unsafeMethods = new Set(["POST", "PUT", "PATCH", "DELETE"]);
export const SESSION_EXPIRED_EVENT = "bookworm:session-expired";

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
  onResponse({ request, response }) {
    const path = new URL(request.url).pathname;
    const isPublicAuthenticationRequest = [
      "/api/v1/auth/session",
      "/api/v1/csrf",
      "/api/v1/members",
      "/api/v1/members/me",
    ].includes(path);
    if (response.status === 401 && !isPublicAuthenticationRequest) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
    }
    return response;
  },
});
