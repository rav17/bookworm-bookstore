import { isRouteErrorResponse, Link, useRouteError } from "react-router";
import { LoadingState, NotFoundState } from "../shared/ui/AsyncState";

export function RouteLoading() {
  return (
    <main className="app-main" id="main">
      <LoadingState label="Loading Book Worm…" />
    </main>
  );
}

export function NotFoundPage() {
  return (
    <NotFoundState title="Page not found">
      <title>Page not found | Book Worm</title>
      <p>The page you requested does not exist or is no longer available.</p>
      <p>
        <Link to="/books">Browse books</Link> or <Link to="/">go to the home page</Link>.
      </p>
    </NotFoundState>
  );
}

/** Renders inside the shell; error details are not shown because they may include private data. */
export function RouteErrorPage() {
  const error = useRouteError();
  if (isRouteErrorResponse(error) && error.status === 404) {
    return <NotFoundPage />;
  }
  return (
    <div className="state state--error" role="alert">
      <title>Something went wrong | Book Worm</title>
      <h1>Something went wrong</h1>
      <p>This page could not be displayed. Try again or return to the home page.</p>
      <p>
        <Link to="/">Go to the home page</Link>
      </p>
    </div>
  );
}

/** Used only when the shell itself fails, so it provides its own main landmark. */
export function RootErrorPage() {
  return (
    <main className="app-main" id="main">
      <RouteErrorPage />
    </main>
  );
}
