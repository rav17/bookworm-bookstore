import { useRef, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useNavigate } from "react-router";
import { ApiError, describeError, getErrorMessage } from "../../shared/api/errors";
import { saveRecoveryOperation, removeRecoveryOperation, type RecoveryOperation, type UUID } from "../../shared/api/recovery";
import type { components } from "../../shared/api/schema";
import { cartKeys } from "./cartApi";
import { submitPlaceOrder } from "./placeOrder";

type CheckoutQuote = components["schemas"]["CheckoutQuote"];
type PlaceOrderOperation = Extract<RecoveryOperation, { kind: "place-order" }>;

interface PlaceOrderActionProps {
  memberId: UUID;
  quote?: CheckoutQuote;
  addressId?: UUID;
  recoveryOperation?: PlaceOrderOperation;
  onReviewConflict: () => Promise<void>;
}

export function PlaceOrderAction({
  memberId,
  quote,
  addressId,
  recoveryOperation,
  onReviewConflict,
}: PlaceOrderActionProps) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [acceptedReviewToken, setAcceptedReviewToken] = useState<string | null>(null);
  const [operation, setOperation] = useState<PlaceOrderOperation | null>(recoveryOperation ?? null);
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);
  const acceptedCurrentReview = quote !== undefined && acceptedReviewToken === quote.reviewToken;

  async function submit(existingOperation?: PlaceOrderOperation) {
    const currentQuote = quote;
    if (inFlight.current || (!existingOperation && (!currentQuote || !acceptedCurrentReview))) {
      return;
    }
    inFlight.current = true;
    let activeOperation = existingOperation;
    try {
      if (!activeOperation) {
        if (!currentQuote) {
          return;
        }
        activeOperation = {
          kind: "place-order",
          key: crypto.randomUUID(),
          reviewToken: currentQuote.reviewToken,
          ...(addressId ? { addressId } : {}),
        };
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
        const order = await submitPlaceOrder(activeOperation);
        removeRecoveryOperation(memberId, activeOperation.key);
        await queryClient.invalidateQueries({ queryKey: cartKeys.cart });
        navigate(`/orders/${order.id}/payment`);
      } catch (submitError) {
        if (submitError instanceof ApiError && submitError.status === 409) {
          try {
            removeRecoveryOperation(memberId, activeOperation.key);
            setOperation(null);
            setAcceptedReviewToken(null);
            setError(new Error("Checkout terms changed. Review and accept the current terms again."));
            await onReviewConflict();
          } catch (recoveryError) {
            setError(recoveryError);
          }
        } else {
          setError(submitError);
        }
      } finally {
        setSubmitting(false);
      }
    } finally {
      inFlight.current = false;
    }
  }

  if (operation) {
    return (
      <div>
        <button className="button" type="button" disabled={submitting} onClick={() => void submit(operation)}>
          {submitting ? "Placing order…" : "Retry order placement"}
        </button>
        {error ? <p role="alert">{error instanceof TypeError ? describeError(error).message : getErrorMessage(error)}</p> : null}
      </div>
    );
  }

  return (
    <div>
      <label className="checkout-review-acceptance">
        <input
          type="checkbox"
          checked={acceptedCurrentReview}
          disabled={!quote}
          onChange={(event) => setAcceptedReviewToken(event.currentTarget.checked && quote ? quote.reviewToken : null)}
        />
        I accept the current checkout terms
      </label>
      <button
        className="button"
        type="button"
        disabled={!acceptedCurrentReview || submitting}
        onClick={() => void submit()}
      >
        {submitting ? "Placing order…" : "Place order"}
      </button>
      {error ? <p role="alert">{error instanceof TypeError ? describeError(error).message : getErrorMessage(error)}</p> : null}
    </div>
  );
}
