import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { PropsWithChildren } from "react";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it } from "vitest";
import { server } from "../../test/server";
import { clearPrivateQueries } from "../../shared/api/queryClient";
import type { components } from "../../shared/api/schema";
import {
  orderLifecycleKeys,
  useCancelOrder,
  useOrderCancellation,
  useOrderReturns,
  useRequestReturn,
} from "./orderLifecycleApi";
import { orderKeys } from "./ordersApi";

const memberId = "10000000-0000-0000-0000-000000000001";
const orderId = "30000000-0000-0000-0000-000000000001";
const operationKey = "20000000-0000-0000-0000-000000000001";
const formatId = "40000000-0000-0000-0000-000000000001";
const order = {
  id: orderId,
  placedAt: "2025-01-01T10:00:00Z",
  expiresAt: "2025-01-01T10:15:00Z",
  status: "CONFIRMED",
  items: [],
  totals: {},
  currency: "INR",
  statusHistory: [],
};
const cancellation: components["schemas"]["OrderCancellation"] = {
  orderId,
  status: "CANCELLED",
  acceptedAt: "2025-01-02T10:00:00Z",
  refundStatus: "PENDING",
  refundAmount: 1200,
  currencyCode: "INR",
};
const returnRequest: components["schemas"]["OrderReturn"] = {
  id: "50000000-0000-0000-0000-000000000001",
  orderId,
  reason: "DAMAGED",
  status: "REQUESTED",
  requestedAt: "2025-01-02T10:00:00Z",
  lines: [{ bookFormatId: formatId, requestedQuantity: 1 }],
  returnShipmentInstructions: "Use the supplied return instructions.",
  refundStatus: "NOT_STARTED",
};

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=test-csrf-token; Path=/";
});

function setupHook() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  queryClient.setQueryData(["session"], { id: memberId, username: "reader" });
  const wrapper = ({ children }: PropsWithChildren) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  return { queryClient, wrapper };
}

