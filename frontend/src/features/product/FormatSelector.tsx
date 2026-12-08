import { formatLabel, formatPrice } from "../../shared/lib/format";
import { FieldError } from "../../shared/ui/FieldError";
import type { BookFormat } from "./productApi";

interface FormatSelectorProps {
  formats: readonly BookFormat[];
  /** Selected server-supplied format UUID, or an empty string when none is chosen. */
  value: string;
  onChange: (formatId: string) => void;
  error?: string;
  errorId: string;
  name: string;
}

export function FormatSelector({ formats, value, onChange, error, errorId, name }: FormatSelectorProps) {
  return (
    <fieldset className="format-selector" aria-describedby={error ? errorId : undefined}>
      <legend>Format</legend>
      <FieldError id={errorId} message={error} />
      <ul className="format-selector__options">
        {formats.map((format) => (
          <li key={format.id}>
            <label className="format-option">
              <input
                type="radio"
                name={name}
                value={format.id}
                checked={value === format.id}
                onChange={() => onChange(format.id)}
              />
              <span className="format-option__label">{formatLabel(format.format)}</span>{" "}
              <span className="format-option__price">{formatPrice(format.price)}</span>
            </label>
          </li>
        ))}
      </ul>
    </fieldset>
  );
}
