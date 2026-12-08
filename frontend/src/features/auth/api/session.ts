import { api } from "../../../shared/api/client";
import { requireApiData } from "../../../shared/api/errors";
import type { components } from "../../../shared/api/schema";

export type MemberProfile = components["schemas"]["MemberProfile"];

export async function getCurrentMember(signal?: AbortSignal): Promise<MemberProfile | null> {
  const result = await api.GET("/api/v1/members/me", { signal });
  if (result.response.status === 401) {
    return null;
  }
  return requireApiData(result);
}
