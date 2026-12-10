import type { QueryClient } from "@tanstack/react-query";
import { cartKeys } from "../cart";
import { removeRecoveryForMember } from "../../shared/api/recovery";
import { clearPrivateQueries } from "../../shared/api/queryClient";
import type { MemberProfile } from "./api/auth";
import { signOutMember } from "./api/auth";

export const SESSION_AUTHENTICATED_EVENT = "bookworm:session-authenticated";

export async function confirmSignedInMember(queryClient: QueryClient, expectedMemberId: string): Promise<void> {
  await queryClient.invalidateQueries({ queryKey: ["session"], exact: true });
  const currentMember = queryClient.getQueryData<MemberProfile | null>(["session"]);
  if (!currentMember || currentMember.id !== expectedMemberId) {
    throw new Error("The server session could not be confirmed. Please try signing in again.");
  }

  await queryClient.invalidateQueries({ queryKey: cartKeys.cart, exact: true });
  window.dispatchEvent(new Event(SESSION_AUTHENTICATED_EVENT));
}

export async function signOutSession(queryClient: QueryClient, memberId: string): Promise<void> {
  await signOutMember();
  await clearPrivateQueries(queryClient);
  queryClient.setQueryData(["session"], null);

  let recoveryError: unknown;
  try {
    removeRecoveryForMember(memberId);
  } catch (error) {
    recoveryError = error;
  }

  await queryClient.invalidateQueries({ queryKey: ["session"], exact: true });
  if (recoveryError) {
    throw recoveryError;
  }
}
