import { useQuery } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { UUID } from "../../shared/api/recovery";

export const orderKeys = {
  all: (memberId: UUID) => ["member", memberId, "orders"] as const,
  history: (memberId: UUID, page: number, size: number) =>
    [...orderKeys.all(memberId), { page, size }] as const,
  detail: (memberId: UUID, orderId: UUID) => [...orderKeys.all(memberId), orderId] as const,
};

export function useMemberOrders(memberId: UUID, page: number, size: number) {
  return useQuery({
    queryKey: orderKeys.history(memberId, page, size),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/orders", {
        params: { query: { page, size } },
        signal,
      })),
    meta: { private: true },
  });
}

export function memberOrderQueryOptions(memberId: UUID, orderId: UUID) {
  return {
    queryKey: orderKeys.detail(memberId, orderId),
    queryFn: async ({ signal }: { signal: AbortSignal }) =>
      requireApiData(
        await api.GET("/api/v1/orders/{orderId}", {
          params: { path: { orderId } },
          signal,
        }),
      ),
    meta: { private: true },
  };
}

export function useMemberOrder(memberId: UUID, orderId: UUID) {
  return useQuery(memberOrderQueryOptions(memberId, orderId));
}
