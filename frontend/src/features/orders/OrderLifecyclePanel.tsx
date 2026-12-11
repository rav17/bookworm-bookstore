import { useEffect, useRef, useState } from "react";
import type { FormEvent, RefObject } from "react";
import type { components } from "../../shared/api/schema";
import { ApiError, describeError } from "../../shared/api/errors";
import {
  loadRecoveryStore,
  RecoveryStoreError,
  removeRecoveryOperation,
  saveRecoveryOperation,
} from "../../shared/api/recovery";
import type { RecoveryOperation, ReturnRequestReason, UUID } from "../../shared/api/recovery";
import { formatDateTime, formatPrice } from "../../shared/lib/format";
import { orderStatusLabel, refundStatusLabel, returnShipmentStatusLabel, returnStatusLabel } from "./statusLabels";
import { useCancelOrder, useOrderCancellation, useOrderReturns, useRequestReturn } from "./orderLifecycleApi";

type Order = components["schemas"]["Order"];
type Cancellation = components["schemas"]["OrderCancellation"];
type OrderReturn = components["schemas"]["OrderReturn"];
type CancelOrderOperation = Extract<RecoveryOperation, { kind: "cancel-order" }>;
type RequestReturnOperation = Extract<RecoveryOperation, { kind: "request-return" }>;
type ReturnLineInput = RequestReturnOperation["lines"][number];
type ReturnDraft = {
  reason: ReturnRequestReason;
  lines: ReturnLineInput[];
};
type RecoveryState<T> = {
  operation: T | null;
  error: RecoveryStoreError | null;
};
type FocusTarget = RefObject<HTMLElement | null>;

// Each step replaces the control the user activated, so focus moves after the commit that mounts the next step.
function useFocusAfterRender(): (target: FocusTarget) => void {
  const pending = useRef<FocusTarget | null>(null);
  useEffect(() => {
    const target = pending.current;
    pending.current = null;
    target?.current?.focus();
  });
  return (target) => {
    pending.current = target;
  };
}

function useIsMounted() {
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);
  return mounted;
}

export function OrderLifecyclePanel({ memberId, order }: { memberId: UUID; order: Order }) {
  return (
    <>
      <CancellationSection memberId={memberId} order={order} />
      <ReturnSection memberId={memberId} order={order} />
    </>
  );
}

