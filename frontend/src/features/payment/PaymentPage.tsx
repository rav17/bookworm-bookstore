import { useRef, useState } from "react";
import { Link, Navigate, useNavigate, useParams } from "react-router";
import { useQueryClient } from "@tanstack/react-query";
import { useSession } from "../../app/sessionContext";
import { describeError, getErrorMessage } from "../../shared/api/errors";
import {
  loadRecoveryStore,
  removeRecoveryOperation,
  saveRecoveryOperation,
  type RecoveryOperation,
  type MockOutcome,
  type PaymentMethod,
  type UUID,
} from "../../shared/api/recovery";
import { formatPrice } from "../../shared/lib/format";
import { ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import type { components } from "../../shared/api/schema";
import { PaymentMethods } from "./PaymentMethods";
import { PaymentResult as PaymentResultView } from "./PaymentResult";
import { orderKeys, submitPayment, useMemberOrder } from "./paymentApi";

type PaymentOperation = Extract<RecoveryOperation, { kind: "payment" }>;
type PaymentResult = components["schemas"]["PaymentResult"];

const methodLabels: Record<PaymentMethod, string> = {
  CREDIT_CARD: "Credit card",
  DEBIT_CARD: "Debit card",
  UPI: "UPI",
  EXTERNAL_WALLET: "External wallet",
};

const outcomeLabels: Record<MockOutcome, string> = {
  approved: "Approved",
  declined: "Declined",
  processing: "Processing",
  unknown: "Unknown",
};

export function PaymentPage() {
  const session = useSession();
  const { orderId } = useParams();
  if (session.status === "guest") {
    return (
      <section>
        <h1>Sign in to complete payment</h1>
        <p><Link to="/sign-in" state={{ returnTo: window.location.pathname }}>Sign in</Link></p>
      </section>
    );
  }
  if (session.status !== "member" || !orderId) {
    return <LoadingState label="Loading payment details…" />;
  }
  return <MemberPaymentPage key={`${session.member.id}:${orderId}`} memberId={session.member.id} orderId={orderId} />;
}

function MemberPaymentPage({ memberId, orderId }: { memberId: UUID; orderId: UUID }) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const orderQuery = useMemberOrder(memberId, orderId);
  const [recoveryState, setRecoveryState] = useState(() => readPaymentRecovery(memberId, orderId));
  const [operation, setOperation] = useState<PaymentOperation | null>(recoveryState.operation);
  const [method, setMethod] = useState<PaymentMethod>("UPI");
  const [outcome, setOutcome] = useState<MockOutcome>("approved");
  const [result, setResult] = useState<PaymentResult | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);

  if (recoveryState.error) {
    return (
      <section className="payment-flow">
        <h1>Restore payment</h1>
        <p role="alert">{getErrorMessage(recoveryState.error)}</p>
        <button className="button" type="button" onClick={() => setRecoveryState(readPaymentRecovery(memberId, orderId))}>Try again</button>
      </section>
    );
  }
  if (orderQuery.isPending) {
    return <LoadingState label="Loading your order…" />;
  }
  if (orderQuery.isError) {
    return <ErrorState error={orderQuery.error} onRetry={() => void orderQuery.refetch()} />;
  }

  const order = orderQuery.data;
  if (order.status === "CONFIRMED" && !operation && !result) {
    return <Navigate to={`/orders/${order.id}/confirmation`} replace />;
  }
  if ((order.status === "EXPIRED" || order.status === "CANCELLED") && !operation && !result) {
    return (
      <section className="payment-flow">
        <h1>Payment unavailable</h1>
        <p role="status">{order.status === "EXPIRED" ? "This order has expired." : "This order can no longer accept payment."}</p>
      </section>
    );
  }
  if (order.status !== "PENDING_PAYMENT" && !operation && !result) {
    return (
      <section className="payment-flow">
        <h1>Payment unavailable</h1>
        <p role="status">This order is not awaiting payment.</p>
      </section>
    );
  }

  const zeroPayable = order.totals.payable === 0;
  const recoveryMatchesOrder = operation === null ||
    (zeroPayable ? "notRequired" in operation : !("notRequired" in operation));

  async function completePayment(existingOperation?: PaymentOperation) {
    if (inFlight.current || (!existingOperation && operation)) {
      return;
    }
    if (!existingOperation && !recoveryMatchesOrder) {
      setError(new Error("Saved payment instructions do not match the current order. The original payment was not resent."));
      return;
    }
    inFlight.current = true;
    let activeOperation = existingOperation;
    try {
      if (!activeOperation) {
        activeOperation = zeroPayable
          ? { kind: "payment", key: crypto.randomUUID(), orderId, notRequired: true }
          : { kind: "payment", key: crypto.randomUUID(), orderId, method, mockOutcome: outcome };
        try {
          saveRecoveryOperation(memberId, activeOperation);
        } catch (saveError) {
          setError(saveError);
          return;
        }
        setOperation(activeOperation);
      }

      setSubmitting(true);
      setError(null);
      try {
        const paymentResult = await submitPayment(activeOperation);
        if (paymentResult.status === "SUCCEEDED" || paymentResult.status === "NOT_REQUIRED") {
          if (paymentResult.order.status !== "CONFIRMED") {
            setError(new Error("The payment response did not confirm the order. The saved operation is available for reconciliation."));
            return;
          }
          removeRecoveryOperation(memberId, activeOperation.key);
          setOperation(null);
          queryClient.setQueryData(orderKeys.detail(memberId, orderId), paymentResult.order);
          navigate(`/orders/${orderId}/confirmation`);
          return;
        }
        if (paymentResult.order.status === "CONFIRMED") {
          setError(new Error("The payment status and order status disagree. The saved operation is available for reconciliation."));
          return;
        }
        queryClient.setQueryData(orderKeys.detail(memberId, orderId), paymentResult.order);
        setResult(paymentResult);
        if (paymentResult.status === "PROCESSING" || paymentResult.status === "COMPENSATION_PENDING") {
          return;
        }
        removeRecoveryOperation(memberId, activeOperation.key);
        setOperation(null);
      } catch (paymentError) {
        setError(paymentError);
      } finally {
        setSubmitting(false);
      }
    } finally {
      inFlight.current = false;
    }
  }

  return (
    <section className="payment-flow" aria-labelledby="payment-heading">
      <h1 id="payment-heading">{operation ? "Reconcile saved payment" : result ? "Payment result" : "Complete your order"}</h1>
      <p>Order reference: {order.id}</p>
      {operation && order.status !== "PENDING_PAYMENT" ? (
        <p role="status">The server reports this order as {order.status}. Retry only the saved payment operation to reconcile its result.</p>
      ) : null}
      <p>Amount due: {formatPrice({ amount: order.totals.payable, currency: order.currency })}</p>
      {zeroPayable ? (
        <p>No payment is due for this order.</p>
      ) : operation ? (
        <p>
          Saved payment instructions: {methodLabels["notRequired" in operation ? "UPI" : operation.method]}
          {" — "}
          {"notRequired" in operation ? "No payment required" : outcomeLabels[operation.mockOutcome]}
        </p>
      ) : result?.status === "DECLINED" ? (
        <button className="button" type="button" onClick={() => setResult(null)}>Start a new payment attempt</button>
      ) : result ? null : (
        <PaymentMethods
          method={method}
          outcome={outcome}
          onMethodChange={setMethod}
          onOutcomeChange={setOutcome}
        />
      )}
      {!recoveryMatchesOrder ? (
        <p role="alert">Saved payment instructions do not match this order. The original payment was not resent.</p>
      ) : null}
      {result ? <PaymentResultView result={result} /> : null}
      {error ? <p role="alert">{error instanceof TypeError ? describeError(error).message : getErrorMessage(error)}</p> : null}
      {operation ? (
        <button className="button" type="button" disabled={submitting || !recoveryMatchesOrder} onClick={() => void completePayment(operation)}>
          {submitting
            ? "Checking payment…"
            : result?.status === "PROCESSING" || result?.status === "COMPENSATION_PENDING"
              ? "Check payment status"
              : "Retry same payment"}
        </button>
      ) : !result ? (
        <button className="button" type="button" disabled={submitting} onClick={() => void completePayment()}>
          {submitting ? "Submitting payment…" : zeroPayable ? "Complete order without payment" : "Complete simulated payment"}
        </button>
      ) : null}
      <p><Link to="/cart">Return to basket</Link></p>
    </section>
  );
}

function readPaymentRecovery(memberId: UUID, orderId: UUID): {
  operation: PaymentOperation | null;
  error: unknown;
} {
  try {
    return {
      operation: loadRecoveryStore(memberId).operations.find(
        (operation): operation is PaymentOperation =>
          operation.kind === "payment" && operation.orderId === orderId,
      ) ?? null,
      error: null,
    };
  } catch (error) {
    return { operation: null, error };
  }
}
