import { useState } from "react";
import { Link } from "react-router";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useSession } from "../../app/sessionContext";
import { api } from "../../shared/api/client";
import { getErrorMessage, requireApiData } from "../../shared/api/errors";
import { loadRecoveryStore, type RecoveryOperation } from "../../shared/api/recovery";
import { formatCalendarDate, formatPrice } from "../../shared/lib/format";
import { EmptyState, ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { addressKeys, useMemberAddresses } from "./addressApi";
import { cartKeys, checkoutQuoteKey, useCart } from "./cartApi";
import { DeliveryAddressSelector } from "./DeliveryAddressSelector";
import { PlaceOrderAction } from "./PlaceOrderAction";

export function CheckoutQuote() {
  const session = useSession();
  if (session.status === "guest") {
    return (
      <section aria-labelledby="checkout-heading">
        <h1 id="checkout-heading">Review your checkout</h1>
        <p>Sign in to review current checkout terms. <Link to="/sign-in" state={{ returnTo: "/checkout" }}>Sign in</Link></p>
      </section>
    );
  }
  if (session.status !== "member") {
    return <LoadingState label="Checking your session…" />;
  }
  return <MemberCheckoutQuote key={session.member.id} memberId={session.member.id} />;
}

function MemberCheckoutQuote({ memberId }: { memberId: string }) {
  const queryClient = useQueryClient();
  const [recoveryState, setRecoveryState] = useState(() => readOrderRecovery(memberId));
  const pendingOrder = recoveryState.operation;
  const cartQuery = useCart();
  const hasPhysicalItems = cartQuery.data?.items.some((line) => line.physical) ?? false;
  const addressesQuery = useMemberAddresses(hasPhysicalItems);
  const [selectedAddressState, setSelectedAddressState] = useState<string>();
  const defaultAddressId = addressesQuery.data?.find((address) => address.isDefault)?.id;
  const selectedAddressId = selectedAddressState ?? defaultAddressId ?? "";
  const addresses = addressesQuery.data ?? [];
  const hasSelectedAddress = addresses.some((address) => address.id === selectedAddressId);
  const canGetQuote = cartQuery.isSuccess &&
    cartQuery.data.items.length > 0 &&
    (!hasPhysicalItems || (addressesQuery.isSuccess && hasSelectedAddress));
  const quoteQuery = useQuery({
    queryKey: [...checkoutQuoteKey, hasPhysicalItems ? selectedAddressId : null],
    queryFn: async ({ signal }) =>
      requireApiData(
        await api.GET("/api/v1/checkout/quote", {
          params: { query: hasPhysicalItems ? { addressId: selectedAddressId } : {} },
          signal,
        }),
      ),
    enabled: canGetQuote,
    meta: { private: true },
  });

  async function refreshCheckout() {
    setRecoveryState({ operation: null, error: null });
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: checkoutQuoteKey }),
      queryClient.invalidateQueries({ queryKey: cartKeys.cart }),
      queryClient.invalidateQueries({ queryKey: addressKeys.list }),
    ]);
  }

  if (recoveryState.error) {
    return (
      <section aria-labelledby="checkout-heading">
        <h1 id="checkout-heading">Restore checkout</h1>
        <p role="alert">{getErrorMessage(recoveryState.error)}</p>
        <button className="button" type="button" onClick={() => setRecoveryState(readOrderRecovery(memberId))}>Try again</button>
      </section>
    );
  }

  if (pendingOrder) {
    return (
      <section aria-labelledby="checkout-heading">
        <h1 id="checkout-heading">Finish placing your order</h1>
        <p>Retrying will use the same saved checkout review and submission key.</p>
        <PlaceOrderAction
          memberId={memberId}
          recoveryOperation={pendingOrder}
          onReviewConflict={refreshCheckout}
        />
      </section>
    );
  }

  if (cartQuery.isPending) {
    return <LoadingState label="Loading your basket…" />;
  }
  if (cartQuery.isError) {
    return <ErrorState error={cartQuery.error} onRetry={() => void cartQuery.refetch()} />;
  }
  if (cartQuery.data.items.length === 0) {
    return (
      <EmptyState title="Your basket is empty">
        <Link className="button" to="/books">Browse books</Link>
      </EmptyState>
    );
  }
  if (hasPhysicalItems && addressesQuery.isPending) {
    return <LoadingState label="Loading your saved delivery addresses…" />;
  }
  if (hasPhysicalItems && addressesQuery.isError) {
    return <ErrorState error={addressesQuery.error} onRetry={() => void addressesQuery.refetch()} />;
  }

  return (
    <section className="checkout-quote" aria-labelledby="checkout-heading">
      <h1 id="checkout-heading">Review your checkout</h1>
      <p>Current server quote only. This review does not place an order or redeem benefits.</p>
      {hasPhysicalItems ? (
        addresses.length === 0 ? (
          <p>
            Add a saved delivery address before reviewing physical items.{" "}
            <Link to="/addresses">Manage addresses</Link>
          </p>
        ) : (
          <>
            <DeliveryAddressSelector
              addresses={addresses}
              selectedAddressId={selectedAddressId}
              onSelect={setSelectedAddressState}
            />
            {!hasSelectedAddress ? <p role="status">Choose a saved address to get your current quote.</p> : null}
          </>
        )
      ) : (
        <p>Digital-only basket — no delivery address is needed.</p>
      )}

      {canGetQuote && quoteQuery.isPending ? (
        <LoadingState label="Getting your current checkout quote…" />
      ) : canGetQuote && quoteQuery.isError ? (
        <ErrorState error={quoteQuery.error} onRetry={() => void quoteQuery.refetch()} />
      ) : canGetQuote && quoteQuery.isSuccess ? (
        <div className="checkout-quote__details">
          <section aria-labelledby="quote-items-heading">
            <h2 id="quote-items-heading">Items in this review</h2>
            <ul>
              {quoteQuery.data.items.map((item) => (
                <li key={item.bookFormatId}>
                  {item.title} — {item.format}, quantity {item.quantity}; {formatPrice({ amount: item.lineTotal, currency: quoteQuery.data.currency })}
                </li>
              ))}
            </ul>
          </section>
          {quoteQuery.data.deliveryAddress ? (
            <section aria-labelledby="quote-address-heading">
              <h2 id="quote-address-heading">Delivery address</h2>
              <p>{quoteQuery.data.deliveryAddress.recipientName}</p>
              <p>{quoteQuery.data.deliveryAddress.addressLine1}</p>
              {quoteQuery.data.deliveryAddress.addressLine2 ? <p>{quoteQuery.data.deliveryAddress.addressLine2}</p> : null}
              <p>
                {quoteQuery.data.deliveryAddress.locality}, {quoteQuery.data.deliveryAddress.region}{" "}
                {quoteQuery.data.deliveryAddress.postalCode}, {quoteQuery.data.deliveryAddress.countryCode}
              </p>
            </section>
          ) : null}
          {quoteQuery.data.deliveryEstimate?.approximate ? (
            <p>
              Estimated delivery (approximate, not guaranteed):{" "}
              {formatCalendarDate(quoteQuery.data.deliveryEstimate.estimatedDeliveryDate) ?? "date unavailable"}
            </p>
          ) : null}
          <section className="cart-summary" aria-labelledby="quote-summary-heading">
            <h2 id="quote-summary-heading">Current server totals</h2>
            <dl>
              <div><dt>Subtotal</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.subtotal, currency: quoteQuery.data.currency })}</dd></div>
              <div><dt>Tax</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.tax, currency: quoteQuery.data.currency })}</dd></div>
              <div><dt>Delivery</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.delivery, currency: quoteQuery.data.currency })}</dd></div>
              <div><dt>Coupon savings</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.couponDiscount, currency: quoteQuery.data.currency })}</dd></div>
              <div><dt>Points savings</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.pointsValue, currency: quoteQuery.data.currency })}</dd></div>
              <div className="cart-summary__payable"><dt>Payable</dt><dd>{formatPrice({ amount: quoteQuery.data.totals.payable, currency: quoteQuery.data.currency })}</dd></div>
            </dl>
          </section>
          <PlaceOrderAction
            memberId={memberId}
            quote={quoteQuery.data}
            {...(hasPhysicalItems ? { addressId: selectedAddressId } : {})}
            onReviewConflict={refreshCheckout}
          />
        </div>
      ) : null}
      <p><Link to="/cart">Return to basket</Link></p>
    </section>
  );
}

function readOrderRecovery(memberId: string): {
  operation: Extract<RecoveryOperation, { kind: "place-order" }> | null;
  error: unknown;
} {
  try {
    return {
      operation: loadRecoveryStore(memberId).operations.find(
        (operation): operation is Extract<RecoveryOperation, { kind: "place-order" }> =>
          operation.kind === "place-order",
      ) ?? null,
      error: null,
    };
  } catch (error) {
    return { operation: null, error };
  }
}