function CancellationSection({ memberId, order }: { memberId: UUID; order: Order }) {
  const mounted = useIsMounted();
  const [recovery, setRecovery] = useState<RecoveryState<CancelOrderOperation>>(
    () => readCancellationRecovery(memberId, order.id),
  );
  const [confirming, setConfirming] = useState(false);
  const [working, setWorking] = useState(false);
  const [submittingNew, setSubmittingNew] = useState(false);
  const [actionError, setActionError] = useState<unknown>(null);
  const lifecycleRelevant = order.status === "CONFIRMED" || order.status === "CANCELLED" ||
    recovery.operation !== null || recovery.error !== null || actionError !== null;
  const cancellationQuery = useOrderCancellation(memberId, order.id, lifecycleRelevant);
  const cancelOrder = useCancelOrder(memberId, order.id);
  const focusAfterRender = useFocusAfterRender();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const promptRef = useRef<HTMLParagraphElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  // The intent is persisted before the first POST, but its outcome is only uncertain once that attempt settles.
  const uncertainOperation = submittingNew ? null : recovery.operation;

  useEffect(() => {
    if (recovery.operation && cancellationQuery.data) {
      clearRecovery(memberId, recovery.operation, setRecovery);
    }
  }, [cancellationQuery.data, memberId, recovery.operation]);

  if (!lifecycleRelevant) {
    return null;
  }

  async function submitCancellation() {
    if (recovery.error || working || cancellationQuery.isPending || cancellationQuery.isError) {
      return;
    }

    setWorking(true);
    setActionError(null);
    try {
      let operation = recovery.operation;
      if (operation) {
        const latest = await cancellationQuery.refetch();
        if (!mounted.current) {
          return;
        }
        if (latest.data) {
          clearRecovery(memberId, operation, setRecovery);
          setConfirming(false);
          return;
        }
        if (latest.isError) {
          setActionError(latest.error);
          return;
        }
      } else {
        operation = {
          kind: "cancel-order",
          key: crypto.randomUUID(),
          orderId: order.id,
        };
        setSubmittingNew(true);
        if (!saveIntent(memberId, operation, setRecovery)) {
          return;
        }
      }

      try {
        await cancelOrder.mutateAsync(operation);
        if (!mounted.current) {
          return;
        }
        clearRecovery(memberId, operation, setRecovery);
        setConfirming(false);
      } catch (error) {
        if (!mounted.current) {
          return;
        }
        const latest = await cancellationQuery.refetch();
        if (!mounted.current) {
          return;
        }
        if (latest.data) {
          clearRecovery(memberId, operation, setRecovery);
          setConfirming(false);
          return;
        }
        if (isDefinitiveLifecycleRejection(error)) {
          clearRecovery(memberId, operation, setRecovery);
          setConfirming(false);
        }
        setActionError(latest.error ?? error);
      }
    } finally {
      if (mounted.current) {
        setWorking(false);
        setSubmittingNew(false);
        focusAfterRender(headingRef);
      }
    }
  }

  return (
    <section className="order-lifecycle" aria-labelledby="cancellation-heading">
      <h2 id="cancellation-heading" ref={headingRef} tabIndex={-1}>Cancellation and refund</h2>
      {cancellationQuery.isPending ? <p role="status">Checking cancellation status…</p> : null}
      {cancellationQuery.isError ? (
        <div role="alert">
          <p>{describeError(cancellationQuery.error).message}</p>
          <button type="button" className="button button--secondary" onClick={() => void cancellationQuery.refetch()}>
            Refresh cancellation status
          </button>
        </div>
      ) : null}
      {cancellationQuery.data ? (
        <CancellationProgress cancellation={cancellationQuery.data} />
      ) : null}
      {order.status === "CANCELLED" && cancellationQuery.isSuccess && !cancellationQuery.data ? (
        <p role="status">Cancellation details are not currently available.</p>
      ) : null}
      {order.status !== "CONFIRMED" && order.status !== "CANCELLED" && actionError ? (
        <p>Cancellation is not available for an order that is {orderStatusLabel(order.status).toLowerCase()}.</p>
      ) : null}
      {recovery.error ? <p role="alert">{recovery.error.message}</p> : null}
      {actionError ? <p role="alert">{describeError(actionError).message}</p> : null}
      {uncertainOperation ? (
        <div>
          <p role="status">
            The cancellation result has not yet been confirmed. Check the server status before retrying.
          </p>
          <button
            type="button"
            className="button"
            disabled={working || cancelOrder.isPending || Boolean(recovery.error) || cancellationQuery.isPending}
            onClick={() => void submitCancellation()}
          >
            {working || cancelOrder.isPending ? "Checking cancellation…" : "Check status and retry cancellation"}
          </button>
        </div>
      ) : order.status === "CONFIRMED" && !cancellationQuery.data && !cancellationQuery.isError ? (
        confirming ? (
          <div className="order-lifecycle__confirmation">
            <p ref={promptRef} tabIndex={-1}>Are you sure you want to cancel this order?</p>
            <p>The service will confirm whether cancellation is still available.</p>
            <button
              type="button"
              className="button"
              disabled={working || cancelOrder.isPending || Boolean(recovery.error) || cancellationQuery.isPending}
              onClick={() => void submitCancellation()}
            >
              {working || cancelOrder.isPending ? "Submitting cancellation…" : "Confirm cancellation"}
            </button>
            <button
              type="button"
              className="button button--secondary"
              disabled={working || cancelOrder.isPending}
              onClick={() => {
                setConfirming(false);
                focusAfterRender(triggerRef);
              }}
            >
              Keep this order
            </button>
          </div>
        ) : (
          <button
            ref={triggerRef}
            type="button"
            className="button button--secondary"
            disabled={Boolean(recovery.error) || cancellationQuery.isPending}
            onClick={() => {
              setConfirming(true);
              focusAfterRender(promptRef);
            }}
          >
            Cancel order
          </button>
        )
      ) : null}
    </section>
  );
}

