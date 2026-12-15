# Design Document

## Overview

Implement cancellation, partial returns, a destination-specific approximate delivery estimate, and trusted manual shipment progress in the existing Spring Boot modular monolith. Order owns order lifecycle, cancellation/return decisions, idempotency, and durable refund work. Order calls a narrow Shipping named interface for estimates and shipment records. Payment continues to depend on Order and polls Order's refund-work interface; Order never calls Payment. Cancellation reuses Catalog stock release and adds a points-only Cart reversal so the consumed coupon remains consumed. The existing F-004 delivery tariff and F-003 catalogue estimate remain unchanged.

**Branch**: `007-cancel-return-shipping` (not created) | **Date**: 2026-12-06 | **Spec**: [spec.md](requirements.md)

**Input**: Approved feature specification `specs/007-cancel-return-shipping/spec.md`.

**Status**: Implementation authorized; implementation in progress on 2026-12-06; implementation requires separate approval.

## Technical Context

**Language/Version**: Java 25; Spring Boot 4.1.3.

**Primary Dependencies**: Existing Spring MVC, Spring Security, Spring Data JPA, Spring Modulith 2.1.3, OpenAPI Generator, Flyway, PostgreSQL driver, and Maven Wrapper. No new runtime dependency is planned.

**Storage**: PostgreSQL 18. Additive Flyway migration(s) only; production migrations already applied are immutable. Current production schema ends at V7; verify the next migration number immediately before implementation.

**Testing**: JUnit, Spring test slices, Spring Modulith boundary tests, PostgreSQL 18 Testcontainers, and OpenAPI contract/conformance tests. No H2. Existing full-suite command from the repository root is `.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify`.

**Target Platform**: Existing backend service and PostgreSQL deployment; frontend/UI remains out of scope (F-009).

**Project Type**: Backend web service in the existing modular monolith.

**Performance Goals**: No new latency, throughput, or capacity target is specified. Keep cancellation and return acceptance bounded to one order and a capped number of lines; batch refund work using the existing bounded-job pattern.

**Constraints**:
- OpenAPI-first; update `api/openapi.yaml` before generated interfaces/controllers.
- Preserve ownership checks, Problem Details, session/CSRF behavior, UUID identifiers, constructor injection, service-owned transactions, and `Clock`-based time.
- Keep Order → Shipping and Payment → Order dependency directions; do not introduce module cycles or cross-module repository/entity access.
- Do not change the F-004 tariff, F-003 catalogue estimate, original order/payment/item snapshots, or F-005 15-minute payment cutoff.
- No live carrier integration, shopper UI, or new staff-account provisioning feature.
- External refund execution remains behind the Payment module and its existing reconciliation rules.

**Scale/Scope**: One backend feature across Order, Shipping, Cart, Payment, Member role-authority mapping, OpenAPI, Flyway, and focused tests. No frontend or deployment changes.

## Constitution Check

**Gate before Phase 0: PASS.** This plan is a brownfield change grounded in the approved spec, current module APIs, existing migrations, and the engineering standards. No stack change or new runtime dependency is proposed.

The design covers the required `docs/engineering-standards.md` §10 AI-codegen checklist:

### Contract and structure
- [x] Trace the change to F-007 requirements and acceptance scenarios in `spec.md`.
- [x] Update OpenAPI first; generated interfaces remain implemented by controllers.
- [x] Keep package-by-feature; use Order → Shipping, Order → existing Cart/Catalog/Member APIs, and Payment → Order named interfaces only.
- [x] Keep JPA entities out of controllers; use explicit request/response DTOs.

### Persistence
- [x] Use additive Flyway migration(s); preserve `ddl-auto=validate` and `open-in-view=false`.
- [x] Use `NUMERIC`/`BigDecimal` plus currency for money; lazy associations; indexed foreign keys.
- [x] Enforce ownership, quantity, idempotency, return-line, and shipment uniqueness invariants in the database as well as application code.

### Security and integrity
- [x] Preserve deny-by-default security and enforce owner-derived access on every shopper cancellation/return read or write.
- [x] Never accept client-supplied owner, order status, shipment status, delivery fee, total, or refund amount as authoritative.
- [x] Put operational shipment/return updates behind `shipping:manage`, assigned only to the existing `ADMIN` role; do not expose them as shopper operations or grant it through registration.
- [x] Enforce order/refund state transitions, per-member/per-operation idempotency, and replay fingerprint validation.
- [x] Reuse atomic stock release and conditional points restoration; serialize cancellation/return decisions with order locking and stable lock ordering.
- [x] Keep PAN/CVV, tokens, secrets, and gateway details out of F-007 storage, logs, DTOs, and exceptions; Payment remains the gateway boundary.
- [x] Return safe Problem Details; test unauthenticated, unauthorized, cross-owner, and invalid-transition behavior.

