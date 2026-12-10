import { api } from "../../../shared/api/client";
import { requireApiData, toApiError } from "../../../shared/api/errors";
import type { components } from "../../../shared/api/schema";

export type MemberProfile = components["schemas"]["MemberProfile"];
export type RegisterMemberRequest = components["schemas"]["RegisterMemberRequest"];
export type CreateSessionRequest = components["schemas"]["CreateSessionRequest"];

export async function registerMember(input: RegisterMemberRequest): Promise<MemberProfile> {
  return requireApiData(await api.POST("/api/v1/members", { body: input }));
}

export async function signInMember(input: CreateSessionRequest): Promise<MemberProfile> {
  return requireApiData(await api.POST("/api/v1/auth/session", { body: input }));
}

export async function signOutMember(): Promise<void> {
  const result = await api.POST("/api/v1/auth/logout");
  if (!result.response.ok) {
    const retryAfter = result.response.headers.get("Retry-After");
    const retryAfterSeconds = retryAfter && /^\d+$/.test(retryAfter) ? Number(retryAfter) : undefined;
    throw toApiError(result.response.status, result.error, retryAfterSeconds);
  }
  if (result.response.status !== 204) {
    throw new Error(`Expected HTTP 204 when signing out; received ${result.response.status}.`);
  }
}