function CancellationProgress({ cancellation }: { cancellation: Cancellation }) {
  return (
    <div className="order-lifecycle__progress">
      <p role="status">Cancellation accepted on {formatDateTime(cancellation.acceptedAt) ?? "date unavailable"}.</p>
      <p>Order status: {orderStatusLabel(cancellation.status)}</p>
      <p>Refund status: {refundStatusLabel(cancellation.refundStatus)}</p>
      <p>
        Refund amount:{" "}
        {formatPrice({ amount: cancellation.refundAmount, currency: cancellation.currencyCode })}
      </p>
    </div>
  );
}

function ReturnSection({ memberId, order }: { memberId: UUID; order: Order }) {
  const mounted = useIsMounted();
  const [recovery, setRecovery] = useState<RecoveryState<RequestReturnOperation>>(
    () => readReturnRecovery(memberId, order.id),
  );
  const [reason, setReason] = useState<ReturnRequestReason>("DAMAGED");
  const [quantities, setQuantities] = useState<Record<string, number>>({});
  const [review, setReview] = useState<ReturnDraft | null>(null);
  const [validationMessage, setValidationMessage] = useState("");
  const [actionError, setActionError] = useState<unknown>(null);
  const [working, setWorking] = useState(false);
  const [submittingNew, setSubmittingNew] = useState(false);
  const lifecycleRelevant = order.status === "DELIVERED" || recovery.operation !== null ||
    recovery.error !== null || actionError !== null;
  const returnsQuery = useOrderReturns(memberId, order.id, lifecycleRelevant);
  const requestReturn = useRequestReturn(memberId, order.id);
  const focusAfterRender = useFocusAfterRender();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const reviewHeadingRef = useRef<HTMLHeadingElement>(null);
  const reviewTriggerRef = useRef<HTMLButtonElement>(null);

  const physicalLines = order.items.filter((item) => item.deliveryClass === "PHYSICAL");
  const existingReturns = returnsQuery.data?.items ?? [];
  const pendingRecovery = recovery.operation;
  const uncertainOperation = submittingNew ? null : pendingRecovery;

  useEffect(() => {
    if (!pendingRecovery) {
      return;
    }
    if (returnsQuery.data?.items.some((item) => matchesReturnIntent(item, pendingRecovery))) {
      clearRecovery(memberId, pendingRecovery, setRecovery);
    }
  }, [memberId, pendingRecovery, returnsQuery.data]);

  if (!lifecycleRelevant) {
    return null;
  }

  function prepareReview(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const lines = physicalLines
      .map((item) => ({
        bookFormatId: item.bookFormatId,
        quantity: quantities[item.bookFormatId] ?? 0,
      }))
      .filter((line) => line.quantity > 0);
    const invalidLine = lines.some((line) => {
      const item = physicalLines.find((candidate) => candidate.bookFormatId === line.bookFormatId);
      return !Number.isInteger(line.quantity) || !item ||
        line.quantity > item.quantity;
    });
    if (lines.length === 0 || invalidLine) {
      setValidationMessage("Choose a whole-number quantity for at least one available physical item.");
      return;
    }
    setValidationMessage("");
    setActionError(null);
    setReview({ reason, lines });
    focusAfterRender(reviewHeadingRef);
  }

  async function submitReturn(draft: ReturnDraft | null = review) {
    if (!draft || recovery.error || working || returnsQuery.isPending || returnsQuery.isError) {
      return;
    }

    setWorking(true);
    setActionError(null);
    try {
      const latest = await returnsQuery.refetch();
      if (!mounted.current) {
        return;
      }
      if (latest.isError) {
        setActionError(latest.error);
        return;
      }

      const operation = recovery.operation ?? {
        kind: "request-return" as const,
        key: crypto.randomUUID(),
        orderId: order.id,
        reason: draft.reason,
        lines: draft.lines,
      };
      const alreadySubmitted = latest.data?.items.find((item) => matchesReturnIntent(item, operation));
      if (alreadySubmitted) {
        if (recovery.operation) {
          clearRecovery(memberId, recovery.operation, setRecovery);
        }
        setReview(null);
        return;
      }

      if (!recovery.operation) {
        setSubmittingNew(true);
        if (!saveIntent(memberId, operation, setRecovery)) {
          return;
        }
      }

      try {
        await requestReturn.mutateAsync(operation);
        if (!mounted.current) {
          return;
        }
        clearRecovery(memberId, operation, setRecovery);
        setReview(null);
        setQuantities({});
      } catch (error) {
        if (!mounted.current) {
          return;
        }
        const refreshed = await returnsQuery.refetch();
        if (!mounted.current) {
          return;
        }
        const matchingReturn = refreshed.data?.items.find((item) => matchesReturnIntent(item, operation));
        if (matchingReturn) {
          clearRecovery(memberId, operation, setRecovery);
          setReview(null);
          return;
        }
        if (isDefinitiveLifecycleRejection(error)) {
          clearRecovery(memberId, operation, setRecovery);
          setReview(null);
        }
        setActionError(refreshed.error ?? error);
      }
    } finally {
      if (mounted.current) {
        setWorking(false);
        setSubmittingNew(false);
        focusAfterRender(headingRef);
      }
    }
  }

  return (
    <section className="order-lifecycle" aria-labelledby="returns-heading">
      <h2 id="returns-heading" ref={headingRef} tabIndex={-1}>Returns and refund progress</h2>
      {returnsQuery.isPending ? <p role="status">Loading return progress…</p> : null}
      {returnsQuery.isError ? (
        <div role="alert">
          <p>{describeError(returnsQuery.error).message}</p>
          <button type="button" className="button button--secondary" onClick={() => void returnsQuery.refetch()}>
            Refresh return progress
          </button>
        </div>
      ) : null}
      {recovery.error ? <p role="alert">{recovery.error.message}</p> : null}
      {actionError ? <p role="alert">{describeError(actionError).message}</p> : null}
      {order.status !== "DELIVERED" && actionError ? (
        <p>Return requests are available only for delivered orders.</p>
      ) : null}
      {existingReturns.map((item) => (
        <ReturnProgress key={item.id} orderReturn={item} order={order} />
      ))}
      {returnsQuery.isSuccess && order.status === "DELIVERED" && physicalLines.length === 0 ? (
        <p>No physical items in this order are eligible for a return request.</p>
      ) : null}
      {returnsQuery.isSuccess && physicalLines.length > 0 && uncertainOperation ? (
        <div>
          <p role="status">
            This return request has not yet been confirmed. Check the server before retrying.
          </p>
          <ReturnReview draft={uncertainOperation} order={order} />
          <button
            type="button"
            className="button"
            disabled={working || requestReturn.isPending || Boolean(recovery.error)}
            onClick={() => void submitReturn({ reason: uncertainOperation.reason, lines: uncertainOperation.lines })}
          >
            {working || requestReturn.isPending ? "Checking return status…" : "Check status and retry return request"}
          </button>
        </div>
      ) : null}
      {returnsQuery.isSuccess && order.status === "DELIVERED" && physicalLines.length > 0 &&
      !uncertainOperation && !recovery.error ? (
        review ? (
          <div className="order-lifecycle__review">
            <ReturnReview draft={review} order={order} headingRef={reviewHeadingRef} />
            <button
              type="button"
              className="button"
              disabled={working || requestReturn.isPending}
              onClick={() => void submitReturn()}
            >
              {working || requestReturn.isPending ? "Submitting return request…" : "Submit return request"}
            </button>
            <button
              type="button"
              className="button button--secondary"
              disabled={working || requestReturn.isPending}
              onClick={() => {
                setReview(null);
                focusAfterRender(reviewTriggerRef);
              }}
            >
              Edit return request
            </button>
          </div>
        ) : (
          <form className="order-lifecycle__form" onSubmit={prepareReview}>
            <fieldset>
              <legend>Reason for return</legend>
              <label>
                <input
                  type="radio"
                  name="return-reason"
                  value="DAMAGED"
                  checked={reason === "DAMAGED"}
                  onChange={() => setReason("DAMAGED")}
                />
                Damaged
              </label>
              <label>
                <input
                  type="radio"
                  name="return-reason"
                  value="DEFECTIVE"
                  checked={reason === "DEFECTIVE"}
                  onChange={() => setReason("DEFECTIVE")}
                />
                Defective
              </label>
              <label>
                <input
                  type="radio"
                  name="return-reason"
                  value="INCORRECT"
                  checked={reason === "INCORRECT"}
                  onChange={() => setReason("INCORRECT")}
                />
                Incorrect item
              </label>
            </fieldset>
            <fieldset aria-describedby={validationMessage ? "return-quantity-error" : undefined}>
              <legend>Items and quantities</legend>
              {physicalLines.map((item) => {
                const maximum = item.quantity;
                return (
                  <label key={item.bookFormatId}>
                    {item.title} (maximum {maximum})
                    <input
                      type="number"
                      min={0}
                      max={maximum}
                      step={1}
                      value={quantities[item.bookFormatId] ?? 0}
                      disabled={maximum === 0}
                      onChange={(event) => {
                        const nextValue = event.currentTarget.value === ""
                          ? 0
                          : Number(event.currentTarget.value);
                        setQuantities((current) => ({ ...current, [item.bookFormatId]: nextValue }));
                      }}
                    />
                  </label>
                );
              })}
            </fieldset>
            {validationMessage ? <p id="return-quantity-error" role="alert">{validationMessage}</p> : null}
            <p>The service confirms the return window and remaining eligible quantities.</p>
            <button ref={reviewTriggerRef} type="submit" className="button" disabled={Boolean(recovery.error)}>
              Review return request
            </button>
          </form>
        )
      ) : null}
    </section>
  );
}

