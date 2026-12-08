# F-005 Orders: data model

This design is derived from the approved [specification](./spec.md) and current F-004 schema. It is not an applied migration or implementation. Order owns order records and snapshots; Cart, Catalog, and Member keep ownership of their existing data.

## Entities and ownership

| Entity | Owner / storage | Fields and invariants |
|---|---|---|
| Customer order | Order module, PostgreSQL `customer_order` | UUID ID; member FK; member-visible order reference; `PENDING_PAYMENT`, `CONFIRMED`, or `EXPIRED`; placement, expiry, and optional confirmation instants; INR subtotal, tax, delivery, coupon discount, points value, payable, currency; applied coupon ID (nullable); points used; immutable address snapshot (nullable for digital-only); optimistic version. `expires_at = placed_at + 15 minutes`; `PENDING_PAYMENT` can transition only to `CONFIRMED` before the cutoff or `EXPIRED` at/after it. |
| Order line | Order module, `order_line` | UUID; order FK; book and format IDs for provenance; title, format code, and delivery class snapshots; positive quantity; INR unit price and line total. Retain the snapshot even if current catalogue values later change. Same-book formats are separate lines but share one reserved stock row. |
| Order status history | Order module, `order_status_history` | Order FK; status; `changed_at`; exactly one initial `PENDING_PAYMENT` event and at most one `CONFIRMED` or `EXPIRED` event. Unique `(order_id, status)` protects duplicate transitions. |
| Order submission/idempotency | Order module, `order_submission` | Member FK; fixed operation name; client key; request fingerprint; order UUID FK (deferred until commit so the key and order can be created in the same transaction); creation timestamp. Unique `(member_id, operation, key)`; unique order ID. Retained while the order is retained; no unspecified key-expiry cleanup. |
| Checkout review | Derived Cart/Order DTO; not persisted | Canonical item selection, price breakdown, eligibility, selected address, member identity, and opaque review fingerprint. Fingerprint only detects stale reviewed terms; it never grants access or supplies trusted prices. |
| Stock reservation | Catalog-owned `book_stock` quantity, represented by order lines | Reduce shared `available_quantity` atomically at placement, grouped by `book_id`. Restore the same grouped quantity only in the transaction that changes the owning order from pending to expired. No separate reservation table is needed for this slice. |
| Coupon redemption | Cart module, existing `coupon_redemption` | Keep `(coupon_id, member_id)` primary key and add nullable order FK for linkage. F-005 inserts on placement and deletes only the row linked to that expired order. A confirmed order retains the redemption. |
| Gift-points balance | Cart module, existing `gift_points_balance` | Existing nonnegative `available_points`; debit/restore remains Cart-owned and is protected by a write lock/version. Order snapshots `points_used`; expiry restoration is keyed to the unique pending-to-expired transition. |
| Buy Again idempotency | Cart module, new `cart_buy_again_submission` | Member, operation, key, fingerprint of source order and immutable line inputs, and creation time; unique member/operation/key. Stored in the same transaction as the full basket merge so retries do not add twice. Does not become an order or consume benefits/stock. |
| Cart after placement | Cart module, existing `cart` / `cart_line` | Clear only the selections/coupon/points used by the accepted reviewed quote, with an optimistic cart version check. Concurrent later edits must not be erased by an old retry. |
| Address snapshot | Order module, embedded order fields or owned snapshot row | Recipient, contact phone, address lines, locality, region, postal code, and country code copied from an address verified through Member's owner-checked named API. No mutable Member entity or repository is accessed. |

## Relationships

```text
MemberAccount 1 ── * CustomerOrder 1 ── * OrderLine
CustomerOrder 1 ── * OrderStatusHistory
MemberAccount 1 ── * OrderSubmission * ── 1 CustomerOrder
CouponOffer 1 ── * CouponRedemption * ── 1 MemberAccount
CustomerOrder 0..1 ── * CouponRedemption (only the matching order can reverse its own use)
CustomerOrder 1 ── * OrderLine * ── 1 BookStock by book_id (logical stock effect; module API owns writes)
MemberCart 1 ── * MemberCartLine
MemberAccount 1 ── 0..1 GiftPointsBalance
```