### Quality
- [x] Plan focused unit, web/security, PostgreSQL integration, concurrency, migration, and contract tests; no H2.
- [x] Use injected `Clock`, `BigDecimal`, and explicit domain transitions.
- [x] Record actual validation commands/results at implementation; distinguish unrun checks from passed checks.

**Post-design gate: PASS, subject to the risks recorded below.** The one-way dependency graph is Order → Shipping and Payment → Order; Shipping does not depend on Order or Payment, and Order does not depend on Payment. The existing `ADMIN` role is seeded in V2; grant `shipping:manage` only to that role, never to `CUSTOMER` or through member registration. New staff-account provisioning is out of scope.

## Complexity Tracking

No constitution deviation or additional module is proposed. The refund-work named interface and bounded Payment poller are required to preserve the existing Payment → Order dependency and durable retry behavior; a direct Order → Payment call is rejected because it would create a module cycle.

## Research

### F-007 Research

#### Scope and evidence

This is a brownfield plan based on the approved F-007 specification, current source, OpenAPI contract, architecture tests, the project constitution, and `docs/engineering-standards.md`. The latest completed baseline available at planning is the F-006 full verification: `.\mvnw.cmd -B -ntp -o clean verify` passed with 547 tests, 0 failures, 0 errors, and 0 skips. No F-007 application changes or runtime checks have been made.

#### Decisions

##### 1. Keep module dependencies one-way

**Decision**: Order calls the new `shipping::fulfillment` named interface. Shipping does not depend on Order or Payment. Payment keeps its existing dependency on `order::payment-confirmation` and adds `order::refund-work`; Order does not call Payment.

**Rationale**: `order/package-info.java` currently permits `cart::order-checkout`, `catalog::order-stock`, and `member::order-address`. `payment/package-info.java` permits `order::payment-confirmation`, Contract, and Platform. `ModuleBoundaryTest` asserts these named boundaries. Direct Order → Payment calls would introduce a cycle. The existing `shipping` package is a declared module but is currently empty.

**Alternatives considered**:
- Order directly invokes Payment's refund service: rejected because Payment already depends on Order.
- Add a separate orchestration module: rejected because the architecture test fixes the business module set and F-007 does not justify another module.
- Let Shipping call Order: rejected because Order must call Shipping to calculate and snapshot the checkout estimate, which would form a cycle.

##### 2. Persist refund intent in Order; process it from Payment

**Decision**: Create an Order-owned durable refund-work item when cancellation is accepted or operations accepts returned goods. Payment polls that work through a narrow Order named interface, invokes an order-scoped Payment refund capability with the action UUID as idempotency identity, and records the outcome back through the interface.

**Rationale**: `PaymentRefundService.refund` currently requires a payment-attempt ID, idempotency UUID, and amount. Order does not own the payment-attempt mapping. Payment already owns the captured-funds accounting and reconciliation for PROCESSING/UNKNOWN results. A durable Order work record prevents a process interruption between cancellation/return acceptance and refund initiation from losing the request.

**Alternatives considered**:
- Call the existing service directly from Order: rejected by module-cycle constraints and missing Order-owned payment-attempt information.
- Treat the HTTP retry as the only refund retry: rejected because the shopper may not retry after an accepted cancellation/return.
- Add a new event framework: rejected because no event infrastructure is currently present and durable polling fits the existing bounded job pattern.

##### 2a. Allocate partial-return value from the immutable order snapshot

**Decision**: Once trusted operations accepts returned units, allocate the original order-level discount, tax, and redeemed points by the ratio of returned original merchandise subtotal to original order subtotal. Cash refund is returned merchandise subtotal minus allocated discount plus allocated tax minus allocated points value. Re-credit the allocated points, exclude delivery charges, and use deterministic cumulative rounding so sequential partial returns cannot over-allocate a discount, tax amount, point balance, or captured cash.

**Rationale**: The user clarified this policy on 2026-12-06. Order already preserves line prices, order subtotal, tax, discount, points value, delivery fee, and payable total. Using those snapshots avoids current-price drift and keeps return accounting independent from catalogue changes. The existing member-access migration seeds an `ADMIN` role, and registration assigns only `CUSTOMER`; adding `shipping:manage` to `ADMIN` provides an authorization boundary without creating a new staff-provisioning feature.

