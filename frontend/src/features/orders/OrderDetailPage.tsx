import { Link, useParams } from "react-router";
import { useIsFetching, useQueryClient } from "@tanstack/react-query";
import { useSession } from "../../app/sessionContext";
import { isNotFoundError } from "../../shared/api/errors";
import { formatCalendarDate, formatDateTime, formatPrice } from "../../shared/lib/format";
import { ErrorState, LoadingState, NotFoundState } from "../../shared/ui/AsyncState";
import { BuyAgainButton } from "./BuyAgainButton";
import { PendingPaymentAction } from "./PendingPaymentAction";
import { StatusHistory } from "./StatusHistory";
import { OrderLifecyclePanel } from "./OrderLifecyclePanel";
import { orderKeys, useMemberOrder } from "./ordersApi";
import { orderStatusLabel } from "./statusLabels";

export function OrderDetailPage() {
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
    return <LoadingState label="Loading order details…" />;
  }
  return (
    <MemberOrderDetail
      key={`${session.member.id}:${orderId}`}
      memberId={session.member.id}
      orderId={orderId}
    />
  );
}

function MemberOrderDetail({ memberId, orderId }: { memberId: string; orderId: string }) {
  const queryClient = useQueryClient();
  const progressKey = orderKeys.detail(memberId, orderId);
  const refreshing = useIsFetching({ queryKey: progressKey }) > 0;
  const orderQuery = useMemberOrder(memberId, orderId);
  if (orderQuery.isPending) {
    return <LoadingState label="Loading your order details…" />;
  }
  if (orderQuery.isError && (!orderQuery.data || isNotFoundError(orderQuery.error))) {
    if (isNotFoundError(orderQuery.error)) {
      return (
        <NotFoundState title="Order not found">
          <p>This order may not exist or you may not have permission to view it.</p>
          <Link to="/orders">Return to order history</Link>
        </NotFoundState>
      );
    }
    return <ErrorState error={orderQuery.error} onRetry={() => void orderQuery.refetch()} />;
  }

  const order = orderQuery.data;
  return (
    <article className="order-detail" aria-labelledby="order-detail-heading">
      <h1 id="order-detail-heading">Order details</h1>
      <p>Order reference: {order.id}</p>
      <p>Placed: {formatDateTime(order.placedAt) ?? "Date unavailable"}</p>
      <p role="status">Current status: <strong>{orderStatusLabel(order.status)}</strong></p>
      <button
        type="button"
        className="button button--secondary"
        disabled={refreshing}
        onClick={() => void queryClient.invalidateQueries({ queryKey: progressKey })}
      >
        Refresh order progress
      </button>
      {refreshing ? <p role="status">Refreshing order progress…</p> : null}
      {orderQuery.isError ? (
        <ErrorState error={orderQuery.error} onRetry={() => void orderQuery.refetch()} />
      ) : null}
      {order.estimatedDeliveryDate ? (
        <p>
          Approximate delivery: {formatCalendarDate(order.estimatedDeliveryDate) ?? "Date unavailable"}
          {" — this is an estimate, not a guarantee."}
        </p>
      ) : null}
      <section aria-labelledby="order-items-heading">
        <h2 id="order-items-heading">Order items</h2>
        <ul className="order-items">
          {order.items.map((item) => (
            <li key={item.bookFormatId}>
              <h3>{item.title}</h3>
              <p>{item.format} — quantity {item.quantity}</p>
              <p>Unit price at order: {formatPrice({ amount: item.unitPrice, currency: order.currency })}</p>
              <p>Line total: {formatPrice({ amount: item.lineTotal, currency: order.currency })}</p>
            </li>
          ))}
        </ul>
      </section>
      {order.deliveryAddress ? (
        <section className="order-address" aria-labelledby="order-address-heading">
          <h2 id="order-address-heading">Delivery address saved with this order</h2>
          <p>{order.deliveryAddress.recipientName}</p>
          <p>{order.deliveryAddress.contactPhone}</p>
          <p>{order.deliveryAddress.addressLine1}</p>
          {order.deliveryAddress.addressLine2 ? <p>{order.deliveryAddress.addressLine2}</p> : null}
          <p>
            {order.deliveryAddress.locality}, {order.deliveryAddress.region}{" "}
            {order.deliveryAddress.postalCode}, {order.deliveryAddress.countryCode}
          </p>
        </section>
      ) : null}
      <section className="cart-summary" aria-labelledby="order-total-heading">
        <h2 id="order-total-heading">Order total snapshot</h2>
        <dl>
          <div><dt>Subtotal</dt><dd>{formatPrice({ amount: order.totals.subtotal, currency: order.currency })}</dd></div>
          <div><dt>Tax</dt><dd>{formatPrice({ amount: order.totals.tax, currency: order.currency })}</dd></div>
          <div><dt>Delivery</dt><dd>{formatPrice({ amount: order.totals.delivery, currency: order.currency })}</dd></div>
          <div><dt>Coupon discount</dt><dd>{formatPrice({ amount: order.totals.couponDiscount, currency: order.currency })}</dd></div>
          <div><dt>Points value</dt><dd>{formatPrice({ amount: order.totals.pointsValue, currency: order.currency })}</dd></div>
          <div className="cart-summary__payable"><dt>Payable</dt><dd>{formatPrice({ amount: order.totals.payable, currency: order.currency })}</dd></div>
        </dl>
      </section>
      <StatusHistory changes={order.statusHistory} />
      <OrderLifecyclePanel memberId={memberId} order={order} />
      {order.status === "PENDING_PAYMENT" ? (
        <PendingPaymentAction memberId={memberId} orderId={order.id} />
      ) : null}
      {order.status === "CONFIRMED" ? (
        <BuyAgainButton memberId={memberId} order={order} />
      ) : null}
      <p><Link to="/orders">Back to order history</Link></p>
    </article>
  );
}
