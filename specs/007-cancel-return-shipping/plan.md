# Implementation Plan: Cancel, Return & Shipping (F-007)

**Branch**: `007-cancel-return-shipping` (not created) | **Date**: 2026-12-06 | **Spec**: [spec.md](./spec.md)

**Input**: Approved feature specification `specs/007-cancel-return-shipping/spec.md`.

**Status**: Implementation authorized; implementation in progress on 2026-12-06; implementation requires separate approval.

## Summary

Implement cancellation, partial returns, a destination-specific approximate delivery estimate, and trusted manual shipment progress in the existing Spring Boot modular monolith. Order owns order lifecycle, cancellation/return decisions, idempotency, and durable refund work. Order calls a narrow Shipping named interface for estimates and shipment records. Payment continues to depend on Order and polls Order's refund-work interface; Order never calls Payment. Cancellation reuses Catalog stock release and adds a points-only Cart reversal so the consumed coupon remains consumed. The existing F-004 delivery tariff and F-003 catalogue estimate remain unchanged.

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

## Design Decisions

1. **Order is the lifecycle owner.** Add cancellation and return use cases in Order. Order serializes transitions, restores Catalog/Cart effects, and exposes a narrow `order::refund-work` interface for Payment.
2. **Shipping is a one-way dependency of Order.** Shipping owns deterministic estimate calculation and outbound/return shipment records behind `shipping::fulfillment`. It does not import Order types or call Order. Order supplies immutable DTOs and owns the HTTP/authorization orchestration.
3. **Payment drains durable refund work.** Order persists an eligible cancellation/accepted-return refund work item in the same transaction as the decision. A bounded Payment job reads it through `order::refund-work`, calls a Payment-owned refund operation by order ID and stable action ID, then records the outcome through that same Order interface. For returns, persist both cash-refund amount and points-to-re-credit only after trusted receipt acceptance. Payment's existing refund ledger, amount ceiling, and reconciliation remain authoritative.
4. **Cancellation/return benefit restoration differs from expiry.** Keep `restoreExpiredOrder` unchanged for expiry. Add Cart operations with stable adjustment identities that restore cancellation points without deleting coupon redemption and re-credit proportional points after return acceptance. Persist unique Cart adjustment IDs to make retries safe. Reuse existing Catalog stock release for cancellation.
5. **Use the existing checkout quote.** Extend `/api/v1/checkout/quote` with an optional estimate, calculated from the verified saved address and current server-derived cart. Include the estimate in the review fingerprint and immutable Order snapshot so placement rejects changed terms. Do not add a competing quote route or change the F-004 fee formula.
6. **Keep the operational surface separate.** Shopper endpoints expose order/cancellation/return state. Trusted shipment and return-receipt updates use operations-only endpoints protected by `shipping:manage`, assigned only to the existing `ADMIN` role; no staff UI, carrier integration, or staff-account provisioning is added.
7. **Use local, explicit delivery rules.** A checked-in/configured coarse Indian PIN-prefix-to-estimate-day mapping produces a deterministic, explicitly approximate date. Unsupported or malformed destinations produce no estimate and a safe validation/availability result; never silently invent a default destination.

## Architecture and Project Structure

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

## Transaction and State Design

- Lock the Order row first for cancellation, return acceptance, and operational lifecycle updates; then lock/update its Shipping record. All paths use this order to avoid lock inversion.
- Cancellation acceptance requires owner match, `CONFIRMED`, not shipped, and `now < confirmedAt + 48 hours`. The order state/history, cancellation of any READY shipment, stock release, points-only restore, and cancellation record commit atomically. Create refund work only for a positive payable amount; zero-payable confirmed orders report `NOT_REQUIRED`. Coupon redemption is untouched.
- The cancellation idempotency key is scoped to member + order + operation; because cancellation is bodyless, fingerprint the canonical route/operation input and return the original result on matching replay. Keep the generic fingerprint-mismatch guard defensive; do not invent client instructions. A second key cannot cause a second transition or benefit reversal.
- Returns require owner match, delivered physical lines, an allowed reason, a request date within seven UTC calendar days after recorded delivery, and remaining quantities. Persist accepted line quantities and the return request atomically. Return shipment instructions/progress are associated with that request. A canonical request fingerprint prevents the same return payload from being accepted twice even with different idempotency keys. Refund work is created only after trusted operations accepts the returned goods. Allocate order-level discount, tax, and redeemed points using the ratio of returned original merchandise subtotal to original order subtotal. Cash refund is returned merchandise subtotal minus allocated discount plus allocated tax minus allocated points value; re-credit the allocated points and exclude delivery charges. Deterministic cumulative cent/whole-point rounding must prevent over-allocation.
- Create a dormant shipment intent with the immutable order estimate during placement; transition it to READY on payment confirmation and cancel it on expiry or accepted cancellation. This avoids starting fulfillment for unpaid orders while preserving the reviewed estimate.
- Order status history records confirmation, shipment, delivery, and cancellation transitions; return/refund progress remains in separate records and does not rewrite original purchase/payment snapshots.
- Payment refund work uses a stable action UUID and amount derived from the captured order balance for cancellation, or from accepted return-line allocations for returns. Payment reserves successful, processing, and unknown amounts against the existing captured-funds ceiling, and reconciliation retries the same refund identity. Returned points are re-credited once when operations accepts the returned goods; delivery charges are excluded from return refunds.
- Shipment estimate dates are computed using injected `Clock`, the platform's explicit UTC date basis, and the local PIN-prefix mapping. Store the accepted date with the order; digital-only orders have no delivery estimate or shipment.

