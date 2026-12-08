# F-004 Cart & Pricing: data model

This is the plan-stage model, derived from [spec.md](./spec.md). It documents intended storage and invariants; no migration has been written or applied.

## Entities and ownership

| Entity | Owner / storage | Fields and invariants |
|---|---|---|
| Member cart | Cart module, PostgreSQL | UUID `id`; unique `member_id` FK to `member_account`; selected coupon FK (nullable); `points_selected` nonnegative `BIGINT`; `version` for optimistic concurrency; created/updated timestamps. Member is derived from the authenticated principal, never supplied in JSON. |
| Member cart line | Cart module, PostgreSQL | `(cart_id, book_format_id)` unique key; positive `BIGINT` desired quantity. Cart FK cascades on deletion; book-format FK restricts deletion. Index reverse FK lookups as needed. Do not copy or trust catalogue price/stock in this table. |
| Guest basket | Cart module, `HttpSession` attribute | Opaque server-side map of book-format UUID to positive `long` quantity, plus a random guest-basket UUID for idempotent transfer. No price, member ID, client cart ID, session ID string, or coupon/points. Empty guest state is not persisted; HTTP session expiry clears it. Serialize mutation on the session object. |
| Guest-cart transfer marker | Cart module, PostgreSQL | Guest-basket UUID primary key, member UUID FK, transfer timestamp. Insert in the same transaction as the quantity merge. A repeated transfer for the same basket/member is a no-op; a token associated with a different member fails safely. Contains no session ID or cart contents. |
| Book format delivery class | Catalog module, existing `book_format` table | Add constrained `delivery_class` with `PHYSICAL` / `DIGITAL`, `PHYSICAL` default for pre-existing rows and `EBOOK` set to `DIGITAL`. Catalog exposes it only in its internal cart-read projection, alongside format price/currency and current book stock. Never return exact stock in the public cart response. |
| Coupon offer | Cart module, PostgreSQL | UUID ID; unique normalized code; kind (`FIXED` or `PERCENT`); exactly one of fixed INR amount or percentage; optional minimum merchandise subtotal and maximum discount; `starts_at` inclusive, `ends_at` exclusive; enabled flag. Require nonnegative bounds and percentage in `(0,100]`. Seed only explicit demo offers; no management endpoint. |
| Coupon redemption | Cart module, PostgreSQL | Coupon and member FKs; redemption timestamp; unique `(coupon_id, member_id)`. F-004 reads this to reject already-used one-use offers but never inserts a redemption. F-005 must insert it atomically with order placement. Order FK is deferred until the Order module owns an order table. |
| Member gift-points balance | Cart module, PostgreSQL | Member UUID primary/FK; nonnegative `BIGINT` available points; version. Treat an absent balance as zero and initialize it to zero when first created. F-004 reads and previews points only; no positive production grant source is in scope. Tests may seed a positive value. A later approved reward-granting design owns positive writes. |
| Cart response / price breakdown | Derived DTO; never persisted | Format ID, current format code and price, `long` quantity, calculated line subtotal, availability status, aggregate `long` count, merchandise subtotal, tax, delivery, coupon savings, applied point value, payable, currency, selected code/points, and the member's available points. Omit member-only balance for guests. Never expose a JPA entity. |

## Relationships

```text
MemberAccount 1 ── 0..1 MemberCart 1 ── * MemberCartLine * ── 1 BookFormat
MemberCart * ── 0..1 CouponOffer
CouponOffer 1 ── * CouponRedemption * ── 1 MemberAccount
MemberAccount 1 ── 0..1 GiftPointsBalance
Guest HttpSession ── 0..1 GuestBasket (session-only; no database owner row)
GuestBasket.transferId ── 0..1 GuestCartTransfer (idempotency marker only)
```

## Validation and calculation rules

1. A line is identified by the BookFormat ID, so two formats of the same book are separate lines but share one BookStock quantity. Adding/increasing checks the sum of all requested copies for that book. Reducing/removing a stale line remains allowed. Availability is advisory and does not reserve stock.
2. Resolve a format from Catalog on every read/mutation. Unknown format or unsupported currency is rejected without partial writes. For F-004, an unavailable existing line means its format remains resolvable but current stock is below its quantity; unknown format IDs are rejected on new additions. Catalog format deletion/deactivation is outside this feature, and any future removal must define guest-cart reconciliation first. Current scope supports INR; mixed currencies are not combined.
3. Use `BigDecimal`; line total is current unit price × desired quantity at scale 2. Merchandise subtotal is the sum of line totals. Tax is 12.2% of pre-benefit merchandise subtotal, rounded once to whole INR using `HALF_UP`, then represented at the API's two-decimal currency scale.
4. Physical delivery fee is INR 40 when at least one physical line exists and the pre-benefit merchandise subtotal is at most INR 499; above that it is zero. Digital-only and empty baskets have no fee. Tax, threshold, and fee are externalized configuration values, not constants in domain code.
5. Apply at most one valid member coupon to merchandise only. Fixed discount cannot exceed subtotal; percentage is capped by subtotal and rounds to paise `HALF_UP`. Coupon validity uses injected `Clock`; a coupon is active when `starts_at <= now < ends_at`, is enabled, meets the minimum subtotal, and is not redeemed by that member. The derived response retains an ineligible selected code with `couponEligible: false` and zero savings, rather than clearing it or blocking cart reads/edits. The flag is true for eligible selections and omitted when no coupon is selected.
6. Points are whole INR 1-per-point, applied after coupon to the remaining payable (including tax and delivery), bounded by the current member balance and remaining payable. A new request exceeding either bound fails without changing the prior valid selection. Guest points are always zero. Reads and selection changes do not debit points or redeem a coupon. If a previously valid selection becomes excessive after a price, cart, coupon or balance change, retain the count, apply zero points, and return `pointsEligible: false`; cart edits remain available. Omit the flag for zero selected points.
7. Final payable is `subtotal + tax + delivery - couponSavings - pointsValue`; it must never be negative. Empty basket totals and count are zero. On every response, recompute prices, eligibility, availability, count, and totals.
8. A sign-in merge combines identical format IDs and retains all quantities even if the result exceeds current stock. Insert the guest transfer marker and merge lines in one member-cart transaction; clear guest session state only after commit. A retry with the same transfer ID cannot duplicate quantities. The resulting line is returned as overstocked, not silently capped or dropped.

## Migration and compatibility

- Add only `V5__cart_pricing.sql`; preserve V1–V4. Use PostgreSQL constraints, named FKs, and indexes for foreign keys without duplicating unique/primary-key indexes.
- The V5 migration adds `book_format.delivery_class` with a safe physical default and explicitly classifies existing `EBOOK` rows as digital. This is additive and does not change F-003 public representations.
- Hibernate remains `ddl-auto: validate`; `open-in-view=false`. Verify empty-database migration, upgrade from V4, and Hibernate validation under PostgreSQL 18 Testcontainers.
- Existing catalogue price/availability and member session semantics remain unchanged. No cart mutation changes `book_stock`; only the future order feature reserves stock.
- **Rollback**: V5 is additive. If the application must be rolled back, deploy the prior application and leave the V5 column, tables, and any cart data untouched; the prior application does not use them. Withdraw behavior by disabling cart routes and forward-fixing. Do not drop cart data after users have written it; restore a pre-V5 backup only before live cart writes or with explicit data-loss approval. No Flyway undo migration is planned.