**Alternatives considered**:
- Refund original gross line price: rejected because it can ignore coupon/points already applied and exceed cash captured.
- Cash refund only: rejected by the user's selected policy because it omits proportional points re-credit.
- Refund delivery charge: rejected by the user's selected policy.

##### 3. Separate cancellation and return point restoration from expiry restoration

**Decision**: Add Cart operations with stable adjustment identities for cancellation-point restoration and return-point re-credit. Reuse `CatalogOrderStockService.release` for cancellation. Keep `CartOrderCheckoutService.restoreExpiredOrder` unchanged.

**Rationale**: The current expiry method restores points and deletes the coupon redemption. F-007 explicitly keeps coupon redemption consumed on cancellation and restores partial-return points only after trusted goods acceptance. Calling the expiry method would violate the cancellation rule; writing Cart's tables from Order would violate module ownership.

**Alternatives considered**:
- Reuse `restoreExpiredOrder`: rejected because it reverses coupon redemption.
- Move Cart SQL into Order: rejected because it crosses a module's persistence boundary.

##### 4. Extend checkout quote rather than add another quote route

**Decision**: Add an optional approximate delivery estimate to the existing `/api/v1/checkout/quote` response. Recalculate it from the verified address and current server-owned cart, include it in the review fingerprint, and snapshot it onto the placed Order.

**Rationale**: `OrderPlacementTransactionService.quote` already loads current Cart data, validates the saved address via `member::order-address`, and calculates the review token. The placement path recomputes that quote and rejects stale review tokens. Extending this path keeps the estimate, fee, and accepted order terms tied to the same server-side review.

**Alternatives considered**:
- A standalone `/shipping/estimate` endpoint: rejected as duplicate quote logic with no safe binding to the accepted checkout.
- Trust an ETA or delivery fee supplied by the client: rejected by server-derived pricing/security requirements.
- Change the F-004 fee: explicitly prohibited by F-007.

##### 5. Use deterministic local delivery rules

**Decision**: Use an explicit local mapping from supported Indian PIN prefixes to approximate delivery-day bands. Calculate the date with injected `Clock` and UTC calendar dates. Unsupported prefixes yield an unavailable estimate; no default is fabricated.

**Rationale**: This meets the approved local/no-carrier scope while keeping the result deterministic and testable. The existing `PlatformConfig` provides `Clock.systemUTC()`. The estimate remains expressly approximate.

**Alternatives considered**:
- Live carrier or geocoding API: explicitly out of scope.
- One fixed ETA for every destination: rejected because the approved requirement is destination-specific.
- Guess a lead time for unknown destinations: rejected because it would turn missing data into a false promise.

##### 6. Keep cancellation and return state separate from purchase snapshots

**Decision**: Add separate Order-owned cancellation, return, and refund-work records; extend order lifecycle status/history only for cancellation, shipment, and delivery. Keep return/refund progress independently queryable.

**Rationale**: The existing `Order` stores immutable price, benefit, address, and line snapshots with explicit `confirm`/`expire` transitions. The approved spec requires purchase facts to remain unchanged and return/refund progress to be distinct.

**Alternatives considered**:
- Rewrite original Order lines/status to represent returned quantities: rejected because it corrupts the purchase record and cannot represent partial returns safely.
- Put return acceptance only in Shipping: rejected because cumulative returned quantities must be serialized against the Order's immutable purchased quantities.

##### 7. Use operations-only manual shipment updates

**Decision**: Shopper operations remain owner-scoped. Manual outbound/return progress uses an Order-owned operations controller/use case protected by `shipping:manage`, which calls the Shipping named interface and applies the matching Order transition. Add that authority only to the existing seeded `ADMIN` role; never grant it to `CUSTOMER` or through registration.

**Rationale**: The approved feature includes trusted manual updates but excludes carrier integration and shopper UI. Keeping the controller in Order preserves the one-way Order → Shipping dependency. `V2__member_access.sql` seeds `CUSTOMER` and `ADMIN` roles; `MemberRegistrationService` assigns `CUSTOMER`. Staff account provisioning remains outside this feature.

**Alternatives considered**:
- Public shopper shipment mutation: rejected as unsafe.
- Shipping directly mutates Order: rejected because it creates a module cycle.
- Add staff provisioning/UI to F-007: rejected as unapproved scope expansion.

##### 8. Use existing persistence, API, and security practices

**Decision**: OpenAPI-first; additive Flyway only; PostgreSQL 18 Testcontainers; constructor injection; DTO boundaries; domain transitions; `Clock`; `BigDecimal`; bounded batch processing; owner checks and Problem Details.

