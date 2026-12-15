# Design Document

## Overview

Implement member checkout review, idempotent order placement, private order history, a trusted payment-confirmation seam, unpaid-order expiry, and all-or-nothing Buy Again in the existing Spring modular monolith. The Order use case owns one PostgreSQL transaction spanning Order, Catalog stock, Cart benefits/cart selections, and Member address APIs. All prices and eligibility are recalculated server-side; order and address details are immutable snapshots. A scheduled expiry worker is backed by the same conditional state transition used by confirmation and request-time expiry handling.

**Branch**: `005-orders` (label resolved by Spec Kit; no Git branch created) | **Date**: 2026-12-05 | **Spec**: [spec.md](requirements.md)

**Input**: Approved feature specification for ORD-01–03 and CAT-10.

## Technical Context

**Language/Version**: Java 25
**Primary Dependencies**: Spring Boot 4.1.3, Spring MVC, Spring Security 7, Spring Data JPA, Spring Modulith 2.1.3, OpenAPI Generator 7.28.0
**Storage**: PostgreSQL 18; additive Flyway migration; Hibernate `ddl-auto=validate`, `open-in-view=false`
**Testing**: Maven Wrapper, JUnit, Spring test slices, PostgreSQL 18 Testcontainers via the repository's Podman-compatible configuration; OpenAPI request/response validation
**Target Platform**: Existing Spring Boot backend; no deployment platform or new runtime dependency is introduced
**Project Type**: Contract-first modular-monolith web API
**Performance Goals**: No feature-specific latency or throughput target is approved
**Constraints**: INR only; member session and CSRF conventions; server-computed pricing/ownership; no payment collection; one-use coupon and points rules from F-004; order confirmation strictly before the 15-minute expiry cutoff; no cross-module repository/entity access
**Scale/Scope**: One backend deployment and PostgreSQL database; the existing feature scope and public API only

## Project Structure

### Documentation (this feature)

```text
specs/005-orders/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/orders.yaml
```

### Source Code (US1–US3 implemented)

```text
api/openapi.yaml
backend/src/main/java/com/bookworm/
├── cart/order/                 # named checkout/benefit/cart-merge API
├── catalog/order/              # named current-offer and atomic-stock API
├── member/order/               # named owner-checked address snapshot API
└── order/
    ├── api/                    # payment-confirmation named API
    ├── mapping/                # internal-to-contract response mapping
    ├── model/                  # order aggregate, line/address snapshots, status
    ├── persistence/            # order reads/writes and expiry selection
    ├── service/                # transactional use cases
    ├── job/                    # scheduler adapter calls a separate transactional expiry service
    └── web/                    # generated-interface implementation and DTO mapping
backend/src/main/resources/db/migration/V6__orders.sql
backend/src/test/java/com/bookworm/
├── architecture/
├── cart/
├── catalog/
├── member/
└── order/
```

