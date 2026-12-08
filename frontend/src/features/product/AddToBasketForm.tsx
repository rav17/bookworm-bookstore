import { useQueryClient } from "@tanstack/react-query";
import { useId, useState, type FormEvent } from "react";
import { flushSync } from "react-dom";
import { describeError, isNotFoundError } from "../../shared/api/errors";
import { formatCount, formatLabel, formatPrice } from "../../shared/lib/format";
import { ErrorState } from "../../shared/ui/AsyncState";
import { FieldError } from "../../shared/ui/FieldError";
import { parseQuantity, quantityErrorMessage, useCart, useSetCartItemQuantity, type CartLine } from "../cart";
import { FormatSelector } from "./FormatSelector";
import { productKeys, type BookDetail } from "./productApi";

function describeLine(line: CartLine, itemCount: number): string {
  const items = `${formatCount(itemCount)} ${itemCount === 1 ? "item" : "items"}`;
  return (
    `Basket updated: ${formatLabel(line.formatCode)}, quantity ${line.quantity}, ` +
    `${formatPrice(line.unitPrice)} each, line total ${formatPrice(line.lineTotal)}. ` +
    `Your basket now has ${items}.`
  );
}

interface FormErrors {
  format?: string;
  quantity?: string;
}

export function AddToBasketForm({ book }: { book: BookDetail }) {
  const cart = useCart();
  const setQuantity = useSetCartItemQuantity();
  const queryClient = useQueryClient();
  const [formatId, setFormatId] = useState(() => (book.formats.length === 1 ? book.formats[0].id : ""));
  const [quantityText, setQuantityText] = useState("1");
  const [errors, setErrors] = useState<FormErrors>({});
  const id = useId();
  const ids = {
    formatName: `${id}-format`,
    formatError: `${id}-format-error`,
    quantity: `${id}-quantity`,
    quantityHint: `${id}-quantity-hint`,
    quantityError: `${id}-quantity-error`,
  };

  const currentLine = cart.data?.items.find((line) => line.bookFormatId === formatId);
  const canSubmit = cart.isSuccess && !setQuantity.isPending;

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canSubmit) {
      return;
    }
    const nextErrors: FormErrors = {};
    if (!book.formats.some((format) => format.id === formatId)) {
      nextErrors.format = "Choose a format.";
    }
    const quantity = parseQuantity(quantityText);
    if (quantity === null) {
      nextErrors.quantity = quantityErrorMessage;
    }
    // Render the messages before moving focus so the field announces its new description.
    flushSync(() => setErrors(nextErrors));
    if (nextErrors.format) {
      document.querySelector<HTMLInputElement>(`input[name="${ids.formatName}"]`)?.focus();
      return;
    }
    if (nextErrors.quantity || quantity === null) {
      document.getElementById(ids.quantity)?.focus();
      return;
    }
    setQuantity.mutate(
      { bookFormatId: formatId, quantity },
      {
        onError: (error) => {
          if (isNotFoundError(error)) {
            // The format or book may no longer be visible; re-read the book so the page reflects it.
            void queryClient.invalidateQueries({ queryKey: productKeys.detail(book.id) });
          }
        },
      },
    );
  }

  const submittedFormatId = setQuantity.variables?.bookFormatId;
  const returnedLine = setQuantity.data?.items.find((line) => line.bookFormatId === submittedFormatId);

  let feedback = null;
  if (setQuantity.isPending) {
    feedback = <p>Updating your basket…</p>;
  } else if (setQuantity.isSuccess && returnedLine) {
    feedback = (
      <>
        <p>{describeLine(returnedLine, setQuantity.data.itemCount)}</p>
        {!returnedLine.available ? (
          <p className="status-message status-message--warning">
            This format is not currently available in this quantity. Change the quantity or choose another format
            before checkout.
          </p>
        ) : null}
      </>
    );
  }

  let mutationAlert = null;
  if (setQuantity.isError) {
    const { title, message } = describeError(setQuantity.error);
    mutationAlert = (
      <div className="state state--error" role="alert">
        <h3>{title}</h3>
        <p>{message}</p>
      </div>
    );
  } else if (setQuantity.isSuccess && !returnedLine) {
    mutationAlert = (
      <div className="state state--error" role="alert">
        <h3>Basket response incomplete</h3>
        <p>The basket response did not include the selected format. Check your basket before continuing.</p>
      </div>
    );
  }

  let quantityHint = "Whole number, 1 or more.";
  if (cart.isPending) {
    quantityHint = "Checking your basket…";
  } else if (currentLine) {
    quantityHint = `Currently in basket: ${currentLine.quantity}. The quantity you enter replaces it.`;
  }

  return (
    <form className="add-to-basket" noValidate onSubmit={handleSubmit}>
      <FormatSelector
        formats={book.formats}
        value={formatId}
        name={ids.formatName}
        error={errors.format}
        errorId={ids.formatError}
        onChange={(nextFormatId) => {
          setFormatId(nextFormatId);
          setErrors((current) => ({ ...current, format: undefined }));
        }}
      />
      <div className="field">
        <label htmlFor={ids.quantity}>Quantity</label>
        <p id={ids.quantityHint} className="field-hint">
          {quantityHint}
        </p>
        <input
          id={ids.quantity}
          type="text"
          inputMode="numeric"
          autoComplete="off"
          className="add-to-basket__quantity"
          value={quantityText}
          aria-invalid={errors.quantity ? true : undefined}
          aria-describedby={errors.quantity ? `${ids.quantityHint} ${ids.quantityError}` : ids.quantityHint}
          onChange={(event) => {
            setQuantityText(event.target.value);
            setErrors((current) => ({ ...current, quantity: undefined }));
          }}
        />
        <FieldError id={ids.quantityError} message={errors.quantity} />
      </div>
      {cart.isError ? (
        <ErrorState error={cart.error} onRetry={() => void cart.refetch()}>
          <p>Your basket could not be loaded, so adding is paused until it is available.</p>
        </ErrorState>
      ) : null}
      <button type="submit" className="button" disabled={!canSubmit}>
        {currentLine ? "Update basket quantity" : "Add to basket"}
      </button>
      <div className="add-to-basket__feedback" role="status">
        {feedback}
      </div>
      {mutationAlert}
    </form>
  );
}
