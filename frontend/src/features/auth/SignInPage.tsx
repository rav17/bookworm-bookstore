import { useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { Link, useLocation, useNavigate } from "react-router";
import { signInMember } from "./api/auth";
import { AuthForm, type AuthFormValues } from "./AuthForm";
import { confirmSignedInMember } from "./sessionActions";
import { useSession } from "../../app/sessionContext";

export function SignInPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const session = useSession();
  const [error, setError] = useState<unknown>();
  const [submitting, setSubmitting] = useState(false);

  async function submit(values: AuthFormValues) {
    setError(undefined);
    setSubmitting(true);
    try {
      const member = await signInMember({ username: values.username, password: values.password });
      await confirmSignedInMember(queryClient, member.id);
      navigate(getReturnTo(location.state) ?? "/", { replace: true });
    } catch (requestError) {
      setError(requestError);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="auth-page" aria-labelledby="sign-in-heading">
      <h1 id="sign-in-heading">Sign in</h1>
      {session.status === "member" ? (
        <p role="status">
          You are signed in as {session.member.username}. Sign out before switching accounts.
        </p>
      ) : (
        <>
          <AuthForm
            mode="sign-in"
            submitting={submitting}
            error={error}
            onSubmit={submit}
            onInputChange={() => setError(undefined)}
          />
          <p className="auth-page__help">
            Need an account? <Link to="/register" state={location.state}>Create one</Link>.
          </p>
        </>
      )}
    </section>
  );
}

function getReturnTo(state: unknown): string | null {
  if (typeof state !== "object" || state === null || !("returnTo" in state)) {
    return null;
  }
  const returnTo = state.returnTo;
  if (typeof returnTo !== "string" || !returnTo.startsWith("/") || returnTo.startsWith("//")) {
    return null;
  }
  const destination = new URL(returnTo, window.location.origin);
  if (destination.origin !== window.location.origin || ["/register", "/sign-in"].includes(destination.pathname)) {
    return null;
  }
  return `${destination.pathname}${destination.search}${destination.hash}`;
}
