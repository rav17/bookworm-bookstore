import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { QueryClient, QueryKey } from "@tanstack/react-query";
import type { MemberProfile } from "../auth/api/session";
import { api } from "../../shared/api/client";
import { isNotFoundError, requireApiData } from "../../shared/api/errors";
import type { components } from "../../shared/api/schema";
import type { RecoveryOperation, UUID } from "../../shared/api/recovery";
import { orderKeys } from "./ordersApi";

type CancelOrderOperation = Extract<RecoveryOperation, { kind: "cancel-order" }>;
type RequestReturnOperation = Extract<RecoveryOperation, { kind: "request-return" }>;

export const orderLifecycleKeys = {
  cancellation: (memberId: UUID, orderId: UUID) =>
    [...orderKeys.detail(memberId, orderId), "cancellation"] as const,
  returns: (memberId: UUID, orderId: UUID) =>
    [...orderKeys.detail(memberId, orderId), "returns"] as const,
};

export function useOrderCancellation(memberId: UUID, orderId: UUID, enabled = true) {
  return useQuery({
    queryKey: orderLifecycleKeys.cancellation(memberId, orderId),
    queryFn: async ({ signal }) => {
      try {
        return requireApiData(await api.GET("/api/v1/orders/{orderId}/cancellation", {
          params: { path: { orderId } },
          signal,
        }));
      } catch (error) {
        if (!isNotFoundError(error)) {
          throw error;
        }
        requireApiData(await api.GET("/api/v1/orders/{orderId}", {
          params: { path: { orderId } },
          signal,
        }));
        return null;
      }
    },
    enabled,
    meta: { private: true },
  });
}

export function useOrderReturns(memberId: UUID, orderId: UUID, enabled = true) {
  return useQuery({
    queryKey: orderLifecycleKeys.returns(memberId, orderId),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/orders/{orderId}/returns", {
        params: { path: { orderId } },
        signal,
      })),
    enabled,
    meta: { private: true },
  });
}

export function useCancelOrder(memberId: UUID, orderId: UUID) {
  const queryClient = useQueryClient();
  return useMutation({
    onMutate: () => captureLifecycleScope(queryClient, memberId, orderLifecycleKeys.cancellation(memberId, orderId)),
    mutationFn: async (operation: CancelOrderOperation) => {
      if (operation.orderId !== orderId) {
        throw new Error("The cancellation recovery operation belongs to a different order.");
      }
      return requireApiData(await api.POST("/api/v1/orders/{orderId}/cancellation", {
        params: {
          path: { orderId },
          header: { "Idempotency-Key": `"${operation.key}"` },
        },
      }));
    },
    onSuccess: (cancellation, _operation, isCurrent) => {
      if (!isCurrent?.()) {
        return;
      }
      queryClient.setQueryData(
        orderLifecycleKeys.cancellation(memberId, orderId),
        cancellation,
      );
    },
    onSettled: async (_data, _error, _operation, isCurrent) => {
      if (isCurrent?.()) {
        await queryClient.invalidateQueries({ queryKey: orderKeys.all(memberId) });
      }
    },
  });
}

export function useRequestReturn(memberId: UUID, orderId: UUID) {
  const queryClient = useQueryClient();
  return useMutation({
    onMutate: () => captureLifecycleScope(queryClient, memberId, orderLifecycleKeys.returns(memberId, orderId)),
    mutationFn: async (operation: RequestReturnOperation) => {
      if (operation.orderId !== orderId) {
        throw new Error("The return recovery operation belongs to a different order.");
      }
      return requireApiData(await api.POST("/api/v1/orders/{orderId}/returns", {
        params: {
          path: { orderId },
          header: { "Idempotency-Key": `"${operation.key}"` },
        },
        body: { reason: operation.reason, lines: operation.lines },
      }));
    },
    onSuccess: (createdReturn, _operation, isCurrent) => {
      if (!isCurrent?.()) {
        return;
      }
      queryClient.setQueryData<components["schemas"]["OrderReturnPage"]>(
        orderLifecycleKeys.returns(memberId, orderId),
        (current) => ({
          items: [
            ...(current?.items.filter((item) => item.id !== createdReturn.id) ?? []),
            createdReturn,
          ],
        }),
      );
    },
    onSettled: async (_data, _error, _operation, isCurrent) => {
      if (isCurrent?.()) {
        await queryClient.invalidateQueries({ queryKey: orderKeys.all(memberId) });
      }
    },
  });
}

function captureLifecycleScope(queryClient: QueryClient, memberId: UUID, queryKey: QueryKey) {
  const query = queryClient.getQueryCache().find({ queryKey, exact: true });
  // Session cleanup removes this query; a late mutation must not recreate it.
  return () => query?.meta?.private === true &&
    queryClient.getQueryCache().find({ queryKey, exact: true }) === query &&
    queryClient.getQueryData<MemberProfile | null>(["session"])?.id === memberId;
}
