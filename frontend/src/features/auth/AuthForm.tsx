import type { FormEvent } from "react";
import { useState } from "react";
import { ApiError, describeError } from "../../shared/api/errors";
import { FieldError } from "../../shared/ui/FieldError";

export type AuthFormMode = "register" | "sign-in";

export interface AuthFormValues {
  username: string;
  password: string;
  contactEmail?: string;
}

type AuthField = "username" | "password" | "contactEmail";
type FieldErrors = Partial<Record<AuthField, string>>;

interface AuthFormProps {
  mode: AuthFormMode;
  submitting: boolean;
  error?: unknown;
  onSubmit: (values: AuthFormValues) => Promise<void>;
  onInputChange: () => void;
}

const usernamePattern = /^[A-Za-z0-9][A-Za-z0-9._-]{1,30}[A-Za-z0-9]$/;

export function AuthForm({ mode, submitting, error, onSubmit, onInputChange }: AuthFormProps) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [contactEmail, setContactEmail] = useState("");
  const [validationErrors, setValidationErrors] = useState<FieldErrors>({});

  const serverErrors = getServerFieldErrors(error);
  const fieldErrors = { ...serverErrors, ...validationErrors };
  const errorMessage = error ? getAuthErrorMessage(error, mode) : undefined;
  const isRegistration = mode === "register";

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const errors = validate(username, password, contactEmail, isRegistration);
    setValidationErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }

    void onSubmit({
      username,
      password,
      ...(isRegistration && contactEmail ? { contactEmail } : {}),
    });
  }

  function updateField(field: AuthField, update: () => void) {
    update();
    setValidationErrors((current) => ({ ...current, [field]: undefined }));
    onInputChange();
  }

  const usernameError = fieldErrors.username;
  const passwordError = fieldErrors.password;
  const emailError = fieldErrors.contactEmail;

  return (
    <form className="auth-form" onSubmit={submit} noValidate>
      {errorMessage ? <p className="state state--error" role="alert">{errorMessage}</p> : null}
      <div className="field">
        <label htmlFor="auth-username">Username</label>
        <input
          id="auth-username"
          name="username"
          type="text"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          required
          value={username}
          aria-invalid={usernameError ? "true" : undefined}
          aria-describedby={usernameError ? "auth-username-error" : "auth-username-hint"}
          onChange={(event) => updateField("username", () => setUsername(event.target.value))}
        />
        <p id="auth-username-hint" className="field-hint">
          Use 3–32 letters, numbers, periods, underscores or hyphens; begin and end with a letter or number.
        </p>
        <FieldError id="auth-username-error" message={usernameError} />
      </div>
      <div className="field">
        <label htmlFor="auth-password">Password</label>
        <input
          id="auth-password"
          name="password"
          type="password"
          autoComplete={isRegistration ? "new-password" : "current-password"}
          required
          value={password}
          aria-invalid={passwordError ? "true" : undefined}
          aria-describedby={passwordError ? "auth-password-error" : "auth-password-hint"}
          onChange={(event) => updateField("password", () => setPassword(event.target.value))}
        />
        <p id="auth-password-hint" className="field-hint">
          Use 15–128 Unicode characters. Spaces are preserved.
        </p>
        <FieldError id="auth-password-error" message={passwordError} />
      </div>
      {isRegistration ? (
        <div className="field">
          <label htmlFor="auth-contact-email">Contact email (optional)</label>
          <input
            id="auth-contact-email"
            name="contactEmail"
            type="email"
            autoComplete="email"
            maxLength={254}
            value={contactEmail}
            aria-invalid={emailError ? "true" : undefined}
            aria-describedby={emailError ? "auth-contact-email-error" : undefined}
            onChange={(event) => updateField("contactEmail", () => setContactEmail(event.target.value))}
          />
          <FieldError id="auth-contact-email-error" message={emailError} />
          <p className="field-hint">This email is optional and is not used to sign in or recover an account.</p>
        </div>
      ) : null}
      <div className="auth-form__actions">
        <button type="submit" className="button" disabled={submitting}>
          {submitting ? (isRegistration ? "Creating account…" : "Signing in…") : isRegistration ? "Create account" : "Sign in"}
        </button>
      </div>
    </form>
  );
}

function validate(username: string, password: string, contactEmail: string, isRegistration: boolean): FieldErrors {
  const errors: FieldErrors = {};
  if (!usernamePattern.test(username)) {
    errors.username = "Enter a username using 3–32 letters, numbers, periods, underscores or hyphens.";
  }
  const passwordLength = Array.from(password).length;
  if (passwordLength < 15 || passwordLength > 128) {
    errors.password = "Password must contain 15–128 Unicode characters. Spaces are preserved.";
  }
  if (isRegistration && contactEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(contactEmail)) {
    errors.contactEmail = "Enter a valid contact email or leave this field empty.";
  }
  return errors;
}

function getServerFieldErrors(error: unknown): FieldErrors {
  if (!(error instanceof ApiError)) {
    return {};
  }
  const fieldErrors: FieldErrors = {};
  for (const entry of error.problem?.errors ?? []) {
    if (entry.field === "username" || entry.field === "password" || entry.field === "contactEmail") {
      fieldErrors[entry.field] = entry.reason;
    }
  }
  return fieldErrors;
}

function getAuthErrorMessage(error: unknown, mode: AuthFormMode): string {
  if (error instanceof ApiError) {
    if (error.status === 401) {
      return "Username or password is incorrect.";
    }
    if (error.status === 429) {
      return error.retryAfterSeconds === undefined
        ? "Too many attempts. Please wait before trying again."
        : `Too many attempts. Please wait ${error.retryAfterSeconds} seconds before trying again.`;
    }
    if (error.status === 409 && mode === "register") {
      return "We could not create your account. If you already have an account, try signing in.";
    }
    if (error.status === 400 && error.problem?.errors?.length) {
      return "Check the highlighted fields and try again.";
    }
  }
  return describeError(error).message;
}
