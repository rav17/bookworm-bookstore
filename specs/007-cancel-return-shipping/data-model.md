# F-007 Data Model

This is a design model, not an implementation schema. All associations remain inside their owning module; cross-module calls exchange immutable DTOs. Use an additive Flyway migration and index every foreign key.

## Order module

### Order (existing aggregate, extended)

| Field | Type | Rule |
|---|---|---|
| `status` | enum | Add `SHIPPED`, `DELIVERED`, and `CANCELLED`; transitions are explicit and lock-protected. |
| `estimated_delivery_date` | nullable `DATE` | Server-derived snapshot for a physical order; null for digital-only or unavailable estimate. Immutable after placement. |
| `confirmed_at` | existing `TIMESTAMPTZ` | Base for the strict 48-hour cancellation deadline. |
| purchase/address/line/price fields | existing | Immutable; cancellation/return does not rewrite them. |

Status history records confirmation, shipment, delivery, and cancellation. Return and refund status is queried separately and is not folded into the original payment status.

### CancellationRequest

| Field | Type | Rule |
|---|---|---|
| `id` | UUID PK | Stable operation identity; also supplies Payment refund idempotency identity. |
| `order_id`, `member_id` | UUID FK/value | The owning Order and server-derived member. |
| `idempotency_key` | normalized UUID/string | Scoped to member + order + cancellation operation; unique constraint prevents duplicate accepted cancellation. |
| `request_fingerprint` | fixed-length digest | Matching retry replays; mismatched key reuse is rejected. |
| `accepted_at` | `TIMESTAMPTZ` | Set only when the transition is accepted. |
| `refund_status` | enum | `NOT_STARTED`, `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; separate from order status. |

Rejected cancellation attempts do not create accepted-request, stock, points, or refund state.

### ReturnRequest and ReturnLine

`ReturnRequest` stores UUID, order/member IDs, idempotency key, canonical request fingerprint, `requested_at`, reason, status (`REQUESTED`, `IN_TRANSIT`, `RECEIVED`, `ACCEPTED`, `REJECTED`, `REFUND_PENDING`, `REFUNDED`), the unique associated return-shipment ID, configured return instructions, allocated cash-refund amount, and points-to-re-credit.

`ReturnLine` stores the immutable order-line identifier or book-format ID, requested quantity, accepted quantity, and the original-value allocation for the accepted quantity. Database constraints require positive quantities, unique line selection per request, one return request per member/order/idempotency key, and one request per order/request fingerprint so concurrent identical payloads with different keys cannot create duplicates. A locked Order transaction enforces that cumulative accepted/requested quantity never exceeds purchased quantity. Only physical lines are eligible.

Eligibility uses the Order's recorded delivery event and injected UTC `Clock`; a request date through the seventh UTC calendar date after delivery is allowed. Only reasons `DAMAGED`, `DEFECTIVE`, and `INCORRECT` are accepted. Partial line selections are valid. On trusted acceptance of returned goods, calculate the cash refund and points re-credit from immutable original line/order snapshots: allocate discount, tax, and redeemed points proportionally across returned units; exclude delivery charges; re-credit the proportional points and refund only the corresponding cash amount. Deterministic cumulative rounding must prevent later partial returns from exceeding the original allocations.

The allocation weight is `returned original merchandise subtotal / original order merchandise subtotal`. Cash refund is `returned merchandise subtotal - allocated coupon discount + allocated tax - allocated points value`; points re-credit equals the allocated points value at the existing INR 1 per point. Apply cumulative deterministic rounding in paise and whole points so the sum of sequential partial returns cannot exceed any original allocation.

### RefundWork

Order-owned durable work with UUID action ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, cash amount/currency, points adjustment (zero for a cancellation because that restoration is immediate), status, attempt/updated timestamps, and last safe outcome code. Enforce one work item per cancellation or accepted return. Payment claims/reads bounded pending work using the `order::refund-work` interface and records outcomes through that interface; it never receives Order repositories/entities.

The cancellation refund amount is the full captured payable, including delivery. Create Payment work only when that amount is positive; a zero-payable confirmed order has no captured funds to refund and reports `NOT_REQUIRED`. A return refund amount uses the pro-rata formula below and excludes delivery. Do not create Payment work for a zero-cash return; retain the points re-credit and report `NOT_REQUIRED` for its cash-refund status. Payment remains authoritative for captured funds, duplicate refunds, and the maximum remaining refundable amount.

## Shipping module

### Shipment

One outbound record per physical Order: UUID, order ID, status (`PENDING_PAYMENT`, `READY`, `SHIPPED`, `DELIVERED`, `CANCELLED`), immutable destination snapshot, accepted approximate delivery date, local PIN-prefix zone, and timestamps. Create the dormant intent at placement, make it READY on confirmation, and cancel it on expiry or accepted cancellation. Unique `order_id` prevents duplicate outbound shipments. No record for digital-only orders.

### ShipmentEvent

Append-only manual status event: UUID, shipment ID, target status, event time from `Clock`, trusted operator reference where available, and a safe bounded note/reference. Enforce legal transitions; do not store carrier credentials or sensitive personal data beyond the minimum delivery snapshot already held by Order/Shipping.

### ReturnShipment

One record per accepted ReturnRequest: UUID, return-request ID, status (`INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, `CLOSED`), instructions/reference, and timestamps. Unique `return_request_id` prevents duplicate return shipments.

