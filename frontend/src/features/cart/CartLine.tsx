import { useState } from "react";
import { Link } from "react-router";
import type { CartLine as CartLineModel } from "./cartApi";
import { formatLabel, formatPrice } from "../../shared/lib/format";
import { parseQuantity, quantityErrorMessage } from "./quantity";

interface CartLineProps {
  line: CartLineModel;
  busy: boolean;
  error?: string;
  onSetQuantity: (quantity: number) => void;
  onRemove: () => void;
}

export function CartLine({ line, busy, error, onSetQuantity, onRemove }: CartLineProps) {
  const [quantityDraft, setQuantityDraft] = useState({ serverQuantity: line.quantity, text: String(line.quantity) });
  const quantityText = quantityDraft.serverQuantity === line.quantity
    ? quantityDraft.text
    : String(line.quantity);
  const quantity = parseQuantity(quantityText);

  const label = formatLabel(line.formatCode);

  return (
    <article className="cart-line" aria-label={`${line.formatCode} basket line`}>
      <div className="cart-line__description">
        <h2>{label}</h2>
        <p><Link to={`/books/${line.bookId}`}>View book details</Link></p>
        <p>{line.physical ? "Physical format" : "Digital format"}</p>
        {!line.available ? (
          <p className="state state--warning" role="status">This quantity is currently unavailable.</p>
        ) : null}
      </div>
      <div className="cart-line__controls">
        <p>Unit price: {formatPrice(line.unitPrice)}</p>
        <label>
          Quantity for {line.formatCode}
          <input
            type="number"
            min="1"
            step="1"
            inputMode="numeric"
            value={quantityText}
            aria-invalid={quantity === null}
            aria-describedby={quantity === null ? `${line.bookFormatId}-quantity-error` : undefined}
            onChange={(event) => setQuantityDraft({
              serverQuantity: line.quantity,
              text: event.currentTarget.value,
            })}
          />
        </label>
        {quantity === null ? (
          <p className="field-error" id={`${line.bookFormatId}-quantity-error`} role="alert">
            {quantityErrorMessage}
          </p>
        ) : null}
        <p>Line total: {formatPrice(line.lineTotal)}</p>
        <div className="cart-line__actions">
          <button
            className="button button--secondary"
            type="button"
            disabled={busy || quantity === null || quantity === line.quantity}
            onClick={() => quantity !== null && onSetQuantity(quantity)}
          >
            Update {line.formatCode} quantity
          </button>
          <button
            className="button button--secondary"
            type="button"
            disabled={busy}
            onClick={onRemove}
          >
            Remove {line.formatCode}
          </button>
        </div>
        {error ? <p className="state state--error" role="alert">{error}</p> : null}
      </div>
    </article>
  );
}