**Structure Decision**: Extend existing `backend/` modular-monolith package-by-feature layout and root `api/openapi.yaml`; no new project, dependency, UI, or deployment unit.

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This design introduces no constitution exception. The mandatory AI-codegen checklist in [engineering-standards.md §10](../../../docs/engineering-standards.md#10-ai-codegen-checklist) is addressed below. US1–US3 focused selectors, fresh/V5 migration checks, contract/module checks, the 26-test F-004 regression selector, and full `clean verify` have passed.

| Checklist obligation | F-005 plan |
|---|---|
| Trace to spec requirements and acceptance criteria | Routes, entities, and tests are mapped to FR-001–009 and SC-001–005 in the feature artifacts. |
| OpenAPI first; generated interfaces | Merge the reviewed feature contract into `api/openapi.yaml` before controllers; implement generated interfaces. |
| Package-by-feature; no internal cross-module access; constructor injection | Order calls only named APIs from Cart, Catalog, and Member. No new dependency or cycle is planned. |
| DTOs at HTTP boundary | Use explicit contract DTOs; no JPA entity is returned. |
| Flyway-only, additive schema; validate; no open-in-view | Add V6 only; preserve V1–V5 and current Hibernate settings. |
| Money, lazy associations, indexed FKs, database invariants | INR `NUMERIC` plus currency; `BigDecimal`; explicit lazy associations; named FK/unique/check constraints and indexes. |
| Deny-by-default and ownership | Member is derived from the authenticated principal; every order read/action checks ownership. Payment confirmation has no public shopper endpoint. |
| No client-controlled prices, totals, status, or owner | The client submits only the review fingerprint, address selection, and idempotency key; server rebuilds the quote and order. |
| Explicit state machine and idempotency | Conditional `PENDING_PAYMENT` transitions; unique member-scoped submission keys; mismatched reuse is a conflict response. |
| Atomic stock and locked balances | Conditional stock updates in deterministic book-ID order; Cart owns points/coupon debit and restore APIs using row locks/unique constraints. |
| No PAN/CVV/secrets; safe errors | F-005 has no payment data or public payment-status override; errors use shared Problem Details without SQL/stack details. |
| Focused and PostgreSQL integration tests | US1 checkout/placement, US2 lifecycle/history, US3 Buy Again, and dedicated contract/migration/module/error-mapping selectors passed, including fresh and V5-upgrade migration validation. Full `clean verify` passed: 469 tests, 0 failures/errors/skips. |
| Injected clock; no floating-point money | Use the shared UTC `Clock` for quote timestamps, status transitions, and expiry tests; use `BigDecimal`. |
| Dependency hygiene and actual results | No dependency changes were made. Full offline Maven `clean verify` passed: 469 tests, 0 failures/errors/skips. |

No unresolved specification clarification remains. **Operational limitation to review:** application timers are not hard real-time. The exact 15-minute cutoff will be enforced synchronously before confirmation and before a placement can depend on released stock; an idempotent scheduled sweep also processes abandoned orders without user traffic. A sweep can commit after the deadline if the process is delayed. No maximum production scheduler lag is specified by the approved requirements, so this plan does not claim a hard sub-second release guarantee.

## Complexity Tracking

No constitution violations or unjustified architectural layers are introduced. A single Order use-case transaction across module APIs is required by FR-003's all-or-nothing invariant and is supported by the existing single-deployable/single-database architecture. It does not introduce distributed transactions or a new dependency.

## Research

### Orders: brownfield baseline

2026-12-05, before F-005 implementation. The [roadmap](../../../docs/solution-plan.md#7-delivery-roadmap) assigns ORD-01 through ORD-03 and CAT-10 to Orders, separately from Payments. The [current architecture](../../../docs/architecture/solution/current/index.md) ends at cart preview. F-004 completed its 439-test full build; its manual API journey remains unrun.

The local graph located the [Order module declaration](../../../backend/src/main/java/com/bookworm/order/package-info.java); it is a placeholder, not a checkout service. The [canonical contract](../../../api/openapi.yaml) defines the existing cart operations. [Cart](../../../backend/src/main/java/com/bookworm/cart/service/CartService.java) owns price and benefit previews, [Catalog](../../../backend/src/main/java/com/bookworm/catalog/book/BookStock.java) owns shared book stock, and [Member](../../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java) restricts saved addresses to their owner. The [cart migration](../../../backend/src/main/resources/db/migration/V5__cart_pricing.sql) enforces one coupon redemption per member and nonnegative points. These are integration boundaries, not permission to access another module's internal repositories.

Baseline command run from `backend/` with PostgreSQL Testcontainers and process-local JVM heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**BUILD SUCCESS: 26 tests, 0 failures, 0 errors, 0 skipped** (member addresses 5, pricing 12, coupons 4, points 5). Finished `2026-12-05T11:03:13Z`. No existing failure in this selector. It did not exercise order placement, concurrency, confirmation, history or Buy Again. The full suite was not rerun for this specification.

##### Post-F-005 regression comparison

After implementation, the same selector was rerun from `backend/` with the same process-local JVM heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**BUILD SUCCESS: 26 tests, 0 failures, 0 errors, 0 skipped** (member addresses 5, pricing 12, coupons 4, points 5). The selector matches the pre-F-005 baseline. The full post-feature `.\mvnw.cmd -B -ntp -o clean verify` also passed with 469 tests and no failures, errors, or skips; this later full run includes these existing regression tests.

For planning, use the [engineering standards on idempotency and race safety](../../../docs/engineering-standards.md#55-idempotency-consistency-and-business-logic) and their official sources. The API guidance distinguishes a missing key, changed instructions and an in-flight submission. The commercial choices about reservation expiry and ordering unavailable items are not dictated by those sources.

#### Technical research and decisions

Research performed for the F-005 plan on 2026-12-05. The external references below are primary or authoritative sources, not implementation verification.

##### Checkout pricing and reviewed terms

- **Decision**: Cart remains the owner of F-004 pricing, coupon selection and points balance. Expose a narrow named checkout API for Order to request the current member quote and apply/reverse benefits. Order must recalculate the same server-side quote when placing; it never trusts browser-supplied amounts.
- **Decision**: Use a deterministic review fingerprint for the server-derived basket, price/benefit snapshot and selected address. Compare it to a fresh server-derived fingerprint during placement. Treat it only as a stale-review check, not authorization or proof that a client displayed the quote.
- **Rationale**: OWASP's [Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) says to recompute prices/discounts and ownership from trusted server state, and to enforce multi-step workflows and concurrency on the server. The existing `CartPricingService` is the canonical implementation of INR tax, delivery, coupon and point arithmetic; duplicating its formulas in Order would invite drift.
- **Alternatives considered**: Persisting each review as a quote table would add lifecycle/cleanup policy not required by the spec; accepting client totals would violate the security standard. A deterministic fingerprint avoids mutable quote storage, but it does not prevent a custom client from skipping the display step. The server still recalculates every amount and rejects changed terms.

##### Atomic order placement, stock, points, and coupon use

- **Decision**: One Spring `@Transactional` use case coordinates order, stock, Cart benefits, and cart clear through module APIs on the same datasource. The child module services use the default joining transaction; no network call or payment charge occurs inside it.
- **Decision**: Aggregate cart lines by shared `book_id`; use conditional `UPDATE book_stock SET available_quantity = available_quantity - :quantity WHERE book_id = :bookId AND available_quantity >= :quantity`, with a one-row result required per book. Process book IDs in deterministic order. Any failed line aborts the transaction.
- **Decision**: Cart owns coupon and points persistence. Debit points under a write lock, insert a unique coupon redemption linked to the placed order, and clear only the exact cart version/selections consumed. On expiry, the same Order transaction performs guarded stock release and calls Cart's order-linked benefit restoration.
- **Rationale**: Spring's [transaction annotation reference](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) places transaction semantics on Spring-managed service beans. Spring Data's [locking reference](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html) documents lock metadata on query methods. PostgreSQL's [UPDATE](https://www.postgresql.org/docs/18/sql-update.html), [row-level locking](https://www.postgresql.org/docs/18/explicit-locking.html), and [transaction isolation](https://www.postgresql.org/docs/18/transaction-iso.html) references support conditional updates and transaction serialization. PostgreSQL's [INSERT / ON CONFLICT](https://www.postgresql.org/docs/18/sql-insert.html) supports a narrowly targeted unique-key conflict path.
- **Alternatives considered**: A service-side “check stock then decrement” without a conditional update races under concurrent checkout. Direct Order access to Cart/Catalog repositories breaks the enforced module boundaries. A distributed transaction or payment call is unnecessary and forbidden by the F-005 payment boundary.
- **Caveat**: The conditional-update pattern is a project design decision based on PostgreSQL's atomic statement and locking behavior; the PostgreSQL documentation does not prescribe this exact bookstore query.

##### Idempotent placement and safe retries

- **Decision**: Require a member-scoped `Idempotency-Key` for placement. Store its request fingerprint and resulting order reference in an Order-owned submission record with a unique `(member_id, operation, key)` constraint. The transaction inserts the key/order reference before mutating stock or benefits and commits all together. A matching completed key returns the original order before reading current basket state; a differing fingerprint returns 422. A missing key returns 400.
- **Decision**: If the unique-key insert encounters an in-flight transaction, allow the database uniqueness check to serialize it; after commit, return the original result, and after rollback, allow the retry to proceed. If a database lock timeout is configured later, map only that known contention case to a retryable 409.
- **Rationale**: The IETF [Idempotency-Key Internet-Draft](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-09) describes random client keys, optional request fingerprints, matching retry behavior, conflict handling for concurrent duplicates, and the need to document expiry. This is a work-in-progress Internet-Draft, not an RFC; the project contract remains authoritative. No retention period is specified, so keys remain tied to retained orders rather than being silently purged.
- **Alternatives considered**: Client-only retry logic cannot establish whether a timed-out request committed; keeping only an in-memory key fails across restart/instances; a separately committed `PROCESSING` row requires recovery from abandoned rows and is unnecessary for this one-database transaction.

##### Confirmation, expiry, and exactly-once restoration

- **Decision**: Keep `PENDING_PAYMENT`, `CONFIRMED`, and `EXPIRED` as the only F-005 states. A trusted payment success may confirm only when `now < expires_at`; at or after the 15-minute deadline the order transitions to `EXPIRED`. Both paths lock the same order row and write state/history once. Expiry returns stock and points and removes only its own coupon redemption in that transaction.
- **Decision**: Add a bounded scheduled expiry sweep, using PostgreSQL row locks/`SKIP LOCKED`, plus synchronous due-order processing before confirmation and before a new checkout needs stock. Make restoration idempotent through the guarded state transition, not through an independently retryable “credit” call.
- **Rationale**: The specification requires a durable transition without shopper traffic and requires a late success not to reclaim inventory. Spring provides [task execution/scheduling abstractions](https://docs.spring.io/spring-framework/reference/integration/scheduling.html); PostgreSQL documents row locks and `SKIP LOCKED` in [SELECT](https://www.postgresql.org/docs/18/sql-select.html). Row-lock serialization ensures concurrent worker/confirmation attempts cannot both commit.
- **Alternatives considered**: Expiring only when the owner next reads their order would leave abandoned inventory and benefits reserved indefinitely. Confirming first and attempting a later compensating release could produce double restoration. Charging/payment-provider orchestration is outside F-005.
- **Operational risk**: A scheduled JVM task is not a hard real-time service; the business cutoff can be exact while the asynchronous database sweep runs later under scheduler or host delay. Request-time processing avoids allowing expired stock to block a later placement, but a strict maximum delay for idle-order row updates would require an explicit operational service-level decision not present in the spec.

##### Module boundaries, snapshots, and Buy Again

- **Decision**: Add named APIs rather than repository/entity imports: `cart::order-checkout`, `catalog::order-stock`, `member::order-address`, and `order::payment-confirmation`. Keep the direction of dependencies acyclic; Order depends on the first three, and F-006 can later depend on the last.
- **Decision**: Persist original title/format/price/quantity/amount and delivery-address values in Order-owned snapshots. Keep the current address ID only as provenance; do not resolve order detail from a mutable address row.
- **Decision**: Buy Again verifies ownership and confirmation in Order, then delegates one atomic, member-scoped, idempotent basket merge to Cart. It validates all lines against current offers and aggregate stock before any write.
- **Rationale**: The existing architecture enforces closed Spring Modulith modules, and the spec requires immutable purchase history and all-or-nothing basket changes. OWASP's business-logic guidance supports checking ownership per operation and treating client-supplied state as untrusted.
- **Alternatives considered**: Copying the current price/address at read time would rewrite history; calling Cart's line mutation repeatedly could leave partial merges; trusting a browser-supplied order owner or product price would violate authorization/business rules.

##### Selected official guidance and applicable limits

| Source | Finding applied | Limit |
|---|---|---|
| [Spring transaction annotations](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) | Put the transaction boundary on a Spring-managed use-case service. | Does not itself guarantee remote/distributed atomicity; F-005 stays on one datasource. |
| [Spring Data JPA locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html) | Apply explicit lock metadata to targeted repository reads where row serialization is needed. | The API documentation's example uses `READ`; the concrete write-lock mode remains implementation-specific and must be verified with PostgreSQL tests. |
| [PostgreSQL 18 UPDATE](https://www.postgresql.org/docs/18/sql-update.html), [locking](https://www.postgresql.org/docs/18/explicit-locking.html), and [isolation](https://www.postgresql.org/docs/18/transaction-iso.html) | Use an atomic predicate/update and serialize per-order/benefit state transitions. | The bookstore's multi-line order transaction is a design built on these primitives, not a verbatim vendor recipe. |
| [IETF Idempotency-Key draft -09](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-09) | Key, request fingerprint, duplicate retry, mismatch, concurrent-request, and expiry documentation behavior. | Internet-Draft only; it may change and is not an RFC. Keep behavior explicitly documented in our contract. |
| [OWASP Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) | Server recomputation, per-request ownership, workflow enforcement, and race-aware testing. | General application security guidance; map to F-005's own acceptance criteria. |
| [Spring task scheduling](https://docs.spring.io/spring-framework/reference/integration/scheduling.html) and [PostgreSQL SELECT](https://www.postgresql.org/docs/18/sql-select.html) | Use an idempotent bounded expiry worker and row-lock selection so duplicate workers are safe. | No hard real-time run guarantee or agreed maximum delay is established by these sources. |

#### Requirements decisions (2026-12-05)

The user selected a 15-minute unpaid hold rather than 30 minutes, with stock, coupon use and points restored once at expiry. The shorter hold returns scarce copies sooner. They also selected all-or-nothing Buy Again rather than adding just the available lines, so a shopper never receives a partially reconstructed basket without choosing it. These choices resolve FR-006 and FR-009.

#### Plan approval record (2026-12-05)

The user approved the F-005 plan to proceed to task generation. The tasks and cross-artifact analysis were subsequently reviewed and implementation was approved, accepting the documented eventual expiry-sweep limitation. The approval is limited to the F-005 scope; payment collection and the other deferred features remain out of scope.

## Data Models

### F-005 Orders: data model

This design is derived from the approved [specification](requirements.md) and current F-004 schema. It is not an applied migration or implementation. Order owns order records and snapshots; Cart, Catalog, and Member keep ownership of their existing data.

#### Entities and ownership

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

#### Relationships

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

#### Validation and state rules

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

#### Migration and compatibility

- Add `V6__orders.sql`; do not edit V1–V5. Create order header, lines, status history, and submission tables with UUID identifiers, explicit FK indexes, named constraints, valid-state checks, and numeric money columns. Add the nullable order link and FK index to `coupon_redemption`.
- Use a deferred FK from `order_submission.order_id` to `customer_order.id` so both can be inserted in one transaction while the unique submission key serializes concurrent retries.
- Configure JPA mappings to match the migration and keep existing `ddl-auto=validate` and `open-in-view=false`.
- Verify a fresh V1–V6 migration, an upgrade from V5, failed-migration rollback/retry, and Hibernate validation against PostgreSQL 18 Testcontainers.
- Rollback is application rollback with additive V6 objects left in place. Do not drop order, status, address snapshot, idempotency, or redemption data after writes have occurred. Withdraw the feature by rolling back the application and forward-fixing schema; restore a backup only before live writes or with explicit data-loss approval.

## Interfaces

### specs/005-orders/contracts/orders.yaml

Referenced by path only: 449 lines, over the 200-line limit.

## Testing Strategy

### Verification Plan

| Requirement / outcome | Planned verification |
|---|---|
| FR-001–003, SC-001 | PostgreSQL integration test for review non-mutation, physical/digital address rules, reviewed amount snapshots, single successful transaction, and rollback of all effects on any failed step. |
| FR-004, US1/AC3, SC-002–003 | Missing key; same-key replay after cart clear; same key/different review; concurrent same-key submission; two-member same-key isolation. Assert one order and one set of side effects. |
| FR-003, US1/AC4, SC-002 | Parallel last-copy orders, including two formats of one book. Assert exactly one success, stock never negative, and the losing cart/coupon/points remain unchanged. |
| FR-005–006, US2/AC3–4, SC-004 | Unit/domain and PostgreSQL tests for unauthorized transition, duplicate trusted confirmation, confirmation at 14:59:59.999, expiry at exactly 15:00, repeated expiry, and confirmation-vs-expiry race. |
| FR-007, US2/AC1–2, SC-003–004 | Security/HTTP tests for empty/newest-first history, cross-member 404, and immutable item/address/price snapshots after catalogue/address edits. |
| FR-008–009, US3/AC1–2, SC-005 | All-or-nothing Buy Again with same-book formats, insufficient/removed format, current basket, current pricing, and retry. Assert zero partial lines, stock, benefits, or orders on failure. |
| Constitution / module boundary | `ModuleBoundaryTest` and relevant architecture tests pass with only named-interface dependencies. |
| Contract/schema | OpenAPI parser and generated interface compilation; fresh PostgreSQL 18 V1–V6 migration and upgrade from V5; Hibernate schema validation. |
| Regression | The 26-test F-004/member baseline and full Maven `clean verify` both passed after implementation; see [tasks.md](tasks.md) and [research.md](#research) for exact evidence. |

**Validation performed**: source, contract, architecture, approved specification, constitution, and engineering standards were reviewed before implementation; official technical sources are recorded in [research.md](#research). F-005 focused acceptance, migration, contract, architecture, baseline regression, and full backend verification all passed. Manual UI journeys were not run; this feature is backend-only and its criteria are covered by integration/contract tests.

### F-005 Orders: validation quickstart

This guide records the verified F-005 backend selectors and the remaining manual acceptance procedures. US1–US3, schema/contract checks, and full backend verification are complete. Manual UI journeys were not run; the feature is backend-only.

#### Prerequisites

- JDK 25 and the repository Maven Wrapper.
- The repository's PostgreSQL 18 Testcontainers/Podman setup, as documented in [docs/runbook.md](../../../docs/runbook.md).
- A clean disposable test database; do not point tests at a personal or shared database.
- The F-005 OpenAPI changes merged into the canonical [api/openapi.yaml](../../../api/openapi.yaml) and generated interfaces compiled.

#### Completed focused backend validation

Run from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test
```

**Passed**: 9 tests, 0 failures/errors/skips. The fixed-clock lifecycle tests cover confirmation/expiry boundaries, restoration, repeated and late confirmation, placement-time stock reuse, and a concurrent confirmation/expiry race. History tests cover empty/newest-first results, page-size bounds, immutable snapshots, and cross-member 404.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,ModuleBoundaryTest" test
```

**Passed**: 20 tests, 0 failures/errors/skips, covering checkout/placement, contract validity, and module boundaries.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrdersMigrationTest,ProblemFactoryTest,ContractValidityTest,ModuleBoundaryTest" test
```

**Passed**: 56 tests, 0 failures/errors/skips. Fresh-schema and V5-upgrade migration paths, Hibernate schema validation, contract validity, module boundaries, and shared Problem Details were verified.

#### Verified US3 Buy Again validation

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest" test
```

**Passed**: 3 tests, 0 failures/errors/skips. Coverage includes confirmed-order ownership and status, current terms and existing basket quantities, matching-key replay, unavailable/removed formats, all affected-format error fields, and all-or-nothing state preservation.

The combined F-005 regression selector also passed:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest,OrderLifecycleIntegrationTest,OrderHistorySecurityTest,OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,OrdersMigrationTest,ModuleBoundaryTest,ProblemFactoryTest,ProblemFormatTest,UnexpectedErrorLoggingTest" test
```

**Passed**: 97 tests, 0 failures/errors/skips. This covers Buy Again, checkout/placement, order lifecycle/history, contract, migration, module boundary, and error mapping.

The F-004 member/catalogue/cart regression selector was rerun and matched its pre-feature baseline:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**Passed**: 26 tests, 0 failures/errors/skips (baseline: 26 tests, 0 failures/errors/skips).

Full backend verification:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Passed**: 469 tests, 0 failures/errors/skips; `BUILD SUCCESS`.

#### Required acceptance journeys

1. **Review and place**: sign in as a member with a nonempty basket, one owned address for physical formats, a coupon, points, and seeded stock. Review the INR 460 example. Assert review leaves order count, stock, coupon usage, points, and cart unchanged. Place with a fresh `Idempotency-Key`; assert a single pending order, immutable amount/address/line snapshots, exact stock and benefit effects, and only the reviewed cart selections cleared.
2. **Stale review and idempotency**: change price, basket, selected address, coupon eligibility, or points between review and placement and assert a conflict with no side effects. Replay the original successful request after cart clearing and assert the same order/result. Reuse its key with a different address/review fingerprint and assert 422.
3. **Concurrency**: issue two independent transactions for the last shared copy across formats. Assert exactly one order succeeds and the other member retains the entire basket and benefits. Concurrent same-key requests must produce at most one order and one reservation.
4. **History and authorization**: verify empty/newest-first list, immutable snapshots after catalogue/address edits, and that another member cannot read detail or invoke Buy Again. Missing and inaccessible order references must not reveal private data.
5. **Confirmation and expiry**: with the injected fixed `Clock`, confirm before `expires_at`; verify a duplicate trusted confirmation has no additional effects. For a separate order, assert pending at `14:59:59.999`, then run due processing at exactly `15:00:00`; assert expired history, restored stock/points, reversed linked coupon use, and no effect from repeated expiry or late confirmation. Include a parallel confirmation/expiry race.
6. **Buy Again**: merge the full confirmed order into an existing basket using current offers. Verify current prices are only previewed, no order/stock/benefit changes occur, and retrying the same key does not double-add. Make one format unavailable and assert every affected format is reported and the basket remains byte-for-byte unchanged.
7. **Contract and schema**: validate the merged OpenAPI contract and generated MVC interfaces; verify error responses and cookie/CSRF behavior. Test fresh V1–V6 migration, upgrade from V5, and rollback/retry of a deliberately failing migration in an isolated database.

#### Evidence and limits

The verification table in [tasks.md](tasks.md) links SC-001–SC-005 to the integration assertions, exact commands, and results. The fixed-clock integration test verifies the exact business cutoff; the scheduled worker's production lag is not asserted as a hard real-time SLA. The manual end-to-end journeys above were not separately run; no UI is part of F-005.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Orders (F-005)

**Purpose**: Validate completeness and readiness before planning.  
**Created**: 2026-12-05  
**Feature**: [Orders](requirements.md)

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
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

##### Notes

- Draft review: 12 of 16 criteria satisfied. FR-006 leaves the expiry deadline and restoration rule open; US3/AC2 and FR-009 do not yet determine the resulting basket. Resolve both before requesting approval for planning. Measurable outcomes describe future tests, not current F-005 behavior.
- Second review: **16/16** after the user selected a 15-minute unpaid hold and all-or-nothing Buy Again. US2/AC4 and SC-004 now specify stock, coupon and points outcomes on both sides of the deadline; US3/AC2 and SC-005 specify zero basket changes if even one format cannot be added. All nine requirements map to scenarios across the three stories. This is a requirements review, not runtime verification of Orders.

## Unmapped Content

### Architecture and Design Decisions

1. **Keep the modular monolith and transaction boundary.** `OrderApplicationService` owns each mutating use case's `@Transactional` boundary. Module APIs participate in the same PostgreSQL transaction; they do not call remote services. Order calls `cart::order-checkout`, `catalog::order-stock`, and `member::order-address` named interfaces. The Order package exposes a narrow `order::payment-confirmation` interface for F-006. The `Order` module does not depend on Payment.
2. **Use a non-consuming review fingerprint.** `GET /api/v1/checkout/quote` returns a canonical, server-calculated quote and a deterministic SHA-256 review fingerprint over the member, basket selections, relevant current prices/benefits, and selected address. `POST /api/v1/orders` sends that fingerprint and address selection. Order recalculates and compares the quote inside its placement transaction. This is a stale-review guard only, not an authorization token or price source; never accept client totals or trust the fingerprint instead of recomputing. No persistent quote table or extra quote expiry policy is needed.
3. **Snapshot agreed terms.** Persist order lines, price breakdown, delivery class, selected address details, and status history so later catalogue/address edits cannot rewrite the receipt. Keep address data private behind owner checks.
4. **Make placement and benefits atomic.** Insert a member-scoped `OrderSubmission` key/fingerprint and the order, reserve aggregated shared `BookStock` quantities, capture the coupon/points through Cart's public API, write immutable lines/history, and clear only the cart state represented by the submitted review, all in one transaction. Any validation, stock, benefit, or persistence failure rolls back every write. Use a row-level conditional decrement (`available_quantity >= requested`) and verify one affected row per book, with book UUIDs processed in stable order. A conflict on the same submission key waits on the unique key; after the first transaction commits it returns the original order, and after rollback it can proceed. A different fingerprint for that key returns 422.
5. **Keep retry behavior tied to the original result.** Check a prior member+operation+key before reading the current cart, so a replay still returns the original result after the purchased selections have been cleared. The idempotency fingerprint covers the client's submission instructions (review fingerprint and address), not mutable current cart state. A key is retained with the order submission; no unapproved time-based key purge is introduced.
6. **Serialize confirmation and expiry.** Lock the order row and perform only `PENDING_PAYMENT → CONFIRMED` when `now < expires_at`, or `PENDING_PAYMENT → EXPIRED` when `now >= expires_at`. Write the matching history row and, on expiry, release grouped stock, restore the recorded points, and remove only the coupon redemption linked to that order in the same transaction. The state transition is the exactly-once guard; if any restoration fails, the transaction rolls back for retry. A scheduler adapter calls a separate transactional expiry service (not a self-invoked transactional method); it selects due rows in bounded batches with row locking/`SKIP LOCKED`, so all app instances may run it safely. Request-time processing before a new placement prevents an overdue reservation from blocking stock needed after the cutoff. The order-facing payment confirmation API accepts only trusted internal calls; F-006 owns gateway validation and external financial reconciliation.
7. **Make Buy Again an atomic Cart operation.** Order verifies the caller owns the source order and that it is confirmed, then passes its immutable format/quantity snapshot to a Cart named API. Cart validates every format and aggregate same-book stock against the existing basket before writing any line. A member-scoped idempotency marker prevents a retry from adding the quantities twice. A failed line leaves the complete basket unchanged and reports all affected formats.
8. **Keep history private and bounded.** `GET /orders` is newest-first with the existing catalogue convention of a maximum page size of 100; detail and Buy Again use owner-scoped lookups that return the shared not-found response for absent or inaccessible orders.
9. **Return actionable, safe errors.** Reuse shared Problem Details. Add stable error codes for changed idempotency instructions and Buy Again unavailability; include the affected format UUIDs in safe `Problem.errors[].field` paths, never in rejected-value or stack-trace fields.

#### Public API design

- `GET /api/v1/checkout/quote?addressId=...`: authenticated read; no stock, benefit, cart, or order mutation. Address is optional only for digital-only carts.
- `POST /api/v1/orders`: authenticated, CSRF-protected; requires `Idempotency-Key`; creates pending-payment order and returns `201` plus `Location`.
- `GET /api/v1/orders`: authenticated, owner-only, paginated history.
- `GET /api/v1/orders/{orderId}`: authenticated, owner-only immutable details.
- `POST /api/v1/orders/{orderId}/buy-again`: authenticated, CSRF-protected, idempotent request; performs one all-or-nothing basket merge, not a purchase.
- There is no public confirmation, payment, charge, refund, cancellation, or shipping endpoint in F-005. Payment success is accepted only through the Order module's internal named API.
- `OrderController` implements the generated checkout and orders API interfaces for quote, placement, list/detail, and Buy Again; all routes use the canonical generated contract.

See the design excerpt at [contracts/orders.yaml](#interfaces). It has been reconciled into the single runtime contract at `api/openapi.yaml`; it is not a second runtime source of truth.
