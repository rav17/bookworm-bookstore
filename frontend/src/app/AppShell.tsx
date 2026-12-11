import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from "react-router";
import { ErrorState, LoadingState } from "../shared/ui/AsyncState";
import { describeError } from "../shared/api/errors";
import { signOutSession } from "../features/auth/sessionActions";
import { useCart } from "../features/cart";
import { useSession } from "./sessionContext";

export function AppShell() {
  const session = useSession();
  const queryClient = useQueryClient();
  const [signingOut, setSigningOut] = useState(false);
  const [signOutError, setSignOutError] = useState<unknown>();
  const mainRef = useRef<HTMLElement>(null);
  const location = useLocation();
  const { pathname } = location;
  const previousPathname = useRef(pathname);

  // Move focus to the new page content after client-side navigation so assistive technology announces it.
  useEffect(() => {
    if (previousPathname.current !== pathname) {
      previousPathname.current = pathname;
      mainRef.current?.focus();
    }
  }, [pathname]);

  async function signOut() {
    if (session.status !== "member") {
      return;
    }
    setSigningOut(true);
    setSignOutError(undefined);
    try {
      await signOutSession(queryClient, session.member.id);
    } catch (error) {
      setSignOutError(error);
    } finally {
      setSigningOut(false);
    }
  }

  const returnTo = pathname === "/register" || pathname === "/sign-in"
    ? "/"
    : `${pathname}${location.search}`;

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
              <li>
                {session.status === "loading" || session.status === "error"
                  ? <NavLink to="/cart">Basket</NavLink>
                  : <BasketNavigationLink />}
              </li>
              {session.status === "member" ? (
                <>
                  <li><NavLink to="/addresses">Addresses</NavLink></li>
                  <li><NavLink to="/orders">Orders</NavLink></li>
                  <li><NavLink to="/recommendations">Recommendations</NavLink></li>
                  <li className="app-account__identity">Signed in as {session.member.username}</li>
                  <li>
                    <button className="button button--secondary" type="button" disabled={signingOut} onClick={() => void signOut()}>
                      {signingOut ? "Signing out…" : "Sign out"}
                    </button>
                  </li>
                </>
              ) : session.status === "guest" ? (
                <>
                  <li>
                    <Link to="/sign-in" state={{ returnTo }}>Sign in</Link>
                  </li>
                  <li>
                    <Link to="/register" state={{ returnTo }}>Create account</Link>
                  </li>
                </>
              ) : null}
            </ul>
          </nav>
        </div>
      </header>
      <main className="app-main" id="main" tabIndex={-1} ref={mainRef}>
        {session.status === "guest" && session.notice ? (
          <p className="status-message" role="status">{session.notice} <Link to="/sign-in" state={{ returnTo }}>Sign in</Link>.</p>
        ) : null}
        {signOutError ? (
          <p className="state state--error" role="alert">{describeError(signOutError).message}</p>
        ) : null}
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

function BasketNavigationLink() {
  const cartQuery = useCart();
  return (
    <NavLink to="/cart">
      {cartQuery.isSuccess ? `Basket (${cartQuery.data.itemCount})` : "Basket"}
    </NavLink>
  );
}
