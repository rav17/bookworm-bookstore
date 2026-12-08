import type { components } from "./schema";

export type ProblemDetails = components["schemas"]["Problem"];

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem?: ProblemDetails,
  ) {
    super(problem?.detail ?? problem?.title ?? `Request failed with status ${status}.`);
    this.name = "ApiError";
  }
}

export function toApiError(status: number, value: unknown): ApiError {
  return new ApiError(status, isProblemDetails(value) ? value : undefined);
}

export function requireApiData<T>(result: {
  data?: T;
  error?: unknown;
  response: Response;
}): T {
  if (!result.response.ok) {
    throw toApiError(result.response.status, result.error);
  }
  if (result.data === undefined) {
    throw new Error(`Expected a response body for HTTP ${result.response.status}.`);
  }
  return result.data;
}

export function getErrorMessage(error: unknown): string {
  if (error instanceof Error) {
    return error.message;
  }
  return "The request could not be completed.";
}

export function isNotFoundError(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404;
}

export interface ErrorDescription {
  title: string;
  message: string;
  retryable: boolean;
}

export function describeError(error: unknown): ErrorDescription {
  if (error instanceof ApiError) {
    const detail = error.problem?.detail;
    switch (error.status) {
      case 400:
        return { title: "Check your request", message: detail ?? "Some values were not accepted.", retryable: false };
      case 401:
        return { title: "Sign-in required", message: "Your session is not signed in or has expired.", retryable: false };
      case 403:
        return { title: "Access denied", message: "You do not have access to this information.", retryable: false };
      case 404:
        return { title: "Not found", message: detail ?? "The requested item could not be found.", retryable: false };
      case 409:
        return { title: "Request not accepted", message: detail ?? "The request conflicts with the current state.", retryable: false };
      case 429:
        return { title: "Too many requests", message: "Please wait a moment before trying again.", retryable: true };
      case 503:
        return { title: "Service unavailable", message: "Book Worm is temporarily unavailable. Please try again shortly.", retryable: true };
      default:
        return { title: "Something went wrong", message: "The request could not be completed.", retryable: error.status >= 500 };
    }
  }
  if (error instanceof TypeError) {
    return {
      title: "Connection problem",
      message: "Book Worm could not be reached. Check your connection and try again.",
      retryable: true,
    };
  }
  return { title: "Something went wrong", message: "The request could not be completed.", retryable: true };
}

function isProblemDetails(value: unknown): value is ProblemDetails {
  return (
    typeof value === "object" &&
    value !== null &&
    "title" in value &&
    typeof value.title === "string" &&
    "status" in value &&
    typeof value.status === "number" &&
    "code" in value &&
    typeof value.code === "string" &&
    "correlationId" in value &&
    typeof value.correlationId === "string" &&
    "type" in value &&
    typeof value.type === "string"
  );
}
