import type { ReactNode } from "react";
import { describeError } from "../api/errors";

export function LoadingState({ label }: { label: string }) {
  return (
    <p className="state state--loading" role="status">
      {label}
    </p>
  );
}

interface EmptyStateProps {
  title: string;
  children?: ReactNode;
}

export function EmptyState({ title, children }: EmptyStateProps) {
  return (
    <div className="state state--empty">
      <h2>{title}</h2>
      {children}
    </div>
  );
}

interface ErrorStateProps {
  error: unknown;
  onRetry?: () => void;
  children?: ReactNode;
}

export function ErrorState({ error, onRetry, children }: ErrorStateProps) {
  const { title, message, retryable } = describeError(error);
  return (
    <div className="state state--error" role="alert">
      <h2>{title}</h2>
      <p>{message}</p>
      {children}
      {retryable && onRetry ? (
        <button type="button" className="button" onClick={onRetry}>
          Try again
        </button>
      ) : null}
    </div>
  );
}

interface NotFoundStateProps {
  title: string;
  children?: ReactNode;
}

export function NotFoundState({ title, children }: NotFoundStateProps) {
  return (
    <section className="state state--not-found" aria-labelledby="not-found-heading">
      <h1 id="not-found-heading">{title}</h1>
      {children}
    </section>
  );
}
