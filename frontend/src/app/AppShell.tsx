import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from "react-router";
import { ErrorState, LoadingState } from "../shared/ui/AsyncState";
import { useSession } from "./sessionContext";

export function AppShell() {
  const session = useSession();
  const queryClient = useQueryClient();
  const mainRef = useRef<HTMLElement>(null);
  const { pathname } = useLocation();
  const previousPathname = useRef(pathname);

  // Move focus to the new page content after client-side navigation so assistive technology announces it.
  useEffect(() => {
    if (previousPathname.current !== pathname) {
      previousPathname.current = pathname;
      mainRef.current?.focus();
    }
  }, [pathname]);

  let content;
  if (session.status === "loading") {
    // Identity-scoped catalogue and basket queries wait for the session so they never start under a stale identity.
    content = <LoadingState label="Checking your session…" />;
  } else if (session.status === "error") {
    content = (
      <ErrorState
        error={session.error}
        onRetry={() => void queryClient.refetchQueries({ queryKey: ["session"] })}
      />
    );
  } else {
    content = <Outlet />;
  }

  return (
    <>
      <a className="skip-link" href="#main">
        Skip to main content
      </a>
      <header className="app-header">
        <div className="app-header__inner">
          <Link className="app-brand" to="/">
            Book Worm
          </Link>
          <nav className="app-nav" aria-label="Main">
            <ul>
              <li>
                <NavLink to="/" end>
                  Home
                </NavLink>
              </li>
              <li>
                <NavLink to="/books">Browse books</NavLink>
              </li>
            </ul>
          </nav>
        </div>
      </header>
      <main className="app-main" id="main" tabIndex={-1} ref={mainRef}>
        {content}
      </main>
      <footer className="app-footer">
        <div className="app-footer__inner">
          <p>Book Worm. Prices are shown in Indian rupees and confirmed in your basket.</p>
        </div>
      </footer>
      <ScrollRestoration />
    </>
  );
}