**Rationale**: These are requirements in constitution v1.1.0 and `docs/engineering-standards.md` §§2–5 and §10. The full relevant checklist is copied into the plan's Constitution Check.

**Alternatives considered**: No new persistence, API, test, or security framework is justified. H2, direct cross-module repository access, client-owned totals/status, and external carrier dependencies are rejected.

#### Current source landmarks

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

#### Open risks for the plan gate

1. Existing role infrastructure supports `ADMIN`; implementation must seed `shipping:manage` only onto that role and tests must prove a `CUSTOMER` cannot use operations routes. Provisioning actual Admin accounts remains out of scope.
2. Approve the initial supported PIN-prefix mapping and estimate-day bands before implementation. Missing/unsupported destinations must remain unavailable rather than receive a fabricated estimate.
3. Confirm delivery/return date boundaries remain based on UTC calendar dates, matching the existing `Clock.systemUTC()` baseline.

## Data Models

### F-007 Data Model

This is a design model, not an implementation schema. All associations remain inside their owning module; cross-module calls exchange immutable DTOs. Use an additive Flyway migration and index every foreign key.

#### Order module

##### Order (existing aggregate, extended)

| Field | Type | Rule |
|---|---|---|
| `status` | enum | Add `SHIPPED`, `DELIVERED`, and `CANCELLED`; transitions are explicit and lock-protected. |
| `estimated_delivery_date` | nullable `DATE` | Server-derived snapshot for a physical order; null for digital-only or unavailable estimate. Immutable after placement. |
| `confirmed_at` | existing `TIMESTAMPTZ` | Base for the strict 48-hour cancellation deadline. |
| purchase/address/line/price fields | existing | Immutable; cancellation/return does not rewrite them. |

Status history records confirmation, shipment, delivery, and cancellation. Return and refund status is queried separately and is not folded into the original payment status.

##### CancellationRequest

| Field | Type | Rule |
|---|---|---|
| `id` | UUID PK | Stable operation identity; also supplies Payment refund idempotency identity. |
| `order_id`, `member_id` | UUID FK/value | The owning Order and server-derived member. |
| `idempotency_key` | normalized UUID/string | Scoped to member + order + cancellation operation; unique constraint prevents duplicate accepted cancellation. |
| `request_fingerprint` | fixed-length digest | Matching retry replays; mismatched key reuse is rejected. |
| `accepted_at` | `TIMESTAMPTZ` | Set only when the transition is accepted. |
| `refund_status` | enum | `NOT_STARTED`, `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; separate from order status. |

Rejected cancellation attempts do not create accepted-request, stock, points, or refund state.

##### ReturnRequest and ReturnLine

`ReturnRequest` stores UUID, order/member IDs, idempotency key, canonical request fingerprint, `requested_at`, reason, status (`REQUESTED`, `IN_TRANSIT`, `RECEIVED`, `ACCEPTED`, `REJECTED`, `REFUND_PENDING`, `REFUNDED`), the unique associated return-shipment ID, configured return instructions, allocated cash-refund amount, and points-to-re-credit.

`ReturnLine` stores the immutable order-line identifier or book-format ID, requested quantity, accepted quantity, and the original-value allocation for the accepted quantity. Database constraints require positive quantities, unique line selection per request, one return request per member/order/idempotency key, and one request per order/request fingerprint so concurrent identical payloads with different keys cannot create duplicates. A locked Order transaction enforces that cumulative accepted/requested quantity never exceeds purchased quantity. Only physical lines are eligible.

Eligibility uses the Order's recorded delivery event and injected UTC `Clock`; a request date through the seventh UTC calendar date after delivery is allowed. Only reasons `DAMAGED`, `DEFECTIVE`, and `INCORRECT` are accepted. Partial line selections are valid. On trusted acceptance of returned goods, calculate the cash refund and points re-credit from immutable original line/order snapshots: allocate discount, tax, and redeemed points proportionally across returned units; exclude delivery charges; re-credit the proportional points and refund only the corresponding cash amount. Deterministic cumulative rounding must prevent later partial returns from exceeding the original allocations.

The allocation weight is `returned original merchandise subtotal / original order merchandise subtotal`. Cash refund is `returned merchandise subtotal - allocated coupon discount + allocated tax - allocated points value`; points re-credit equals the allocated points value at the existing INR 1 per point. Apply cumulative deterministic rounding in paise and whole points so the sum of sequential partial returns cannot exceed any original allocation.

##### RefundWork

Order-owned durable work with UUID action ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, cash amount/currency, points adjustment (zero for a cancellation because that restoration is immediate), status, attempt/updated timestamps, and last safe outcome code. Enforce one work item per cancellation or accepted return. Payment claims/reads bounded pending work using the `order::refund-work` interface and records outcomes through that interface; it never receives Order repositories/entities.

The cancellation refund amount is the full captured payable, including delivery. Create Payment work only when that amount is positive; a zero-payable confirmed order has no captured funds to refund and reports `NOT_REQUIRED`. A return refund amount uses the pro-rata formula below and excludes delivery. Do not create Payment work for a zero-cash return; retain the points re-credit and report `NOT_REQUIRED` for its cash-refund status. Payment remains authoritative for captured funds, duplicate refunds, and the maximum remaining refundable amount.

#### Shipping module

##### Shipment

One outbound record per physical Order: UUID, order ID, status (`PENDING_PAYMENT`, `READY`, `SHIPPED`, `DELIVERED`, `CANCELLED`), immutable destination snapshot, accepted approximate delivery date, local PIN-prefix zone, and timestamps. Create the dormant intent at placement, make it READY on confirmation, and cancel it on expiry or accepted cancellation. Unique `order_id` prevents duplicate outbound shipments. No record for digital-only orders.

##### ShipmentEvent

Append-only manual status event: UUID, shipment ID, target status, event time from `Clock`, trusted operator reference where available, and a safe bounded note/reference. Enforce legal transitions; do not store carrier credentials or sensitive personal data beyond the minimum delivery snapshot already held by Order/Shipping.

##### ReturnShipment

One record per accepted ReturnRequest: UUID, return-request ID, status (`INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, `CLOSED`), instructions/reference, and timestamps. Unique `return_request_id` prevents duplicate return shipments.

