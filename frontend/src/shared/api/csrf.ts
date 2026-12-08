import { ApiError } from "./errors";

const cookieName = "XSRF-TOKEN";

export function readCsrfCookie(): string | null {
  if (typeof document === "undefined") {
    throw new Error("CSRF cookies are available only in a browser context.");
  }

  const cookie = document.cookie
    .split(";")
    .map((part) => part.trim())
    .find((part) => part.startsWith(`${cookieName}=`));

  if (!cookie) {
    return null;
  }

  const value = cookie.slice(cookieName.length + 1);
  if (!value) {
    return null;
  }

  try {
    return decodeURIComponent(value);
  } catch {
    throw new Error("The XSRF-TOKEN cookie is malformed.");
  }
}

export async function ensureCsrfToken(signal?: AbortSignal): Promise<string> {
  const existing = readCsrfCookie();
  if (existing) {
    return existing;
  }

  const response = await fetch(new URL("/api/v1/csrf", window.location.origin), {
    method: "GET",
    credentials: "include",
    signal,
  });
  if (!response.ok) {
    throw new ApiError(response.status);
  }

  const token = readCsrfCookie();
  if (!token) {
    throw new Error("CSRF bootstrap did not issue an XSRF-TOKEN cookie.");
  }
  return token;
}