function ReturnProgress({ orderReturn, order }: { orderReturn: OrderReturn; order: Order }) {
  return (
    <article className="order-lifecycle__progress" aria-labelledby={`return-${orderReturn.id}`}>
      <h3 id={`return-${orderReturn.id}`}>Return request</h3>
      <p>Reason: {returnReasonLabel(orderReturn.reason)}</p>
      <p>Return status: {returnStatusLabel(orderReturn.status)}</p>
      <p>Requested: {formatDateTime(orderReturn.requestedAt) ?? "Date unavailable"}</p>
      <ul>
        {orderReturn.lines.map((line) => (
          <li key={line.bookFormatId}>
            {order.items.find((item) => item.bookFormatId === line.bookFormatId)?.title ?? "Order item"}:
            {" "}{line.requestedQuantity} requested
            {line.acceptedQuantity === null || line.acceptedQuantity === undefined
              ? ""
              : `, ${line.acceptedQuantity} accepted`}
          </li>
        ))}
      </ul>
      {orderReturn.returnShipmentStatus ? (
        <p>Return shipment: {returnShipmentStatusLabel(orderReturn.returnShipmentStatus)}</p>
      ) : null}
      <p>Return instructions: {orderReturn.returnShipmentInstructions}</p>
      <p>Refund status: {refundStatusLabel(orderReturn.refundStatus)}</p>
      {orderReturn.cashRefundAmount === null || orderReturn.cashRefundAmount === undefined ? null : (
        <p>Cash refund: {formatPrice({ amount: orderReturn.cashRefundAmount, currency: order.currency })}</p>
      )}
      {orderReturn.pointsRecredited === null || orderReturn.pointsRecredited === undefined ? null : (
        <p>Points to be credited: {orderReturn.pointsRecredited}</p>
      )}
    </article>
  );
}

