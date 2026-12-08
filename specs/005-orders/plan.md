# Implementation Plan: Orders (F-005)

**Branch**: `005-orders` (label resolved by Spec Kit; no Git branch created) | **Date**: 2026-12-05 | **Spec**: [spec.md](./spec.md)

**Input**: Approved feature specification for ORD-01–03 and CAT-10.

## Summary

Implement member checkout review, idempotent order placement, private order history, a trusted payment-confirmation seam, unpaid-order expiry, and all-or-nothing Buy Again in the existing Spring modular monolith. The Order use case owns one PostgreSQL transaction spanning Order, Catalog stock, Cart benefits/cart selections, and Member address APIs. All prices and eligibility are recalculated server-side; order and address details are immutable snapshots. A scheduled expiry worker is backed by the same conditional state transition used by confirmation and request-time expiry handling.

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

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This design introduces no constitution exception. The mandatory AI-codegen checklist in [engineering-standards.md §10](../../docs/engineering-standards.md#10-ai-codegen-checklist) is addressed below. US1–US3 focused selectors, fresh/V5 migration checks, contract/module checks, the 26-test F-004 regression selector, and full `clean verify` have passed.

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

## Architecture and Design Decisions

1. **Keep the modular monolith and transaction boundary.** `OrderApplicationService` owns each mutating use case's `@Transactional` boundary. Module APIs participate in the same PostgreSQL transaction; they do not call remote services. Order calls `cart::order-checkout`, `catalog::order-stock`, and `member::order-address` named interfaces. The Order package exposes a narrow `order::payment-confirmation` interface for F-006. The `Order` module does not depend on Payment.
2. **Use a non-consuming review fingerprint.** `GET /api/v1/checkout/quote` returns a canonical, server-calculated quote and a deterministic SHA-256 review fingerprint over the member, basket selections, relevant current prices/benefits, and selected address. `POST /api/v1/orders` sends that fingerprint and address selection. Order recalculates and compares the quote inside its placement transaction. This is a stale-review guard only, not an authorization token or price source; never accept client totals or trust the fingerprint instead of recomputing. No persistent quote table or extra quote expiry policy is needed.
3. **Snapshot agreed terms.** Persist order lines, price breakdown, delivery class, selected address details, and status history so later catalogue/address edits cannot rewrite the receipt. Keep address data private behind owner checks.
4. **Make placement and benefits atomic.** Insert a member-scoped `OrderSubmission` key/fingerprint and the order, reserve aggregated shared `BookStock` quantities, capture the coupon/points through Cart's public API, write immutable lines/history, and clear only the cart state represented by the submitted review, all in one transaction. Any validation, stock, benefit, or persistence failure rolls back every write. Use a row-level conditional decrement (`available_quantity >= requested`) and verify one affected row per book, with book UUIDs processed in stable order. A conflict on the same submission key waits on the unique key; after the first transaction commits it returns the original order, and after rollback it can proceed. A different fingerprint for that key returns 422.
5. **Keep retry behavior tied to the original result.** Check a prior member+operation+key before reading the current cart, so a replay still returns the original result after the purchased selections have been cleared. The idempotency fingerprint covers the client's submission instructions (review fingerprint and address), not mutable current cart state. A key is retained with the order submission; no unapproved time-based key purge is introduced.
6. **Serialize confirmation and expiry.** Lock the order row and perform only `PENDING_PAYMENT → CONFIRMED` when `now < expires_at`, or `PENDING_PAYMENT → EXPIRED` when `now >= expires_at`. Write the matching history row and, on expiry, release grouped stock, restore the recorded points, and remove only the coupon redemption linked to that order in the same transaction. The state transition is the exactly-once guard; if any restoration fails, the transaction rolls back for retry. A scheduler adapter calls a separate transactional expiry service (not a self-invoked transactional method); it selects due rows in bounded batches with row locking/`SKIP LOCKED`, so all app instances may run it safely. Request-time processing before a new placement prevents an overdue reservation from blocking stock needed after the cutoff. The order-facing payment confirmation API accepts only trusted internal calls; F-006 owns gateway validation and external financial reconciliation.
7. **Make Buy Again an atomic Cart operation.** Order verifies the caller owns the source order and that it is confirmed, then passes its immutable format/quantity snapshot to a Cart named API. Cart validates every format and aggregate same-book stock against the existing basket before writing any line. A member-scoped idempotency marker prevents a retry from adding the quantities twice. A failed line leaves the complete basket unchanged and reports all affected formats.
8. **Keep history private and bounded.** `GET /orders` is newest-first with the existing catalogue convention of a maximum page size of 100; detail and Buy Again use owner-scoped lookups that return the shared not-found response for absent or inaccessible orders.
9. **Return actionable, safe errors.** Reuse shared Problem Details. Add stable error codes for changed idempotency instructions and Buy Again unavailability; include the affected format UUIDs in safe `Problem.errors[].field` paths, never in rejected-value or stack-trace fields.

### Public API design

- `GET /api/v1/checkout/quote?addressId=...`: authenticated read; no stock, benefit, cart, or order mutation. Address is optional only for digital-only carts.
- `POST /api/v1/orders`: authenticated, CSRF-protected; requires `Idempotency-Key`; creates pending-payment order and returns `201` plus `Location`.
- `GET /api/v1/orders`: authenticated, owner-only, paginated history.
- `GET /api/v1/orders/{orderId}`: authenticated, owner-only immutable details.
- `POST /api/v1/orders/{orderId}/buy-again`: authenticated, CSRF-protected, idempotent request; performs one all-or-nothing basket merge, not a purchase.
- There is no public confirmation, payment, charge, refund, cancellation, or shipping endpoint in F-005. Payment success is accepted only through the Order module's internal named API.
- `OrderController` implements the generated checkout and orders API interfaces for quote, placement, list/detail, and Buy Again; all routes use the canonical generated contract.

See the design excerpt at [contracts/orders.yaml](./contracts/orders.yaml). It has been reconciled into the single runtime contract at `api/openapi.yaml`; it is not a second runtime source of truth.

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

## Verification Plan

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
| Regression | The 26-test F-004/member baseline and full Maven `clean verify` both passed after implementation; see [tasks.md](./tasks.md) and [research.md](./research.md) for exact evidence. |

**Validation performed**: source, contract, architecture, approved specification, constitution, and engineering standards were reviewed before implementation; official technical sources are recorded in [research.md](./research.md). F-005 focused acceptance, migration, contract, architecture, baseline regression, and full backend verification all passed. Manual UI journeys were not run; this feature is backend-only and its criteria are covered by integration/contract tests.

## Complexity Tracking

No constitution violations or unjustified architectural layers are introduced. A single Order use-case transaction across module APIs is required by FR-003's all-or-nothing invariant and is supported by the existing single-deployable/single-database architecture. It does not introduce distributed transactions or a new dependency.
