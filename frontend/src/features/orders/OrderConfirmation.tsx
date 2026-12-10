import { Link, useParams } from "react-router";
import { useSession } from "../../app/sessionContext";
import { formatPrice } from "../../shared/lib/format";
import { ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { useMemberOrder } from "../payment/paymentApi";

export function OrderConfirmation() {
  const session = useSession();
  const { orderId } = useParams();
  if (session.status === "guest") {
    return (
      <section>
        <h1>Sign in to view your order</h1>
        <p><Link to="/sign-in" state={{ returnTo: window.location.pathname }}>Sign in</Link></p>
      </section>
    );
  }
  if (session.status !== "member" || !orderId) {
    return <LoadingState label="Loading order confirmation…" />;
  }
  return <MemberOrderConfirmation key={`${session.member.id}:${orderId}`} memberId={session.member.id} orderId={orderId} />;
}

function MemberOrderConfirmation({ memberId, orderId }: { memberId: string; orderId: string }) {
  const orderQuery = useMemberOrder(memberId, orderId);
  if (orderQuery.isPending) {
    return <LoadingState label="Loading your order confirmation…" />;
  }
  if (orderQuery.isError) {
    return <ErrorState error={orderQuery.error} onRetry={() => void orderQuery.refetch()} />;
  }

  const order = orderQuery.data;
  const confirmed = order.status === "CONFIRMED" || order.status === "SHIPPED" || order.status === "DELIVERED";
  return (
    <section className="order-confirmation" aria-labelledby="order-confirmation-heading">
      <h1 id="order-confirmation-heading">{confirmed ? "Order confirmed" : "Order not confirmed yet"}</h1>
      <p>Order reference: {order.id}</p>
      {confirmed ? (
        <p role="status">
          {order.totals.payable === 0 ? "No payment was required." : "Payment successful."}
        </p>
      ) : (
        <p role="status">Current order status: {order.status}. Do not treat this order as confirmed.</p>
      )}
      <section aria-labelledby="confirmed-order-items">
        <h2 id="confirmed-order-items">Order items</h2>
        <ul>
          {order.items.map((item) => (
            <li key={item.bookFormatId}>
              {item.title} — {item.format}, quantity {item.quantity};{" "}
              {formatPrice({ amount: item.lineTotal, currency: order.currency })}
            </li>
          ))}
        </ul>
      </section>
      <section className="cart-summary" aria-labelledby="confirmed-order-total">
        <h2 id="confirmed-order-total">Order total</h2>
        <dl>
          <div><dt>Payable</dt><dd>{formatPrice({ amount: order.totals.payable, currency: order.currency })}</dd></div>
        </dl>
      </section>
      {order.status === "PENDING_PAYMENT" ? (
        <Link className="button" to={`/orders/${order.id}/payment`}>Continue to payment</Link>
      ) : null}
      <p><Link to="/books">Continue browsing</Link></p>
    </section>
  );
}
