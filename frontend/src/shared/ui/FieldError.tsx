interface FieldErrorProps {
  id: string;
  message?: string;
}

/** Render beside a field and reference `id` from the field's `aria-describedby`. */
export function FieldError({ id, message }: FieldErrorProps) {
  if (!message) {
    return null;
  }
  return (
    <p id={id} className="field-error">
      {message}
    </p>
  );
}