describe("order lifecycle API", () => {
  it("treats a cancellation 404 as absence only after an owner-scoped order read succeeds", async () => {
    const calls: string[] = [];
    server.use(
      http.get("*/api/v1/orders/:orderId/cancellation", ({ request }) => {
        calls.push(new URL(request.url).pathname);
        return HttpResponse.json({ title: "Not Found", status: 404 }, { status: 404 });
      }),
      http.get("*/api/v1/orders/:orderId", ({ request }) => {
        calls.push(new URL(request.url).pathname);
        return HttpResponse.json(order);
      }),
    );
    const { queryClient, wrapper } = setupHook();
    const { result } = renderHook(() => useOrderCancellation(memberId, orderId), { wrapper });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));

    expect(result.current.data).toBeNull();
    expect(calls).toEqual([
      `/api/v1/orders/${orderId}/cancellation`,
      `/api/v1/orders/${orderId}`,
    ]);
    expect(queryClient.getQueryCache().find({
      queryKey: orderLifecycleKeys.cancellation(memberId, orderId),
    })?.meta?.private).toBe(true);
    queryClient.clear();
  });

  it("does not mistake an inaccessible order for a missing cancellation", async () => {
    server.use(
      http.get("*/api/v1/orders/:orderId/cancellation", () =>
        HttpResponse.json({ title: "Not Found", status: 404 }, { status: 404 })),
      http.get("*/api/v1/orders/:orderId", () =>
        HttpResponse.json({ title: "Not Found", status: 404 }, { status: 404 })),
    );
    const { queryClient, wrapper } = setupHook();
    const { result } = renderHook(() => useOrderCancellation(memberId, orderId), { wrapper });

    await waitFor(() => expect(result.current.isError).toBe(true));

    expect(result.current.data).toBeUndefined();
    queryClient.clear();
  });

  it("loads private return progress and submits cancellation with the quoted idempotency key", async () => {
    let receivedKey: string | null = null;
    server.use(
      http.get("*/api/v1/orders/:orderId/cancellation", () => HttpResponse.json(cancellation)),
      http.post("*/api/v1/orders/:orderId/cancellation", ({ request }) => {
        receivedKey = request.headers.get("Idempotency-Key");
        return HttpResponse.json(cancellation);
      }),
      http.get("*/api/v1/orders/:orderId/returns", () => HttpResponse.json({ items: [returnRequest] })),
    );
    const { queryClient, wrapper } = setupHook();
    const memberOrderKey = orderKeys.detail(memberId, orderId);
    const memberHistoryKey = orderKeys.history(memberId, 0, 20);
    const unrelatedOrderKey = orderKeys.detail("10000000-0000-0000-0000-000000000002", orderId);
    queryClient.setQueryData(memberOrderKey, { id: orderId });
    queryClient.setQueryData(memberHistoryKey, { items: [] });
    queryClient.setQueryData(unrelatedOrderKey, { id: orderId });
    const returns = renderHook(() => useOrderReturns(memberId, orderId), { wrapper });
    const cancellationRead = renderHook(() => useOrderCancellation(memberId, orderId), { wrapper });
    const cancel = renderHook(() => useCancelOrder(memberId, orderId), { wrapper });

    await waitFor(() => expect(returns.result.current.isSuccess).toBe(true));
    await waitFor(() => expect(cancellationRead.result.current.isSuccess).toBe(true));
    await act(async () => {
      await cancel.result.current.mutateAsync({
        kind: "cancel-order",
        key: operationKey,
        orderId,
      });
    });

    expect(returns.result.current.data?.items).toEqual([returnRequest]);
    expect(receivedKey).toBe(`"${operationKey}"`);
    expect(queryClient.getQueryCache().find({
      queryKey: orderLifecycleKeys.returns(memberId, orderId),
    })?.meta?.private).toBe(true);
    expect(queryClient.getQueryState(memberOrderKey)?.isInvalidated).toBe(true);
    expect(queryClient.getQueryState(memberHistoryKey)?.isInvalidated).toBe(true);
    expect(queryClient.getQueryState(unrelatedOrderKey)?.isInvalidated).toBe(false);
    queryClient.clear();
  });

  it("submits a return with the exact persisted reason and selected lines", async () => {
    let receivedKey: string | null = null;
    let receivedBody: unknown;
    server.use(
      http.get("*/api/v1/orders/:orderId/returns", () => HttpResponse.json({ items: [] })),
      http.post("*/api/v1/orders/:orderId/returns", async ({ request }) => {
        receivedKey = request.headers.get("Idempotency-Key");
        receivedBody = await request.json();
        return HttpResponse.json(returnRequest, { status: 201 });
      }),
    );
    const { queryClient, wrapper } = setupHook();
    const memberOrderKey = orderKeys.detail(memberId, orderId);
    const unrelatedOrderKey = orderKeys.detail("10000000-0000-0000-0000-000000000002", orderId);
    queryClient.setQueryData(memberOrderKey, { id: orderId });
    queryClient.setQueryData(unrelatedOrderKey, { id: orderId });
    const returns = renderHook(() => useOrderReturns(memberId, orderId), { wrapper });
    const { result } = renderHook(() => useRequestReturn(memberId, orderId), { wrapper });
    await waitFor(() => expect(returns.result.current.isSuccess).toBe(true));

    await act(async () => {
      await result.current.mutateAsync({
        kind: "request-return",
        key: operationKey,
        orderId,
        reason: "DAMAGED",
        lines: [{ bookFormatId: formatId, quantity: 1 }],
      });
    });

    expect(receivedKey).toBe(`"${operationKey}"`);
    expect(receivedBody).toEqual({
      reason: "DAMAGED",
      lines: [{ bookFormatId: formatId, quantity: 1 }],
    });
    expect(queryClient.getQueryState(memberOrderKey)?.isInvalidated).toBe(true);
    expect(queryClient.getQueryState(unrelatedOrderKey)?.isInvalidated).toBe(false);
    queryClient.clear();
  });

  it.each(["sign-out", "expiry", "member-switch"] as const)(
    "does not restore private cancellation or return data after %s while writes are pending",
    async (transition) => {
      let releasePosts!: () => void;
      const gate = new Promise<void>((resolve) => { releasePosts = resolve; });
      let posts = 0;
      let reads = 0;
      server.use(
        http.get("*/api/v1/orders/:orderId/cancellation", () => {
          reads += 1;
          return HttpResponse.json(cancellation);
        }),
        http.get("*/api/v1/orders/:orderId/returns", () => {
          reads += 1;
          return HttpResponse.json({ items: [] });
        }),
        http.post("*/api/v1/orders/:orderId/cancellation", async () => {
          posts += 1;
          await gate;
          return HttpResponse.json(cancellation);
        }),
        http.post("*/api/v1/orders/:orderId/returns", async () => {
          posts += 1;
          await gate;
          return HttpResponse.json(returnRequest, { status: 201 });
        }),
      );
      const { queryClient, wrapper } = setupHook();
      const lifecycle = renderHook(() => ({
        cancellation: useOrderCancellation(memberId, orderId),
        returns: useOrderReturns(memberId, orderId),
        cancel: useCancelOrder(memberId, orderId),
        requestReturn: useRequestReturn(memberId, orderId),
      }), { wrapper });
      await waitFor(() => expect(lifecycle.result.current.returns.isSuccess).toBe(true));
      await waitFor(() => expect(lifecycle.result.current.cancellation.isSuccess).toBe(true));

      const cancellationPending = lifecycle.result.current.cancel.mutateAsync({
        kind: "cancel-order", orderId, key: operationKey,
      });
      const returnPending = lifecycle.result.current.requestReturn.mutateAsync({
        kind: "request-return", orderId, key: operationKey, reason: "DAMAGED",
        lines: [{ bookFormatId: formatId, quantity: 1 }],
      });
      await waitFor(() => expect(posts).toBe(2));
      lifecycle.unmount();
      await clearPrivateQueries(queryClient);
      queryClient.setQueryData(["session"], transition === "member-switch"
        ? { id: "10000000-0000-0000-0000-000000000002", username: "other-reader" }
        : null);
      const readsBeforeResponse = reads;
      await act(async () => {
        releasePosts();
        await Promise.all([cancellationPending, returnPending]);
      });

      expect(queryClient.getQueryCache().findAll({ queryKey: orderKeys.all(memberId) })).toEqual([]);
      expect(reads).toBe(readsBeforeResponse);
      queryClient.clear();
    },
  );
});
