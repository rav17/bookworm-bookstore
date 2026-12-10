import { useState } from "react";
import { Link } from "react-router";
import { useSession, type SessionState } from "../../app/sessionContext";
import { describeError } from "../../shared/api/errors";
import { EmptyState, ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { useCart, useRemoveCartItem, useSetCartItemQuantity } from "./cartApi";
import { BenefitsPanel } from "./BenefitsPanel";
import { CartLine } from "./CartLine";
import { CartSummary } from "./CartSummary";
import { formatCount } from "../../shared/lib/format";

export function CartPage() {
  const session = useSession();
  const identityKey = session.status === "member" ? session.member.id : session.status;
  return <CartPageContent key={identityKey} session={session} />;
}

function CartPageContent({ session }: { session: SessionState }) {
  const cartQuery = useCart();
  const setQuantity = useSetCartItemQuantity();
  const removeLine = useRemoveCartItem();
  const [lineError, setLineError] = useState<{ bookFormatId: string; message: string }>();

  if (cartQuery.isPending) {
    return <LoadingState label="Loading your basket…" />;
  }
  if (cartQuery.isError) {
    return (
      <ErrorState
        error={cartQuery.error}
        onRetry={() => void cartQuery.refetch()}
      />
    );
  }

  const cart = cartQuery.data;
  const busy = setQuantity.isPending || removeLine.isPending;

  return (
    <section className="cart-page" aria-labelledby="cart-heading">
      <h1 id="cart-heading">Your basket</h1>
      <p role="status">Basket item count: {formatCount(cart.itemCount)}</p>

      {cart.items.length === 0 ? (
        <EmptyState title="Your basket is empty">
          <p>Add a book to see its current price and availability here.</p>
          <Link className="button" to="/books">Browse books</Link>
        </EmptyState>
      ) : (
        <>
          <div className="cart-lines" aria-label="Basket items">
            {cart.items.map((line) => (
              <CartLine
                key={line.bookFormatId}
                line={line}
                busy={busy}
                error={lineError?.bookFormatId === line.bookFormatId ? lineError.message : undefined}
                onSetQuantity={(quantity) => {
                  setLineError(undefined);
                  setQuantity.mutate({ bookFormatId: line.bookFormatId, quantity }, {
                    onError: (error) => setLineError({
                      bookFormatId: line.bookFormatId,
                      message: describeError(error).message,
                    }),
                  });
                }}
                onRemove={() => {
                  setLineError(undefined);
                  removeLine.mutate(line.bookFormatId, {
                    onError: (error) => setLineError({
                      bookFormatId: line.bookFormatId,
                      message: describeError(error).message,
                    }),
                  });
                }}
              />
            ))}
          </div>
          <CartSummary cart={cart} />
          <BenefitsPanel cart={cart} />
          {session.status === "guest" ? (
            <Link className="button" to="/sign-in" state={{ returnTo: "/cart" }}>Sign in to continue</Link>
          ) : session.status === "member" ? (
            cart.items.some((line) => !line.available) ? (
              <p role="status">Correct or remove unavailable lines before checkout.</p>
            ) : <Link className="button" to="/checkout">Continue to checkout</Link>
          ) : null}
        </>
      )}
    </section>
  );
}
