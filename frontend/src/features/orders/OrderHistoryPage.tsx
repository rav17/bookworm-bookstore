import { Link, useSearchParams } from "react-router";
import { useSession } from "../../app/sessionContext";
import { formatPrice, formatDateTime } from "../../shared/lib/format";
import { EmptyState, ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { useMemberOrders } from "./ordersApi";
import { orderStatusLabel } from "./statusLabels";

const defaultPageSize = 20;
const pageSizes = [1, 10, 20, 50, 100];

export function OrderHistoryPage() {
  const session = useSession();
  if (session.status === "guest") {
    return (
      <section>
        <h1>Sign in to view your orders</h1>
        <p><Link to="/sign-in" state={{ returnTo: window.location.pathname }}>Sign in</Link></p>
      </section>
    );
  }
  if (session.status !== "member") {
    return <LoadingState label="Loading your order history…" />;
  }
  return <MemberOrderHistory key={session.member.id} memberId={session.member.id} />;
}

function MemberOrderHistory({ memberId }: { memberId: string }) {
  const [searchParams, setSearchParams] = useSearchParams();
  const page = parsePage(searchParams.get("page"));
  const size = parseSize(searchParams.get("size"));
  const ordersQuery = useMemberOrders(memberId, page, size);

  if (ordersQuery.isPending) {
    return <LoadingState label="Loading your order history…" />;
  }
  if (ordersQuery.isError) {
    return <ErrorState error={ordersQuery.error} onRetry={() => void ordersQuery.refetch()} />;
  }

  const orderPage = ordersQuery.data;
  const totalPages = Math.max(1, Math.ceil(orderPage.totalElements / size));
  const hasPrevious = page > 0;
  const hasNext = page * size + orderPage.items.length < orderPage.totalElements;

  function navigateTo(nextPage: number, nextSize = size) {
    setSearchParams({ page: String(nextPage), size: String(nextSize) });
  }

  return (
    <section className="order-history" aria-labelledby="order-history-heading">
      <h1 id="order-history-heading">Order history</h1>
      {orderPage.totalElements === 0 ? (
        <EmptyState title="No orders yet">
          <p>Your orders will appear here after you place an order.</p>
          <Link className="button" to="/books">Browse books</Link>
        </EmptyState>
      ) : orderPage.items.length === 0 ? (
        <EmptyState title="No orders on this page">
          <p>There are no orders at this page number.</p>
          <button
            className="button button--secondary"
            type="button"
            onClick={() => navigateTo(Math.min(page - 1, totalPages - 1))}
          >
            Previous page
          </button>
        </EmptyState>
      ) : (
        <>
          <label className="order-history__page-size">
            Orders per page
            <select
              value={size}
              onChange={(event) => navigateTo(0, Number(event.currentTarget.value))}
            >
              {pageSizes.map((pageSize) => (
                <option key={pageSize} value={pageSize}>{pageSize}</option>
              ))}
            </select>
          </label>
          <ul className="order-list" aria-label="Your orders">
            {orderPage.items.map((order) => (
              <li key={order.id}>
                <article className="order-card">
                  <h2><Link to={`/orders/${order.id}`}>Order reference: {order.id}</Link></h2>
                  <p>Status: <strong>{orderStatusLabel(order.status)}</strong></p>
                  <p>
                    Placed:{" "}
                    <time dateTime={order.placedAt}>
                      {formatDateTime(order.placedAt) ?? "Date unavailable"}
                    </time>
                  </p>
                  <ul>
                    {order.items.map((item) => (
                      <li key={item.bookFormatId}>
                        {item.title} — {item.format}, quantity {item.quantity}
                      </li>
                    ))}
                  </ul>
                  <p>
                    Order total:{" "}
                    {formatPrice({ amount: order.totals.payable, currency: order.currency })}
                  </p>
                </article>
              </li>
            ))}
          </ul>
          <nav className="order-pagination" aria-label="Order history pages">
            <button
              className="button button--secondary"
              type="button"
              disabled={!hasPrevious}
              onClick={() => navigateTo(page - 1)}
            >
              Previous page
            </button>
            <p aria-live="polite">Page {page + 1} of {totalPages}</p>
            <button
              className="button button--secondary"
              type="button"
              disabled={!hasNext}
              onClick={() => navigateTo(page + 1)}
            >
              Next page
            </button>
          </nav>
        </>
      )}
    </section>
  );
}

function parsePage(value: string | null): number {
  const parsed = Number(value);
  return value !== null && Number.isSafeInteger(parsed) && parsed >= 0 ? parsed : 0;
}

function parseSize(value: string | null): number {
  const parsed = Number(value);
  return value !== null && Number.isSafeInteger(parsed) && pageSizes.includes(parsed)
    ? parsed
    : defaultPageSize;
}
