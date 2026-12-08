import { Component, type ReactNode } from "react";

interface ErrorBoundaryProps {
  children: ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

/**
 * Last-resort boundary outside the router. Route rendering errors are handled by the route error page.
 * Errors are intentionally not logged: rendered data may contain private member information.
 */
export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  render() {
    if (this.state.hasError) {
      return (
        <main className="app-main" id="main">
          <div className="state state--error" role="alert">
            <h1>Something went wrong</h1>
            <p>Book Worm could not be displayed. Reload the page or return to the home page.</p>
            <p>
              <a className="button" href="/">
                Go to the home page
              </a>
            </p>
          </div>
        </main>
      );
    }
    return this.props.children;
  }
}