### Delivery estimate

Pure local policy output, not a separate user-editable entity: approximate date, mapped PIN prefix/zone, and an approximation marker. A checked-in or configuration-supplied allowlist maps supported six-digit Indian PIN prefixes to coarse day bands. Validate prefix syntax and mapping at startup; unsupported prefixes produce no estimate. Use `Clock` and explicit UTC calendar-date calculations.

## Cart module

### GiftPointsAdjustment

An idempotent Cart-owned adjustment with stable UUID, member ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, whole points amount, and created timestamp. Enforce unique adjustment ID/source so retries cannot credit the same points twice. Order calls the Cart named interface with the stable source ID; no Order code writes Cart balance tables.

## Cross-module invariants

- Order owns cancellation, return decisions, and refund intent; Payment owns gateway refund state and amount ceiling; Shipping owns shipment records/events; Cart owns points balances; Catalog owns stock.
- A return-request fingerprint is unique per Order independently of its idempotency key; matching concurrent requests return the same accepted return.
- The Cart adjustment ledger is the idempotency boundary for cancellation point restoration and accepted-return points re-credit.
- A cancellation transaction changes Order + its accepted cancellation/refund-work record, cancels any READY shipment, and invokes existing Catalog release plus new Cart points-only restoration. Coupon redemption is unchanged.
- Refund outcome updates do not alter original payment facts or Order price snapshots.
- Return acceptance creates refund work only after trusted operations records receipt/acceptance; shipment progress alone is not refund authorization. The proportional points re-credit is applied once with a stable Cart adjustment identity, and Payment processes the associated cash amount. Cancellation refunds the full captured order amount, including the accepted delivery charge; return refunds exclude delivery.
- Add `shipping:manage` to the existing `ADMIN` role only. Registration continues to grant `CUSTOMER`; no member-facing path can assign the operations authority.
- IDs crossing module boundaries are opaque UUIDs with immutable DTO data; no JPA entity/repository crosses a module boundary.

## Migration and compatibility

Add tables/columns/constraints/indexes, the Cart points-adjustment ledger, and the `shipping:manage` authority assignment to the existing `ADMIN` role with a new Flyway migration selected after rechecking the migration directory. Never edit V1–V7. Verify both migration from an empty PostgreSQL database and upgrade from the current V7 schema. No backfill is required for existing orders; their new estimate is nullable and historical status remains unchanged. Registration remains limited to `CUSTOMER`.
