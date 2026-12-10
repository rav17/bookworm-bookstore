import { useState } from "react";
import { Link, useLocation } from "react-router";
import { ApiError } from "../../shared/api/errors";
import { registerMember } from "./api/auth";
import { AuthForm, type AuthFormValues } from "./AuthForm";

export function RegisterPage() {
  const location = useLocation();
  const [error, setError] = useState<unknown>();
  const [submitting, setSubmitting] = useState(false);
  const [registered, setRegistered] = useState(false);

  async function submit(values: AuthFormValues) {
    setError(undefined);
    setSubmitting(true);
    try {
      await registerMember({
        username: values.username,
        password: values.password,
        ...(values.contactEmail ? { contactEmail: values.contactEmail } : {}),
      });
      setRegistered(true);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="auth-page" aria-labelledby="register-heading">
      <h1 id="register-heading">Create your account</h1>
      {registered ? (
        <div className="status-message" role="status">
          <p>Your account was created. Sign in to continue; registration does not sign you in.</p>
          <Link to="/sign-in" state={location.state}>Go to sign in</Link>
        </div>
      ) : (
        <AuthForm
          mode="register"
          submitting={submitting}
          error={error}
          onSubmit={submit}
          onInputChange={() => setError(undefined)}
        />
      )}
      {!registered && error instanceof ApiError && error.status === 409 ? (
        <p className="auth-page__help">
          <Link to="/sign-in" state={location.state}>Sign in instead</Link>
        </p>
      ) : null}
    </section>
  );
}
