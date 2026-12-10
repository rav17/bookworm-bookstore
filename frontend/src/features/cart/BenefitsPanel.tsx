import { useState } from "react";
import { Link } from "react-router";
import { useSession } from "../../app/sessionContext";
import { describeError } from "../../shared/api/errors";
import { useClearCartCoupon, useClearCartPoints, useSetCartCoupon, useSetCartPoints } from "./benefitsApi";
import type { Cart } from "./cartApi";
import { formatCount } from "../../shared/lib/format";

export function BenefitsPanel({ cart }: { cart: Cart }) {
  const session = useSession();
  const [couponCode, setCouponCode] = useState("");
  const [points, setPoints] = useState(String(cart.pointsSelected ?? ""));
  const [error, setError] = useState<string>();
  const setCoupon = useSetCartCoupon();
  const clearCoupon = useClearCartCoupon();
  const setPointsMutation = useSetCartPoints();
  const clearPoints = useClearCartPoints();
  const busy = setCoupon.isPending || clearCoupon.isPending || setPointsMutation.isPending || clearPoints.isPending;

  if (session.status !== "member") {
    return (
      <section className="benefits-panel" aria-labelledby="benefits-heading">
        <h2 id="benefits-heading">Member benefits</h2>
        <p>Sign in to preview coupons or points. <Link to="/sign-in" state={{ returnTo: "/cart" }}>Sign in</Link></p>
      </section>
    );
  }

  return (
    <section className="benefits-panel" aria-labelledby="benefits-heading">
      <h2 id="benefits-heading">Coupon and points preview</h2>
      <p>Preview only; benefits are not redeemed.</p>
      {cart.couponCode ? (
        <p role="status">
          Coupon {cart.couponCode} is {cart.couponEligible ? "eligible" : "not eligible"}.
        </p>
      ) : null}
      {cart.pointsSelected ? (
        <p role="status">
          {formatCount(cart.pointsSelected)} points selected{cart.pointsEligible === false ? " (not eligible)" : ""}.
        </p>
      ) : null}
      {cart.availablePoints === 0 ? <p>No points are available.</p> : null}

      <form
        onSubmit={(event) => {
          event.preventDefault();
          setError(undefined);
          setCoupon.mutate(couponCode.trim(), {
            onError: (cause) => setError(describeError(cause).message),
          });
        }}
      >
        <label>
          Coupon code
          <input
            autoComplete="off"
            value={couponCode}
            onChange={(event) => setCouponCode(event.currentTarget.value)}
          />
        </label>
        <button className="button button--secondary" type="submit" disabled={busy || couponCode.trim().length === 0}>
          Preview coupon
        </button>
        {cart.couponCode ? (
          <button
            className="button button--secondary"
            type="button"
            disabled={busy}
            onClick={() => {
              setError(undefined);
              clearCoupon.mutate(undefined, { onError: (cause) => setError(describeError(cause).message) });
            }}
          >
            Remove coupon
          </button>
        ) : null}
      </form>

      {cart.availablePoints !== undefined && cart.availablePoints > 0 ? (
        <form
          onSubmit={(event) => {
            event.preventDefault();
            const selected = Number(points);
            if (!Number.isSafeInteger(selected) || selected < 0 || selected > cart.availablePoints!) {
              setError(`Enter a whole number from 0 to ${cart.availablePoints}.`);
              return;
            }
            setError(undefined);
            setPointsMutation.mutate(selected, {
              onError: (cause) => setError(describeError(cause).message),
            });
          }}
        >
          <label>
            Points to use
            <input
              type="number"
              min="0"
              max={cart.availablePoints}
              step="1"
              inputMode="numeric"
              value={points}
              onChange={(event) => setPoints(event.currentTarget.value)}
            />
          </label>
          <p>Available points: {formatCount(cart.availablePoints)}</p>
          <button className="button button--secondary" type="submit" disabled={busy}>
            Preview points
          </button>
          {cart.pointsSelected ? (
            <button
              className="button button--secondary"
              type="button"
              disabled={busy}
              onClick={() => {
                setError(undefined);
                clearPoints.mutate(undefined, { onError: (cause) => setError(describeError(cause).message) });
              }}
            >
              Remove points
            </button>
          ) : null}
        </form>
      ) : null}
      {error ? <p role="alert" className="state state--error">{error}</p> : null}
    </section>
  );
}
