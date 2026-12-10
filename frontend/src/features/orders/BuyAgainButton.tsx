import { useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useNavigate } from "react-router";
import { ApiError, describeError, getErrorMessage } from "../../shared/api/errors";
import { cartKeys, checkoutQuoteKey } from "../cart/cartApi";
import {
  loadRecoveryStore,
  removeRecoveryOperation,
  saveRecoveryOperation,
  type UUID,
} from "../../shared/api/recovery";
import type { components } from "../../shared/api/schema";
import { submitBuyAgain, type BuyAgainOperation } from "./buyAgainApi";

type Order = components["schemas"]["Order"];

interface RecoveryState {
  operation: BuyAgainOperation | null;
  error: unknown;
}

export function BuyAgainButton({ memberId, order }: { memberId: UUID; order: Order }) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [recovery, setRecovery] = useState<RecoveryState>(() => readRecovery(memberId, order.id));
  const [error, setError] = useState<unknown>();
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);

  async function buyAgain(existingOperation?: BuyAgainOperation) {
    if (inFlight.current) {
      return;
    }
    inFlight.current = true;
    let activeOperation = existingOperation;
    try {
      if (!activeOperation) {
        activeOperation = { kind: "buy-again", orderId: order.id, key: crypto.randomUUID() };
        try {
          saveRecoveryOperation(memberId, activeOperation);
        } catch (saveError) {
          setError(saveError);
          return;
        }
        setRecovery({ operation: activeOperation, error: null });
      }

      setSubmitting(true);
      setError(undefined);
      try {
        const cart = await submitBuyAgain(activeOperation);
        removeRecoveryOperation(memberId, activeOperation.key);
        setRecovery({ operation: null, error: null });
        queryClient.setQueryData(cartKeys.cart, cart);
        await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
        navigate("/cart");
      } catch (requestError) {
        setError(requestError);
      } finally {
        setSubmitting(false);
      }
    } finally {
      inFlight.current = false;
    }
  }

  function retryRecoveryRead() {
    setRecovery(readRecovery(memberId, order.id));
  }

  if (recovery.error) {
    return (
      <div className="buy-again-action">
        <p role="alert">{getErrorMessage(recovery.error)}</p>
        <button className="button button--secondary" type="button" onClick={retryRecoveryRead}>
          Try again
        </button>
      </div>
    );
  }

  const fieldErrors = error instanceof ApiError && error.problem?.code === "BUY_AGAIN_UNAVAILABLE"
    ? error.problem.errors ?? []
    : [];
  const errorMessage = error instanceof ApiError && error.problem?.code === "BUY_AGAIN_UNAVAILABLE"
    ? "Some order items cannot be added. Your basket was not changed."
    : error
      ? describeError(error).message
      : undefined;

  return (
    <div className="buy-again-action">
      <button
        className="button"
        type="button"
        disabled={submitting}
        onClick={() => void buyAgain(recovery.operation ?? undefined)}
      >
        {submitting
          ? "Adding current offers…"
          : recovery.operation
            ? "Retry Buy Again"
            : "Buy Again"}
      </button>
      {errorMessage ? (
        <div role="alert">
          <p>{errorMessage}</p>
          {fieldErrors.length > 0 ? (
            <ul>
              {fieldErrors.map((fieldError, index) => {
                const formatId = fieldError.field.startsWith("bookFormatId/")
                  ? fieldError.field.slice("bookFormatId/".length)
                  : null;
                const item = order.items.find((line) => line.bookFormatId === formatId);
                return (
                  <li key={`${fieldError.field}-${index}`}>
                    {item ? `${item.title} (${item.format}) — ` : ""}
                    {fieldError.reason}
                  </li>
                );
              })}
            </ul>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

function readRecovery(memberId: UUID, orderId: UUID): RecoveryState {
  try {
    return {
      operation: loadRecoveryStore(memberId).operations.find(
        (operation): operation is BuyAgainOperation =>
          operation.kind === "buy-again" && operation.orderId === orderId,
      ) ?? null,
      error: null,
    };
  } catch (error) {
    return { operation: null, error };
  }
}
