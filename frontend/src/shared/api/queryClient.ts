import { QueryClient } from "@tanstack/react-query";

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        staleTime: 30_000,
        refetchOnWindowFocus: false,
      },
      mutations: {
        retry: false,
      },
    },
  });
}

export async function clearPrivateQueries(client: QueryClient): Promise<void> {
  const isPrivateQuery = (query: { meta?: Record<string, unknown> }): boolean =>
    query.meta?.private === true;

  await client.cancelQueries({ predicate: isPrivateQuery });
  client.removeQueries({ predicate: isPrivateQuery });
}