function ReturnReview({
  draft,
  order,
  headingRef,
}: {
  draft: ReturnDraft;
  order: Order;
  headingRef?: RefObject<HTMLHeadingElement | null>;
}) {
  return (
    <section aria-labelledby="return-review-heading">
      <h3 id="return-review-heading" ref={headingRef} tabIndex={-1}>Review your return request</h3>
      <p>Reason: {returnReasonLabel(draft.reason)}</p>
      <ul>
        {draft.lines.map((line) => {
          const item = order.items.find((candidate) => candidate.bookFormatId === line.bookFormatId);
          return (
            <li key={line.bookFormatId}>
              {item?.title ?? "Order item"} — quantity {line.quantity}
            </li>
          );
        })}
      </ul>
    </section>
  );
}

function readCancellationRecovery(memberId: UUID, orderId: UUID): RecoveryState<CancelOrderOperation> {
  try {
    const operation = loadRecoveryStore(memberId).operations.find(
      (item) => item.kind === "cancel-order" && item.orderId === orderId,
    );
    return {
      operation: operation?.kind === "cancel-order" ? operation : null,
      error: null,
    };
  } catch (error) {
    if (error instanceof RecoveryStoreError) {
      return { operation: null, error };
    }
    throw error;
  }
}

function readReturnRecovery(memberId: UUID, orderId: UUID): RecoveryState<RequestReturnOperation> {
  try {
    const operation = loadRecoveryStore(memberId).operations.find(
      (item) => item.kind === "request-return" && item.orderId === orderId,
    );
    return {
      operation: operation?.kind === "request-return" ? operation : null,
      error: null,
    };
  } catch (error) {
    if (error instanceof RecoveryStoreError) {
      return { operation: null, error };
    }
    throw error;
  }
}

