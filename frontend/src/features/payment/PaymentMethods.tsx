import type { KeyboardEvent } from "react";
import type { components } from "../../shared/api/schema";
import type { MockOutcome } from "../../shared/api/recovery";

type PaymentMethod = NonNullable<components["schemas"]["PaymentRequest"]["method"]>;

const methods: PaymentMethod[] = ["CREDIT_CARD", "DEBIT_CARD", "UPI", "EXTERNAL_WALLET"];
const outcomes: MockOutcome[] = ["approved", "declined", "processing", "unknown"];

interface PaymentMethodsProps {
  method: PaymentMethod;
  outcome: MockOutcome;
  onMethodChange: (method: PaymentMethod) => void;
  onOutcomeChange: (outcome: MockOutcome) => void;
}

export function PaymentMethods({ method, outcome, onMethodChange, onOutcomeChange }: PaymentMethodsProps) {
  return (
    <div className="payment-methods">
      <ChoiceTabs
        label="Payment method"
        values={methods}
        selected={method}
        onSelect={onMethodChange}
        getLabel={(value) => ({
          CREDIT_CARD: "Credit card",
          DEBIT_CARD: "Debit card",
          UPI: "UPI",
          EXTERNAL_WALLET: "External wallet",
        })[value]}
      />
      <ChoiceTabs
        label="Mock outcome"
        values={outcomes}
        selected={outcome}
        onSelect={onOutcomeChange}
        getLabel={(value) => ({
          approved: "Approved",
          declined: "Declined",
          processing: "Processing",
          unknown: "Unknown",
        })[value]}
      />
      <p>This is a simulated payment. Do not enter real card, bank, or wallet credentials.</p>
    </div>
  );
}

function ChoiceTabs<T extends string>({
  label,
  values,
  selected,
  onSelect,
  getLabel,
}: {
  label: string;
  values: T[];
  selected: T;
  onSelect: (value: T) => void;
  getLabel: (value: T) => string;
}) {
  const panelId = `${label.toLowerCase().replaceAll(" ", "-")}-panel`;

  function handleKeyDown(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    let nextIndex: number | null = null;
    if (event.key === "ArrowRight" || event.key === "ArrowDown") {
      nextIndex = (index + 1) % values.length;
    } else if (event.key === "ArrowLeft" || event.key === "ArrowUp") {
      nextIndex = (index - 1 + values.length) % values.length;
    } else if (event.key === "Home") {
      nextIndex = 0;
    } else if (event.key === "End") {
      nextIndex = values.length - 1;
    }
    if (nextIndex === null) {
      return;
    }
    event.preventDefault();
    const tabs = event.currentTarget.parentElement?.querySelectorAll<HTMLButtonElement>('[role="tab"]');
    onSelect(values[nextIndex]);
    tabs?.[nextIndex]?.focus();
  }

  return (
    <section>
      <h2>{label}</h2>
      <div role="tablist" aria-label={label} aria-orientation="horizontal" className="choice-tabs">
        {values.map((value, index) => {
          const selectedValue = value === selected;
          const tabId = `${panelId}-tab-${index}`;
          return (
            <button
              key={value}
              className={selectedValue ? "button" : "button button--secondary"}
              id={tabId}
              type="button"
              role="tab"
              aria-selected={selectedValue}
              aria-controls={panelId}
              tabIndex={selectedValue ? 0 : -1}
              onClick={() => onSelect(value)}
              onKeyDown={(event) => handleKeyDown(event, index)}
            >
              {getLabel(value)}
            </button>
          );
        })}
      </div>
      <div
        id={panelId}
        role="tabpanel"
        aria-labelledby={`${panelId}-tab-${values.indexOf(selected)}`}
        tabIndex={0}
      >
        {getLabel(selected)}
      </div>
    </section>
  );
}
