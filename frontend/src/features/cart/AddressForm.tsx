import { useState, type FormEvent } from "react";
import { ApiError, describeError } from "../../shared/api/errors";
import type { DeliveryAddress, DeliveryAddressInput } from "./addressApi";

interface AddressFormProps {
  address?: DeliveryAddress;
  onSave: (input: DeliveryAddressInput) => Promise<void>;
  onCancel: () => void;
}

type AddressField = keyof DeliveryAddressInput;

const fields: {
  key: AddressField;
  label: string;
  autocomplete: string;
  required: boolean;
  maxLength: number;
}[] = [
  { key: "label", label: "Address label", autocomplete: "off", required: false, maxLength: 60 },
  { key: "recipientName", label: "Recipient name", autocomplete: "name", required: true, maxLength: 120 },
  { key: "contactPhone", label: "Phone number", autocomplete: "tel", required: true, maxLength: 32 },
  { key: "addressLine1", label: "Address line 1", autocomplete: "address-line1", required: true, maxLength: 200 },
  { key: "addressLine2", label: "Address line 2", autocomplete: "address-line2", required: false, maxLength: 200 },
  { key: "locality", label: "City / locality", autocomplete: "address-level2", required: true, maxLength: 120 },
  { key: "region", label: "State / region", autocomplete: "address-level1", required: true, maxLength: 120 },
  { key: "postalCode", label: "Postal code", autocomplete: "postal-code", required: true, maxLength: 32 },
  { key: "countryCode", label: "Country code", autocomplete: "country", required: true, maxLength: 2 },
];

export function AddressForm({ address, onSave, onCancel }: AddressFormProps) {
  const [values, setValues] = useState<Record<AddressField, string>>({
    label: address?.label ?? "",
    recipientName: address?.recipientName ?? "",
    contactPhone: address?.contactPhone ?? "",
    addressLine1: address?.addressLine1 ?? "",
    addressLine2: address?.addressLine2 ?? "",
    locality: address?.locality ?? "",
    region: address?.region ?? "",
    postalCode: address?.postalCode ?? "",
    countryCode: address?.countryCode ?? "IN",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string>();
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFieldErrors({});
    setError(undefined);
    setSaving(true);
    const input: DeliveryAddressInput = {
      recipientName: values.recipientName,
      contactPhone: values.contactPhone,
      addressLine1: values.addressLine1,
      locality: values.locality,
      region: values.region,
      postalCode: values.postalCode,
      countryCode: values.countryCode.toUpperCase(),
      ...(address
        ? { addressLine2: values.addressLine2 || null }
        : values.addressLine2 ? { addressLine2: values.addressLine2 } : {}),
      ...(address
        ? { label: values.label || null }
        : values.label ? { label: values.label } : {}),
    };
    try {
      await onSave(input);
    } catch (cause) {
      if (cause instanceof ApiError && cause.problem?.errors) {
        setFieldErrors(Object.fromEntries(cause.problem.errors.map(({ field, reason }) => [field, reason])));
      }
      setError(describeError(cause).message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="address-form" onSubmit={(event) => void submit(event)}>
      {fields.map(({ key, label, autocomplete, required, maxLength }) => {
        const fieldError = fieldErrors[key];
        const id = `address-${key}`;
        return (
          <div className="form-field" key={key}>
            <label htmlFor={id}>{label}</label>
            <input
              id={id}
              name={key}
              autoComplete={autocomplete}
              required={required}
              maxLength={maxLength}
              value={values[key]}
              aria-invalid={Boolean(fieldError)}
              aria-describedby={fieldError ? `${id}-error` : undefined}
              onChange={(event) => {
                const value = event.currentTarget.value;
                setValues((current) => ({ ...current, [key]: value }));
              }}
            />
            {fieldError ? <p className="field-error" id={`${id}-error`}>{fieldError}</p> : null}
          </div>
        );
      })}
      {error ? <p className="state state--error" role="alert">{error}</p> : null}
      <div className="address-form__actions">
        <button className="button" type="submit" disabled={saving}>
          {saving ? "Saving…" : address ? "Save changes" : "Save address"}
        </button>
        <button className="button button--secondary" type="button" disabled={saving} onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  );
}
