import { createContext, useContext } from "react";
import type { MemberProfile } from "../features/auth/api/session";

export type SessionState =
  | { status: "loading" }
  | { status: "guest"; notice?: string }
  | { status: "member"; member: MemberProfile }
  | { status: "error"; error: Error };

export const SessionContext = createContext<SessionState | null>(null);

export function useSession(): SessionState {
  const session = useContext(SessionContext);
  if (!session) {
    throw new Error("useSession must be used inside AppProviders.");
  }
  return session;
}