## API Contract Plan

See [contracts/openapi-delta.yaml](./contracts/openapi-delta.yaml). The delta adds:
- an optional `deliveryEstimate` to `CheckoutQuote` and the accepted estimate to `Order`;
- owner-scoped cancellation creation/read and return creation/listing operations;
- operations-only manual shipment/return progress commands using `shipping:manage`.

Every write declares session security, CSRF expectation, idempotency where required, bounded request schemas, and Problem Details responses. Unknown/cross-owner resources must not disclose private order/address data. `Idempotency-Key` follows the repository's quoted UUID Structured Fields convention. The fragment is a design artifact; the canonical OpenAPI file is not changed during planning.

## Verification Plan

- Domain/unit: cancellation strictly before and at the 48-hour boundary; return window boundary; invalid transitions; supported/unsupported PIN prefixes; estimate repeatability with a fixed `Clock`.
- Web/security: unauthenticated 401; cross-owner reads/writes reveal no private data; ordinary member cannot use operations commands; `shipping:manage` can record valid manual progress only.
- PostgreSQL Testcontainers: additive migration from empty and current schema; migration constraints/indexes; `shipping:manage` belongs only to ADMIN; atomic cancellation effects; one return per matching payload/idempotency identity; partial return quantity and value accounting, including zero-cash returns.
- Concurrency: cancellation versus shipment update; concurrent cancellation/return requests; multiple refund work items against one captured payment; assert stock/points are restored once and successful + unresolved refunds never exceed capture.
- Payment reconciliation: PROCESSING/UNKNOWN refund reuses its action identity and never creates a second provider refund.
- Contract: regenerate OpenAPI interfaces and run repository contract validity/conformance checks; verify digital-only quote omits physical delivery estimate and physical quote preserves F-004 amount.
- Workflow regression: existing order placement, 15-minute expiry, payment confirmation, expiry coupon/points restoration, and F-003 catalogue delivery estimate remain unchanged.

## Risks and Follow-up

| Risk | Handling / gate |
|---|---|
| The current app has an `ADMIN` role but no staff-account provisioning flow. | Add `shipping:manage` only to `ADMIN` using a migration; never grant it to `CUSTOMER` or via registration. Account provisioning remains out of scope and requires existing trusted setup. |
| No approved postal-zone dataset or fulfillment-origin assumptions exist. | Use a small explicit local mapping and return unavailable for unsupported prefixes. Confirm the initial supported-prefix set, origin assumptions, and estimate-day bands during task review; no live carrier or geocoding dependency. |
| No approved return-intake address/instruction text exists. | Keep instructions configuration-driven and do not invent a real address; confirm the local intake destination before enabling return requests outside tests. |
| The spec defines calendar days but not a timezone. | The approved design uses UTC to match `Clock.systemUTC()`; encode and test the seven-calendar-day boundary in UTC. |
| Payment has no current order-to-attempt lookup in its refund API. | Add an order-scoped internal refund operation in Payment; Payment resolves the captured attempt internally and keeps its amount ceiling and reconciliation policy. |
| F-007 has no shopper UI by design. | Validate API journeys; F-009 owns shopper screens. |

## Complexity Tracking

No constitution deviation or additional module is proposed. The refund-work named interface and bounded Payment poller are required to preserve the existing Payment → Order dependency and durable retry behavior; a direct Order → Payment call is rejected because it would create a module cycle.
