import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate } from "react-router";
import { describeError } from "../../shared/api/errors";
import type { UUID } from "../../shared/api/recovery";
import { memberOrderQueryOptions } from "./ordersApi";

export function PendingPaymentAction({
  memberId,
  orderId,
}: {
  memberId: UUID;
  orderId: UUID;
}) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [checking, setChecking] = useState(false);
  const [error, setError] = useState<unknown>();
  const [message, setMessage] = useState<string>();

  async function resumePayment() {
    if (checking) {
      return;
    }
    setChecking(true);
    setError(undefined);
    setMessage(undefined);
    try {
      const currentOrder = await queryClient.fetchQuery({
        ...memberOrderQueryOptions(memberId, orderId),
        staleTime: 0,
      });
      if (currentOrder.status !== "PENDING_PAYMENT") {
        setMessage(currentOrder.status === "EXPIRED"
          ? "This order has expired; payment is unavailable."
          : "This order is no longer awaiting payment.");
        return;
      }
      navigate(`/orders/${orderId}/payment`);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setChecking(false);
    }
  }

  return (
    <div className="pending-payment-action">
      <button
        className="button"
        type="button"
        disabled={checking}
        onClick={() => void resumePayment()}
      >
        {checking ? "Checking payment eligibility…" : "Resume payment"}
      </button>
      {message ? <p role="status">{message}</p> : null}
      {error ? <p role="alert">{describeError(error).message}</p> : null}
    </div>
  );
}