function saveIntent<T extends RecoveryOperation>(
  memberId: UUID,
  operation: T,
  setRecovery: (state: RecoveryState<T>) => void,
): boolean {
  try {
    saveRecoveryOperation(memberId, operation);
    setRecovery({ operation, error: null });
    return true;
  } catch (error) {
    if (error instanceof RecoveryStoreError) {
      setRecovery({ operation: null, error });
      return false;
    }
    throw error;
  }
}

function clearRecovery<T extends RecoveryOperation>(
  memberId: UUID,
  operation: T,
  setRecovery: (state: RecoveryState<T>) => void,
): void {
  try {
    removeRecoveryOperation(memberId, operation.key);
    setRecovery({ operation: null, error: null });
  } catch (error) {
    if (error instanceof RecoveryStoreError) {
      setRecovery({ operation, error });
      return;
    }
    throw error;
  }
}

function isDefinitiveLifecycleRejection(error: unknown): boolean {
  if (!(error instanceof ApiError)) {
    return false;
  }
  return [400, 403, 404].includes(error.status) ||
    (error.status === 409 && error.problem?.code === "RESOURCE_CONFLICT");
}

function matchesReturnIntent(orderReturn: OrderReturn, operation: RequestReturnOperation): boolean {
  if (orderReturn.reason !== operation.reason || orderReturn.lines.length !== operation.lines.length) {
    return false;
  }
  const requestLines = [...operation.lines].sort((left, right) =>
    left.bookFormatId.localeCompare(right.bookFormatId));
  const responseLines = [...orderReturn.lines].sort((left, right) =>
    left.bookFormatId.localeCompare(right.bookFormatId));
  return requestLines.every((line, index) =>
    line.bookFormatId === responseLines[index].bookFormatId &&
    line.quantity === responseLines[index].requestedQuantity);
}

function returnReasonLabel(reason: ReturnRequestReason): string {
  switch (reason) {
    case "DAMAGED":
      return "Damaged";
    case "DEFECTIVE":
      return "Defective";
    case "INCORRECT":
      return "Incorrect item";
  }
}
