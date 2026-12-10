import { QueryClientProvider, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState, type PropsWithChildren } from "react";
import { getCurrentMember } from "../features/auth/api/session";
import { clearPrivateQueries, createQueryClient } from "../shared/api/queryClient";
import { removeRecoveryForMember } from "../shared/api/recovery";
import { SESSION_EXPIRED_EVENT } from "../shared/api/client";
import { SESSION_AUTHENTICATED_EVENT } from "../features/auth/sessionActions";
import { SessionContext, type SessionState } from "./sessionContext";

type AppProvidersProps = PropsWithChildren<{ queryClient?: QueryClient }>;

export function AppProviders({ children, queryClient }: AppProvidersProps) {
  const [ownedClient] = useState(() => queryClient ?? createQueryClient());
  return (
    <QueryClientProvider client={ownedClient}>
      <SessionProvider>{children}</SessionProvider>
    </QueryClientProvider>
  );
}

function SessionProvider({ children }: PropsWithChildren) {
  const queryClient = useQueryClient();
  const currentMemberId = useRef<string | null>(null);
  const [sessionExpired, setSessionExpired] = useState(false);
  const [sessionNotice, setSessionNotice] = useState<string>();
  const [cleanupError, setCleanupError] = useState<Error>();

  useEffect(() => {
    const handleExpiredSession = () => {
      const previousMemberId = currentMemberId.current;
      if (!previousMemberId) {
        return;
      }

      setSessionExpired(true);
      setSessionNotice("Your session expired. Sign in again to continue.");
      void (async () => {
        await queryClient.cancelQueries({ queryKey: ["session"], exact: true });
        await clearPrivateQueries(queryClient);
        currentMemberId.current = null;
        queryClient.setQueryData(["session"], null);
        removeRecoveryForMember(previousMemberId);
      })().catch((error: unknown) => {
        setCleanupError(error instanceof Error ? error : new Error("Unable to clear expired session data."));
      });
    };
    const handleAuthenticatedSession = () => {
      setSessionExpired(false);
      setSessionNotice(undefined);
      setCleanupError(undefined);
    };

    window.addEventListener(SESSION_EXPIRED_EVENT, handleExpiredSession);
    window.addEventListener(SESSION_AUTHENTICATED_EVENT, handleAuthenticatedSession);
    return () => {
      window.removeEventListener(SESSION_EXPIRED_EVENT, handleExpiredSession);
      window.removeEventListener(SESSION_AUTHENTICATED_EVENT, handleAuthenticatedSession);
    };
  }, [queryClient]);

  const sessionQuery = useQuery({
    queryKey: ["session"],
    queryFn: async ({ signal }) => {
      const member = await getCurrentMember(signal);
      const nextMemberId = member?.id ?? null;
      if (currentMemberId.current !== nextMemberId) {
        const previousMemberId = currentMemberId.current;
        await clearPrivateQueries(queryClient);
        if (previousMemberId) {
          removeRecoveryForMember(previousMemberId);
        }
        currentMemberId.current = nextMemberId;
      }
      return member;
    },
  });

  let state: SessionState;
  if (cleanupError) {
    state = { status: "error", error: cleanupError };
  } else if (sessionExpired) {
    state = { status: "guest", notice: sessionNotice };
  } else if (sessionQuery.isPending) {
    state = { status: "loading" };
  } else if (sessionQuery.error) {
    state = {
      status: "error",
      error: sessionQuery.error instanceof Error
        ? sessionQuery.error
        : new Error("Unable to verify the current session."),
    };
  } else if (sessionQuery.data) {
    state = { status: "member", member: sessionQuery.data };
  } else {
    state = { status: "guest" };
  }

  return <SessionContext.Provider value={state}>{children}</SessionContext.Provider>;
}
