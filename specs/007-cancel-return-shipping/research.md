# F-007 Research

## Scope and evidence

This is a brownfield plan based on the approved F-007 specification, current source, OpenAPI contract, architecture tests, the project constitution, and `docs/engineering-standards.md`. The latest completed baseline available at planning is the F-006 full verification: `.\mvnw.cmd -B -ntp -o clean verify` passed with 547 tests, 0 failures, 0 errors, and 0 skips. No F-007 application changes or runtime checks have been made.

## Decisions

### 1. Keep module dependencies one-way

**Decision**: Order calls the new `shipping::fulfillment` named interface. Shipping does not depend on Order or Payment. Payment keeps its existing dependency on `order::payment-confirmation` and adds `order::refund-work`; Order does not call Payment.

**Rationale**: `order/package-info.java` currently permits `cart::order-checkout`, `catalog::order-stock`, and `member::order-address`. `payment/package-info.java` permits `order::payment-confirmation`, Contract, and Platform. `ModuleBoundaryTest` asserts these named boundaries. Direct Order → Payment calls would introduce a cycle. The existing `shipping` package is a declared module but is currently empty.

**Alternatives considered**:
- Order directly invokes Payment's refund service: rejected because Payment already depends on Order.
- Add a separate orchestration module: rejected because the architecture test fixes the business module set and F-007 does not justify another module.
- Let Shipping call Order: rejected because Order must call Shipping to calculate and snapshot the checkout estimate, which would form a cycle.

### 2. Persist refund intent in Order; process it from Payment

**Decision**: Create an Order-owned durable refund-work item when cancellation is accepted or operations accepts returned goods. Payment polls that work through a narrow Order named interface, invokes an order-scoped Payment refund capability with the action UUID as idempotency identity, and records the outcome back through the interface.

**Rationale**: `PaymentRefundService.refund` currently requires a payment-attempt ID, idempotency UUID, and amount. Order does not own the payment-attempt mapping. Payment already owns the captured-funds accounting and reconciliation for PROCESSING/UNKNOWN results. A durable Order work record prevents a process interruption between cancellation/return acceptance and refund initiation from losing the request.

**Alternatives considered**:
- Call the existing service directly from Order: rejected by module-cycle constraints and missing Order-owned payment-attempt information.
- Treat the HTTP retry as the only refund retry: rejected because the shopper may not retry after an accepted cancellation/return.
- Add a new event framework: rejected because no event infrastructure is currently present and durable polling fits the existing bounded job pattern.

### 2a. Allocate partial-return value from the immutable order snapshot

**Decision**: Once trusted operations accepts returned units, allocate the original order-level discount, tax, and redeemed points by the ratio of returned original merchandise subtotal to original order subtotal. Cash refund is returned merchandise subtotal minus allocated discount plus allocated tax minus allocated points value. Re-credit the allocated points, exclude delivery charges, and use deterministic cumulative rounding so sequential partial returns cannot over-allocate a discount, tax amount, point balance, or captured cash.

**Rationale**: The user clarified this policy on 2026-12-06. Order already preserves line prices, order subtotal, tax, discount, points value, delivery fee, and payable total. Using those snapshots avoids current-price drift and keeps return accounting independent from catalogue changes. The existing member-access migration seeds an `ADMIN` role, and registration assigns only `CUSTOMER`; adding `shipping:manage` to `ADMIN` provides an authorization boundary without creating a new staff-provisioning feature.

**Alternatives considered**:
- Refund original gross line price: rejected because it can ignore coupon/points already applied and exceed cash captured.
- Cash refund only: rejected by the user's selected policy because it omits proportional points re-credit.
- Refund delivery charge: rejected by the user's selected policy.

### 3. Separate cancellation and return point restoration from expiry restoration

**Decision**: Add Cart operations with stable adjustment identities for cancellation-point restoration and return-point re-credit. Reuse `CatalogOrderStockService.release` for cancellation. Keep `CartOrderCheckoutService.restoreExpiredOrder` unchanged.

**Rationale**: The current expiry method restores points and deletes the coupon redemption. F-007 explicitly keeps coupon redemption consumed on cancellation and restores partial-return points only after trusted goods acceptance. Calling the expiry method would violate the cancellation rule; writing Cart's tables from Order would violate module ownership.

**Alternatives considered**:
- Reuse `restoreExpiredOrder`: rejected because it reverses coupon redemption.
- Move Cart SQL into Order: rejected because it crosses a module's persistence boundary.

### 4. Extend checkout quote rather than add another quote route

**Decision**: Add an optional approximate delivery estimate to the existing `/api/v1/checkout/quote` response. Recalculate it from the verified address and current server-owned cart, include it in the review fingerprint, and snapshot it onto the placed Order.

**Rationale**: `OrderPlacementTransactionService.quote` already loads current Cart data, validates the saved address via `member::order-address`, and calculates the review token. The placement path recomputes that quote and rejects stale review tokens. Extending this path keeps the estimate, fee, and accepted order terms tied to the same server-side review.

**Alternatives considered**:
- A standalone `/shipping/estimate` endpoint: rejected as duplicate quote logic with no safe binding to the accepted checkout.
- Trust an ETA or delivery fee supplied by the client: rejected by server-derived pricing/security requirements.
- Change the F-004 fee: explicitly prohibited by F-007.