The Order does not read or write Cart/Catalog/Member tables directly except for declarative foreign keys in the shared database schema. Runtime calls cross only named module APIs.

## Validation and state rules

1. Member identity comes from the authenticated principal. Owner ID, price, totals, status, stock, and point balance are never accepted from the request.
2. Checkout is member-only and nonempty. If any selected format is physical, an address ID must resolve to an address owned by that member. Digital-only checkout may omit it.
3. Rebuild the F-004 quote at review and again at placement. Recompute line price, quantity arithmetic, subtotal, tax, delivery, coupon, points, and payable using the existing Cart pricing rules and current Catalog offers. The order transaction rejects a stale review, invalid benefit, missing format, insufficient stock, or currency mismatch before commit.
4. Group quantities by `book_id` before reserving, because physical formats of one title share stock. Reject overflow and require every conditional update to affect one row. Sort book IDs before writes to reduce deadlock risk.
5. Store currency with every monetary total and use PostgreSQL `NUMERIC` / Java `BigDecimal`. Do not use PostgreSQL `money` or binary floating point.
6. The review fingerprint is computed from a stable, sorted representation of server-derived values. It includes member, format IDs/quantities, agreed price and benefit breakdown, and address selection/snapshot. Use a deterministic serialization/encoding with explicit version/domain prefix; never rely on map iteration order. Server recomputation remains mandatory.
7. Placement is one transaction across Order, Catalog, and Cart module APIs. A failed stock line, benefit debit, coupon uniqueness check, cart-version check, or DB write rolls back the order and all previous writes.
8. Idempotency keys are unique per member and operation. Compare request fingerprints before returning an existing order. Matching replays return the original result before consulting the now-cleared cart; mismatched reuse is rejected. The unique insert serializes simultaneous requests.
9. Confirmation and expiry serialize on the order row. Confirmation is valid only when `now < expires_at`; expiry is due when `now >= expires_at`. The status update/history insert and all release/restoration writes share one transaction. Duplicate work sees a terminal status and has no additional effect.
10. If an expired transition is discovered while confirming, commit the expiry/restoration and return a conflict response after the transaction completes; do not throw a rollback-triggering exception from inside the transaction after restoration.
11. The scheduler processes due pending orders in bounded batches using row locks and `SKIP LOCKED`. It is safe for multiple application instances. It provides eventual background cleanup, not a hard real-time scheduling guarantee; command paths enforce the exact cutoff synchronously.
12. List orders newest-first with the existing API's maximum page size of 100. Every detail or Buy Again request uses an owner-scoped lookup; unknown and other-member IDs return the same not-found behavior.
13. Buy Again requires the caller's own confirmed order. Cart validates all formats and aggregate same-book stock, then applies all target quantity additions atomically. If any line cannot be added in full, report every affected format and write no cart change. A repeated matching idempotency key cannot add lines a second time.
14. Address details and original book/format text are snapshots. Later catalogue/address edits cannot alter placed orders. Do not log address details or place them in exception text.

## Migration and compatibility

- Add `V6__orders.sql`; do not edit V1–V5. Create order header, lines, status history, and submission tables with UUID identifiers, explicit FK indexes, named constraints, valid-state checks, and numeric money columns. Add the nullable order link and FK index to `coupon_redemption`.
- Use a deferred FK from `order_submission.order_id` to `customer_order.id` so both can be inserted in one transaction while the unique submission key serializes concurrent retries.
- Configure JPA mappings to match the migration and keep existing `ddl-auto=validate` and `open-in-view=false`.
- Verify a fresh V1–V6 migration, an upgrade from V5, failed-migration rollback/retry, and Hibernate validation against PostgreSQL 18 Testcontainers.
- Rollback is application rollback with additive V6 objects left in place. Do not drop order, status, address snapshot, idempotency, or redemption data after writes have occurred. Withdraw the feature by rolling back the application and forward-fixing schema; restore a backup only before live writes or with explicit data-loss approval.