##### Delivery estimate

Pure local policy output, not a separate user-editable entity: approximate date, mapped PIN prefix/zone, and an approximation marker. A checked-in or configuration-supplied allowlist maps supported six-digit Indian PIN prefixes to coarse day bands. Validate prefix syntax and mapping at startup; unsupported prefixes produce no estimate. Use `Clock` and explicit UTC calendar-date calculations.

#### Cart module

##### GiftPointsAdjustment

An idempotent Cart-owned adjustment with stable UUID, member ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, whole points amount, and created timestamp. Enforce unique adjustment ID/source so retries cannot credit the same points twice. Order calls the Cart named interface with the stable source ID; no Order code writes Cart balance tables.

#### Cross-module invariants

- Order owns cancellation, return decisions, and refund intent; Payment owns gateway refund state and amount ceiling; Shipping owns shipment records/events; Cart owns points balances; Catalog owns stock.
- A return-request fingerprint is unique per Order independently of its idempotency key; matching concurrent requests return the same accepted return.
- The Cart adjustment ledger is the idempotency boundary for cancellation point restoration and accepted-return points re-credit.
- A cancellation transaction changes Order + its accepted cancellation/refund-work record, cancels any READY shipment, and invokes existing Catalog release plus new Cart points-only restoration. Coupon redemption is unchanged.
- Refund outcome updates do not alter original payment facts or Order price snapshots.
- Return acceptance creates refund work only after trusted operations records receipt/acceptance; shipment progress alone is not refund authorization. The proportional points re-credit is applied once with a stable Cart adjustment identity, and Payment processes the associated cash amount. Cancellation refunds the full captured order amount, including the accepted delivery charge; return refunds exclude delivery.
- Add `shipping:manage` to the existing `ADMIN` role only. Registration continues to grant `CUSTOMER`; no member-facing path can assign the operations authority.
- IDs crossing module boundaries are opaque UUIDs with immutable DTO data; no JPA entity/repository crosses a module boundary.

#### Migration and compatibility

Add tables/columns/constraints/indexes, the Cart points-adjustment ledger, and the `shipping:manage` authority assignment to the existing `ADMIN` role with a new Flyway migration selected after rechecking the migration directory. Never edit V1–V7. Verify both migration from an empty PostgreSQL database and upgrade from the current V7 schema. No backfill is required for existing orders; their new estimate is nullable and historical status remains unchanged. Registration remains limited to `CUSTOMER`.

## Interfaces

### specs/007-cancel-return-shipping/contracts/openapi-delta.yaml

Referenced by path only: 495 lines, over the 200-line limit.

## Testing Strategy

### Verification Plan

