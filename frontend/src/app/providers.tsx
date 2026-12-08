import { QueryClientProvider, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { useRef, useState, type PropsWithChildren } from "react";
import { getCurrentMember } from "../features/auth/api/session";
import { clearPrivateQueries, createQueryClient } from "../shared/api/queryClient";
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
  const sessionQuery = useQuery({
    queryKey: ["session"],
    queryFn: async ({ signal }) => {
      const member = await getCurrentMember(signal);
      const nextMemberId = member?.id ?? null;
      if (currentMemberId.current !== nextMemberId) {
        await clearPrivateQueries(queryClient);
        currentMemberId.current = nextMemberId;
      }
      return member;
    },
  });

  let state: SessionState;
  if (sessionQuery.isPending) {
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