### 5. Use deterministic local delivery rules

**Decision**: Use an explicit local mapping from supported Indian PIN prefixes to approximate delivery-day bands. Calculate the date with injected `Clock` and UTC calendar dates. Unsupported prefixes yield an unavailable estimate; no default is fabricated.

**Rationale**: This meets the approved local/no-carrier scope while keeping the result deterministic and testable. The existing `PlatformConfig` provides `Clock.systemUTC()`. The estimate remains expressly approximate.

**Alternatives considered**:
- Live carrier or geocoding API: explicitly out of scope.
- One fixed ETA for every destination: rejected because the approved requirement is destination-specific.
- Guess a lead time for unknown destinations: rejected because it would turn missing data into a false promise.

### 6. Keep cancellation and return state separate from purchase snapshots

**Decision**: Add separate Order-owned cancellation, return, and refund-work records; extend order lifecycle status/history only for cancellation, shipment, and delivery. Keep return/refund progress independently queryable.

**Rationale**: The existing `Order` stores immutable price, benefit, address, and line snapshots with explicit `confirm`/`expire` transitions. The approved spec requires purchase facts to remain unchanged and return/refund progress to be distinct.

**Alternatives considered**:
- Rewrite original Order lines/status to represent returned quantities: rejected because it corrupts the purchase record and cannot represent partial returns safely.
- Put return acceptance only in Shipping: rejected because cumulative returned quantities must be serialized against the Order's immutable purchased quantities.

### 7. Use operations-only manual shipment updates

**Decision**: Shopper operations remain owner-scoped. Manual outbound/return progress uses an Order-owned operations controller/use case protected by `shipping:manage`, which calls the Shipping named interface and applies the matching Order transition. Add that authority only to the existing seeded `ADMIN` role; never grant it to `CUSTOMER` or through registration.

**Rationale**: The approved feature includes trusted manual updates but excludes carrier integration and shopper UI. Keeping the controller in Order preserves the one-way Order → Shipping dependency. `V2__member_access.sql` seeds `CUSTOMER` and `ADMIN` roles; `MemberRegistrationService` assigns `CUSTOMER`. Staff account provisioning remains outside this feature.

**Alternatives considered**:
- Public shopper shipment mutation: rejected as unsafe.
- Shipping directly mutates Order: rejected because it creates a module cycle.
- Add staff provisioning/UI to F-007: rejected as unapproved scope expansion.

### 8. Use existing persistence, API, and security practices

**Decision**: OpenAPI-first; additive Flyway only; PostgreSQL 18 Testcontainers; constructor injection; DTO boundaries; domain transitions; `Clock`; `BigDecimal`; bounded batch processing; owner checks and Problem Details.

**Rationale**: These are requirements in constitution v1.1.0 and `docs/engineering-standards.md` §§2–5 and §10. The full relevant checklist is copied into the plan's Constitution Check.

**Alternatives considered**: No new persistence, API, test, or security framework is justified. H2, direct cross-module repository access, client-owned totals/status, and external carrier dependencies are rejected.

## Current source landmarks

- `backend/src/main/java/com/bookworm/order/model/Order.java`: current lifecycle (`PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`), confirmation timestamp, immutable price/address/line facts, and explicit transitions.
- `backend/src/main/java/com/bookworm/order/service/OrderExpiryEffects.java`: existing transactional reuse point for Catalog stock release and Cart expiry restoration.
- `backend/src/main/java/com/bookworm/cart/order/CartOrderCheckoutService.java`: `restoreExpiredOrder` reverses both points and coupon redemption.
- `backend/src/main/java/com/bookworm/catalog/order/CatalogOrderStockService.java`: existing atomic `release` operation and per-book quantity validation.
- `backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java`: current checkout quote, owner-verified address, current offers, stale-review validation, and placement transaction.
- `backend/src/main/java/com/bookworm/member/order/OrderAddressService.java`: existing `member::order-address` interface returns an owned address DTO.
- `backend/src/main/java/com/bookworm/payment/api/PaymentRefundService.java`: existing named refund interface accepts payment-attempt ID, idempotency UUID, and amount.
- `backend/src/main/java/com/bookworm/payment/service/PaymentReconciliationService.java` and `PaymentRefundTransactionService.java`: existing pending refund reconciliation and reserved-amount ceiling.
- `backend/src/main/resources/db/migration/V2__member_access.sql` and `backend/src/main/java/com/bookworm/member/account/MemberRegistrationService.java`: existing `ADMIN`/`CUSTOMER` roles; registration assigns `CUSTOMER`.
- `api/openapi.yaml`: existing `/api/v1/checkout/quote`, order placement, and owner-scoped order reads.
- `docs/engineering-standards.md` §10: required AI-codegen checklist; §5.5: idempotency, state machines, and refund reconciliation.

## Open risks for the plan gate

1. Existing role infrastructure supports `ADMIN`; implementation must seed `shipping:manage` only onto that role and tests must prove a `CUSTOMER` cannot use operations routes. Provisioning actual Admin accounts remains out of scope.
2. Approve the initial supported PIN-prefix mapping and estimate-day bands before implementation. Missing/unsupported destinations must remain unavailable rather than receive a fabricated estimate.
3. Confirm delivery/return date boundaries remain based on UTC calendar dates, matching the existing `Clock.systemUTC()` baseline.