- Domain/unit: cancellation strictly before and at the 48-hour boundary; return window boundary; invalid transitions; supported/unsupported PIN prefixes; estimate repeatability with a fixed `Clock`.
- Web/security: unauthenticated 401; cross-owner reads/writes reveal no private data; ordinary member cannot use operations commands; `shipping:manage` can record valid manual progress only.
- PostgreSQL Testcontainers: additive migration from empty and current schema; migration constraints/indexes; `shipping:manage` belongs only to ADMIN; atomic cancellation effects; one return per matching payload/idempotency identity; partial return quantity and value accounting, including zero-cash returns.
- Concurrency: cancellation versus shipment update; concurrent cancellation/return requests; multiple refund work items against one captured payment; assert stock/points are restored once and successful + unresolved refunds never exceed capture.
- Payment reconciliation: PROCESSING/UNKNOWN refund reuses its action identity and never creates a second provider refund.
- Contract: regenerate OpenAPI interfaces and run repository contract validity/conformance checks; verify digital-only quote omits physical delivery estimate and physical quote preserves F-004 amount.
- Workflow regression: existing order placement, 15-minute expiry, payment confirmation, expiry coupon/points restoration, and F-003 catalogue delivery estimate remain unchanged.

### F-007 Quickstart Validation

#### Prerequisites

- Java 25 and the repository Maven Wrapper.
- PostgreSQL 18 Testcontainers support through the repository's approved Podman/Docker-compatible setup.
- Operators must provide supported shipping-estimate zones and return instructions before enabling production return intake; no real-world values are supplied by this feature.

#### Contract and focused tests

From the repository root:

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml -Dtest=ContractValidityTest,ContractConformanceTest test
```

Result: passed; 14 tests, 0 failures, 0 errors, 0 skipped. The OpenAPI contract and generated API handlers conformed.

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml "-Dtest=PaymentRefundIntegrationTest,OrderCancellationIntegrationTest,ModuleBoundaryTest,CancelReturnShippingMigrationTest,ShippingEstimateServiceTest,OrderPlacementIntegrationTest,OrderLifecycleIntegrationTest,ReturnValueAllocatorTest,ReturnRequestIntegrationTest,ContractValidityTest,ContractConformanceTest" test
```

Result: passed; 57 tests, 0 failures, 0 errors, 0 skipped. This includes PostgreSQL-backed cancellation, return, migration, lifecycle, refund, quote, contract, and module-boundary coverage.

#### Required behavior scenarios

1. **Estimate**: with a fixed clock, request checkout quote for a physical basket at two supported PIN prefixes; fee equals the unchanged F-004 tariff and the approximate dates follow the local mapping. A digital-only basket has neither physical fee nor delivery estimate. An unsupported prefix does not receive a fabricated ETA.
2. **Cancellation boundary**: a confirmed unshipped order cancels at `confirmedAt + 48 hours - 1 ns`; at exactly `confirmedAt + 48 hours` it is rejected. A zero-payable confirmed order reports `NOT_REQUIRED` and creates no Payment work. A shipped, expired, already-cancelled, or other member's order is rejected without side effects.
3. **Cancellation effects and retry**: matching key replay returns the original result; mismatched reuse is rejected. Stock and points restore once; coupon redemption remains consumed; cancellation status is immediate and refund status remains separate.
4. **Return eligibility and allocation**: delivered physical line(s) can be returned through the seventh UTC calendar date, with partial quantities. Digital items, excessive quantities, unsupported reasons, undelivered orders, and later dates are rejected. Concurrent identical return payloads with different idempotency keys create one request. No refund work or points re-credit exists until trusted operations accepts returned goods. Discount, tax, and redeemed points are allocated by returned merchandise subtotal/original subtotal; attributable points are re-credited, cash refund excludes delivery, and sequential partial returns cannot over-allocate original amounts.
5. **Refund recovery**: an UNKNOWN/PROCESSING gateway result retains the same action identity through retries and reconciliation. Concurrent cancellation/return refund work never exceeds remaining captured funds. A return fully covered by points creates no gateway refund work, but re-credits its allocated points and reports `NOT_REQUIRED` for cash refund.
6. **Operations and ownership**: a `CUSTOMER` cannot record shipment or return-receipt progress; a trusted `ADMIN` with `shipping:manage` can record only legal transitions. A member can read only their own cancellation and return records.
7. **Preserved behavior**: F-005 placement, 15-minute payment expiry, expiry coupon/points restoration, payment confirmation, and F-003 catalogue estimate retain their existing outcomes.

