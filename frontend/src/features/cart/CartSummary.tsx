import type { Cart } from "./cartApi";
import { formatPrice } from "../../shared/lib/format";

export function CartSummary({ cart }: { cart: Cart }) {
  const totals = cart.totals;
  return (
    <section className="cart-summary" aria-labelledby="cart-summary-heading">
      <h2 id="cart-summary-heading">Basket summary</h2>
      <dl>
        <div><dt>Subtotal</dt><dd>{formatPrice(totals.subtotal)}</dd></div>
        <div><dt>Tax</dt><dd>{formatPrice(totals.tax)}</dd></div>
        <div><dt>Delivery</dt><dd>{formatPrice(totals.delivery)}</dd></div>
        <div><dt>Coupon savings</dt><dd>{formatPrice(totals.couponDiscount)}</dd></div>
        <div><dt>Points savings</dt><dd>{formatPrice(totals.pointsValue)}</dd></div>
        <div className="cart-summary__payable"><dt>Payable</dt><dd>{formatPrice(totals.payable)}</dd></div>
      </dl>
    </section>
  );
}