#### Full regression verification

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify
```

Result: **BUILD SUCCESS**, 564 tests, 0 failures, 0 errors, 0 skipped. The full backend build, migrations, module boundaries, contract checks, and PostgreSQL Testcontainers suite passed.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Cancel, Return & Shipping (F-007)

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-06
**Feature**: [spec.md](requirements.md)

##### Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

##### Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic
- [x] Acceptance scenarios cover the primary flows
- [x] Edge cases are identified
- [x] Scope is bounded to cancellation, shipping, and returns
- [x] Dependencies and assumptions are identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria, including the resolved policy decisions
- [x] User scenarios cover the primary flows
- [x] Success criteria can be verified without implementation details
- [x] No implementation details leak into the specification

##### Notes

- The user resolved cancellation/refund handling, return eligibility, and shipping scope on 2026-12-06. The specification is ready for user approval before planning.

## Unmapped Content

### Design Decisions

1. **Order is the lifecycle owner.** Add cancellation and return use cases in Order. Order serializes transitions, restores Catalog/Cart effects, and exposes a narrow `order::refund-work` interface for Payment.
2. **Shipping is a one-way dependency of Order.** Shipping owns deterministic estimate calculation and outbound/return shipment records behind `shipping::fulfillment`. It does not import Order types or call Order. Order supplies immutable DTOs and owns the HTTP/authorization orchestration.
3. **Payment drains durable refund work.** Order persists an eligible cancellation/accepted-return refund work item in the same transaction as the decision. A bounded Payment job reads it through `order::refund-work`, calls a Payment-owned refund operation by order ID and stable action ID, then records the outcome through that same Order interface. For returns, persist both cash-refund amount and points-to-re-credit only after trusted receipt acceptance. Payment's existing refund ledger, amount ceiling, and reconciliation remain authoritative.
4. **Cancellation/return benefit restoration differs from expiry.** Keep `restoreExpiredOrder` unchanged for expiry. Add Cart operations with stable adjustment identities that restore cancellation points without deleting coupon redemption and re-credit proportional points after return acceptance. Persist unique Cart adjustment IDs to make retries safe. Reuse existing Catalog stock release for cancellation.
5. **Use the existing checkout quote.** Extend `/api/v1/checkout/quote` with an optional estimate, calculated from the verified saved address and current server-derived cart. Include the estimate in the review fingerprint and immutable Order snapshot so placement rejects changed terms. Do not add a competing quote route or change the F-004 fee formula.
6. **Keep the operational surface separate.** Shopper endpoints expose order/cancellation/return state. Trusted shipment and return-receipt updates use operations-only endpoints protected by `shipping:manage`, assigned only to the existing `ADMIN` role; no staff UI, carrier integration, or staff-account provisioning is added.
7. **Use local, explicit delivery rules.** A checked-in/configured coarse Indian PIN-prefix-to-estimate-day mapping produces a deterministic, explicitly approximate date. Unsupported or malformed destinations produce no estimate and a safe validation/availability result; never silently invent a default destination.

### Architecture and Project Structure

The existing Spring Modulith module set remains unchanged. Add only named interfaces and direct dependencies required for the one-way graph:

```text
Order
 ├── cart::order-checkout        (existing; add idempotent points adjustments)
 ├── catalog::order-stock        (existing; reuse stock release)
 ├── member::order-address       (existing; verified saved address)
 └── shipping::fulfillment       (new; estimate + outbound/return shipment API)

Payment
 ├── order::payment-confirmation (existing)
 └── order::refund-work          (new; bounded durable refund work)

Shipping                         (no dependency on Order or Payment)
```

```text
api/openapi.yaml
backend/src/main/java/com/bookworm/
├── cart/order/                  # idempotent cancellation/return points adjustments
├── order/
│   ├── api/                     # named refund-work interface and DTOs
│   ├── model/                   # cancellation, return, refund-work, lifecycle changes
│   ├── persistence/             # Order-owned repositories/queries
│   ├── service/                 # transactional use cases and operations authorization
│   └── web/                     # generated-interface controllers
├── payment/
│   ├── api/                     # add order-scoped refund capability
│   └── job/                     # bounded Order refund-work processor
└── shipping/
    ├── api/                     # named fulfillment interface and immutable DTOs
    ├── model/                   # shipment, estimate policy, shipment events
    ├── persistence/
    └── service/
backend/src/main/resources/db/migration/V<next>__cancel_return_shipping.sql
backend/src/test/java/com/bookworm/
├── architecture/
├── order/
├── payment/
├── shipping/
└── workflow/
specs/007-cancel-return-shipping/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/openapi-delta.yaml
```

**Structure Decision**: Extend existing backend feature packages and the existing contract-first OpenAPI file. The proposed `V<next>` migration number is deliberately resolved from the actual migration tree during implementation rather than hard-coded in this planning artifact.

### Transaction and State Design

- Lock the Order row first for cancellation, return acceptance, and operational lifecycle updates; then lock/update its Shipping record. All paths use this order to avoid lock inversion.
- Cancellation acceptance requires owner match, `CONFIRMED`, not shipped, and `now < confirmedAt + 48 hours`. The order state/history, cancellation of any READY shipment, stock release, points-only restore, and cancellation record commit atomically. Create refund work only for a positive payable amount; zero-payable confirmed orders report `NOT_REQUIRED`. Coupon redemption is untouched.
- The cancellation idempotency key is scoped to member + order + operation; because cancellation is bodyless, fingerprint the canonical route/operation input and return the original result on matching replay. Keep the generic fingerprint-mismatch guard defensive; do not invent client instructions. A second key cannot cause a second transition or benefit reversal.
- Returns require owner match, delivered physical lines, an allowed reason, a request date within seven UTC calendar days after recorded delivery, and remaining quantities. Persist accepted line quantities and the return request atomically. Return shipment instructions/progress are associated with that request. A canonical request fingerprint prevents the same return payload from being accepted twice even with different idempotency keys. Refund work is created only after trusted operations accepts the returned goods. Allocate order-level discount, tax, and redeemed points using the ratio of returned original merchandise subtotal to original order subtotal. Cash refund is returned merchandise subtotal minus allocated discount plus allocated tax minus allocated points value; re-credit the allocated points and exclude delivery charges. Deterministic cumulative cent/whole-point rounding must prevent over-allocation.
- Create a dormant shipment intent with the immutable order estimate during placement; transition it to READY on payment confirmation and cancel it on expiry or accepted cancellation. This avoids starting fulfillment for unpaid orders while preserving the reviewed estimate.
- Order status history records confirmation, shipment, delivery, and cancellation transitions; return/refund progress remains in separate records and does not rewrite original purchase/payment snapshots.
- Payment refund work uses a stable action UUID and amount derived from the captured order balance for cancellation, or from accepted return-line allocations for returns. Payment reserves successful, processing, and unknown amounts against the existing captured-funds ceiling, and reconciliation retries the same refund identity. Returned points are re-credited once when operations accepts the returned goods; delivery charges are excluded from return refunds.
- Shipment estimate dates are computed using injected `Clock`, the platform's explicit UTC date basis, and the local PIN-prefix mapping. Store the accepted date with the order; digital-only orders have no delivery estimate or shipment.

### API Contract Plan

See [contracts/openapi-delta.yaml](#interfaces). The delta adds:
- an optional `deliveryEstimate` to `CheckoutQuote` and the accepted estimate to `Order`;
- owner-scoped cancellation creation/read and return creation/listing operations;
- operations-only manual shipment/return progress commands using `shipping:manage`.

Every write declares session security, CSRF expectation, idempotency where required, bounded request schemas, and Problem Details responses. Unknown/cross-owner resources must not disclose private order/address data. `Idempotency-Key` follows the repository's quoted UUID Structured Fields convention. The fragment is a design artifact; the canonical OpenAPI file is not changed during planning.

### Risks and Follow-up

| Risk | Handling / gate |
|---|---|
| The current app has an `ADMIN` role but no staff-account provisioning flow. | Add `shipping:manage` only to `ADMIN` using a migration; never grant it to `CUSTOMER` or via registration. Account provisioning remains out of scope and requires existing trusted setup. |
| No approved postal-zone dataset or fulfillment-origin assumptions exist. | Use a small explicit local mapping and return unavailable for unsupported prefixes. Confirm the initial supported-prefix set, origin assumptions, and estimate-day bands during task review; no live carrier or geocoding dependency. |
| No approved return-intake address/instruction text exists. | Keep instructions configuration-driven and do not invent a real address; confirm the local intake destination before enabling return requests outside tests. |
| The spec defines calendar days but not a timezone. | The approved design uses UTC to match `Clock.systemUTC()`; encode and test the seven-calendar-day boundary in UTC. |
| Payment has no current order-to-attempt lookup in its refund API. | Add an order-scoped internal refund operation in Payment; Payment resolves the captured attempt internally and keeps its amount ceiling and reconciliation policy. |
| F-007 has no shopper UI by design. | Validate API journeys; F-009 owns shopper screens. |
