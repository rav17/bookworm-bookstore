# Implementation Plan: Payments (F-006)

**Branch**: `006-payments` (Spec Kit label; no Git branch created; work remains on `main`) | **Date**: 2026-12-05 | **Spec**: [spec.md](./spec.md)

**Input**: Approved F-006 Payments specification, PAY-01 through PAY-04, and the zero-payable clarification.

## Summary

Add a Payment business module to the existing modular monolith. It exposes one authenticated, owner-scoped order-payment operation, uses a provider-neutral `PaymentGateway` port with a deterministic mock adapter, and persists idempotency and financial outcomes without storing payment tokens or card data. Positive-payable attempts run outside long-held database transactions, then finalize through the existing Order payment-confirmation seam; zero-payable orders are confirmed through that trusted seam without a gateway call or payment attempt. Unknown charge/refund outcomes and late-success compensation are persisted and retried. Refunds are available only to trusted internal workflows for F-007.

## Technical Context

**Language/Version**: Java 25
**Primary Dependencies**: Existing Spring Boot 4.1.3, Spring MVC, Spring Security 7, Spring Data JPA, Spring Modulith 2.1.3, and OpenAPI Generator 7.28.0; no new dependency
**Storage**: PostgreSQL 18; additive Flyway V7 migration; Hibernate `ddl-auto=validate`, `open-in-view=false`
**Testing**: Maven Wrapper, JUnit, Spring test slices, PostgreSQL 18 Testcontainers via the repository's Podman-compatible setup, OpenAPI request/response validation, and Modulith boundary tests
**Target Platform**: Existing Spring Boot backend; no deployment change
**Project Type**: Contract-first modular-monolith web API
**Performance Goals**: No feature-specific latency, throughput, or scheduler-lag target is approved
**Constraints**: Mock adapter only; token-only input; never store or log PAN/CVV, tokens, or secrets; server-authoritative INR order amount; authenticated owner and CSRF; idempotent payment/refund requests; exact F-005 cutoff; no direct Order repository/entity access from Payment; no public refund or order-status override
**Scale/Scope**: One backend deployment and PostgreSQL database; four mock payment methods (card required, UPI/external wallet secondary); one order payment operation and one internal refund capability; no UI or live provider

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This plan implements the approved mock-only scope and introduces no constitution exception. The relevant brownfield baseline, existing Order seam, official-source findings, and design decisions are recorded in [research.md](./research.md). The mandatory [AI-codegen checklist in engineering-standards.md §10](../../docs/engineering-standards.md#10-ai-codegen-checklist) is addressed below.

| Checklist obligation | F-006 plan |
|---|---|
| Trace to spec requirements and acceptance criteria | Routes, records, state transitions, and tests map to FR-001–012 and SC-001–006 in the specification and verification table below. |
| OpenAPI first; generated interfaces | Add the reviewed payment operation/schema to the contract excerpt first, merge it into the single runtime `api/openapi.yaml`, then implement the generated `PaymentsApi` interface. |
| Package-by-feature; no cross-module internals; constructor injection | Add the top-level `payment` module. It calls Order only through `order::payment-confirmation`; no Order repository/entity access or module cycle. Use constructor injection. |
| DTOs at HTTP boundary | Use generated request/response DTOs and immutable payment-context records; no JPA entities cross module or HTTP boundaries. |
| Flyway-only additive schema; validate; no open-in-view | Add V7 only; leave V1–V6 unchanged and preserve current Hibernate settings. |
| Money, lazy associations, indexed FKs, database invariants | Use `BigDecimal`, PostgreSQL `NUMERIC` plus INR currency, lazy associations, indexed FKs, named checks/uniques, and a partial unique constraint for one active/captured attempt per order. |
| Deny-by-default and ownership | Reuse the authenticated member principal, session-cookie security, CSRF, and Order's owner-checked payment-context API. Missing/inaccessible orders return the same not-found result. |
| No client-controlled prices, totals, status, or owner | Request accepts only method and transient opaque token. Amount/currency, member, order status, and item snapshot come from server-side Order data. |
| Explicit state machine and idempotency | Persist member/operation-scoped payment submissions and per-refund keys; use database uniqueness, request fingerprints, stable adapter references, and explicit unknown/compensation states. |
| Atomic stock and locked balances | Payment never writes stock, points, or coupon data. Existing Order confirmation/expiry APIs retain ownership of those effects. Lock payment rows while reserving partial refunds. |
| No PAN/CVV/secrets; safe errors | Reject raw card fields, never persist/log tokens, and log only safe IDs/statuses. Reuse shared Problem Details; add `PAYMENT_IN_PROGRESS` to the canonical error-code contract and `ProblemFactory` 409 mapping; do not expose SQL, stack traces, or rejected sensitive values. |
| Focused PostgreSQL, security, and concurrency tests | Add payment, refund, late-success, zero-payable, migration, contract, and module-boundary cases against PostgreSQL Testcontainers; include 401/CSRF/BOLA, double-submit, and concurrent partial-refund tests. No H2. |
| Injected clock; no floating-point money | Use injected `Clock` for the F-005 cutoff and deterministic reconciliation tests; use `BigDecimal` only. |
| Dependency hygiene and actual results | No dependency is proposed. Baseline `.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test` passed 9 tests, 0 failures/errors/skips. F-006 tests and full verification have not been run because implementation is not authorized at this gate. |

No unresolved clarification remains. The mock adapter does not validate live provider behavior or establish PCI scope/SAQ eligibility. No provider has been selected.

## Architecture and Design Decisions

1. **Keep the modular monolith.** Add `com.bookworm.payment` as a closed business module. Its allowed dependencies are `order::payment-confirmation`, `contract`, and `platform`. Add a narrow Order-side `OrderPaymentContextService` in the existing `payment-confirmation` named interface. It returns an owner-checked immutable projection containing status, amount, currency, cutoff, and item snapshots; if the cutoff has passed, it applies the existing expiry effects and reports `EXPIRED`. It never exposes an Order entity or repository. Keep `OrderPaymentConfirmationService.confirm(UUID)` as the trusted state transition. Payment must not depend on Order internals, and Order must not depend on Payment.
2. **Use one payment submission record and a separate attempt.** After validating the authenticated owner and retrieving the Order context, persist a member/operation-scoped submission key and fingerprint for each authorized payment operation. Missing/inaccessible orders and malformed or unauthorized requests fail before persistence and never reach the gateway. A zero-payable submission records `NOT_REQUIRED` and invokes trusted confirmation but creates no `PaymentAttempt`. A positive-payable submission creates one attempt. Replays return the stored result before checking the now-terminal order. No key-expiry cleanup is introduced; records follow the associated payment/order retention until a separately approved retention policy exists.
3. **Keep credentials transient.** The API accepts a method and opaque token, never card fields or an amount. For positive payments, fingerprint the member, order, and method; exclude the token so no raw or derived token is persisted. A replay with the same key returns/reconciles the existing operation and never forwards a replacement token. A new key is required after a definitive decline. The mock adapter recognizes only synthetic test-token values and returns deterministic outcomes; it rejects raw card-number/security-code input.
4. **Do not hold a database transaction across gateway work.** A non-transactional orchestration service calls short transactional services to validate/record the submission, finalize an adapter result, and persist refund work. The adapter call occurs between transactions with the stable persisted attempt ID as its idempotency reference. `PROCESSING`, `UNKNOWN`, `DECLINED`, and `CAPTURED` are explicit gateway-attempt states. A simultaneous same-key request returns the stable `PAYMENT_IN_PROGRESS` conflict; a later retry returns or reconciles the persisted state. Unknown outcomes are never mapped to decline.
5. **Finalize successful payments through Order.** Under a short finalization transaction, record the gateway result and call the named Order confirmation API. If it confirms, return the updated immutable order snapshot. If it expires or has an invalid transition, keep the order terminal and persist a compensation refund request in the same database transaction. A repeated outcome for the same attempt is deduplicated; a distinct captured outcome that cannot confirm is compensated once.
6. **Reconcile durable unknown work.** A bounded `PaymentReconciliationJob` queries the mock adapter by stable attempt/refund ID for `UNKNOWN` payments and pending/unknown refunds, then finalizes them idempotently. The job uses the existing scheduling conventions and bounded batches; no hard real-time lag is promised. Do not rely only on an in-memory post-commit event for required compensation.
7. **Make refunds independent and bounded.** `PaymentRefundService` is a narrow named interface for trusted future F-007 callers; no shopper refund endpoint is added. Each refund has its own idempotency key/state. Lock the captured-payment row while reserving a refund amount and include both successful and unresolved refunds in the remaining-amount calculation. A definitive failure releases the reservation; unknown outcomes remain reserved until reconciled.
8. **Use contract-first API design.** Add `POST /api/v1/orders/{orderId}/payments` to the canonical contract during implementation. It requires the authenticated session, CSRF pair, and `Idempotency-Key`. The body may be omitted for a zero-payable completion; for a positive amount, method and token are required by the service. A zero-payable request rejects any supplied payment credentials. No amount, PAN, CVV, expiry, owner, or status fields are accepted. Return the existing order snapshot and a payment outcome. No separate polling route is added; after the first request returns, retrying the same key returns/reconciles the persisted outcome.
9. **Reuse shared errors and make in-flight state actionable.** Reuse shared Problem Details for 400/401/404/409/422/500/503 and add the stable `PAYMENT_IN_PROGRESS` code to the canonical `ErrorCode` schema and generated model, with a matching `ProblemFactory` 409 mapping. A declined gateway outcome is a payment result, not a server error. Error bodies and logs never contain the token or adapter payload.
10. **Share idempotency-key normalization without crossing business-module boundaries.** Extract the existing quoted-UUID normalization into a small `platform` utility and have Order placement, Buy Again, and Payment use it. Preserve the current wire format and rejection behavior; Payment must not call Order's package-private service helper.

### Public and internal interfaces

- **Public**: One order-scoped payment POST. A completed result is `200`; processing or compensation pending is `202`; invalid request, unauthenticated, inaccessible order, in-flight conflict, and idempotency mismatch use Problem Details. The result identifies the server-recorded amount/currency, payment method when one was used, outcome, and immutable order snapshot including purchased items. A zero-payable result is `NOT_REQUIRED`, reports the zero amount/currency, and contains no method or payment-attempt ID.
- **Internal Order API**: Owner-checked payment context and the existing trusted confirmation method in `order::payment-confirmation`.
- **Internal Payment API**: `PaymentRefundService` in a `payment::refunds` named interface for later cancellation/return workflows.
- No live gateway, webhook, settlement, public refund, or UI API is part of this milestone.

## Project Structure

### Documentation (this feature)

```text
specs/006-payments/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/
    └── payments.yaml
```

### Source Code

```text
api/openapi.yaml
backend/src/main/java/com/bookworm/
├── order/payment/                 # named context + confirmation API
└── payment/
    ├── adapter/mock/              # deterministic mock gateway
    ├── gateway/                   # PaymentGateway port and provider-neutral values
    ├── model/                     # payment submission, attempt, refund states
    ├── persistence/               # payment and refund repositories
    ├── service/                   # orchestration and short transaction services
    ├── api/                       # named refunds API for F-007
    ├── job/                       # pending payment/refund reconciliation
    └── web/                       # generated-interface implementation
backend/src/main/resources/db/migration/V7__payments.sql
backend/src/test/java/com/bookworm/
├── architecture/                  # payment dependency/boundary assertions
└── payment/                       # unit, security, PostgreSQL, retry, refund tests
```

**Structure Decision**: Extend the existing backend modular-monolith and root OpenAPI contract. Do not add a UI, deployable, payment SDK, or new build dependency.

## Verification Plan

| Requirement / outcome | Planned verification |
|---|---|
| FR-001–004, FR-012, SC-001, SC-005 | PostgreSQL integration tests for authenticated owner-only payment, anonymous and missing/mismatched-CSRF rejection before gateway invocation, missing/inaccessible/already-confirmed orders, pending/expired/cutoff states, server-derived amount, all supported methods, zero-payable completion with no attempt/gateway call (body absent or empty), raw-card rejection, minimum persisted fields, and absence of PAN/CVV/token sentinels in persisted data/logs/errors. |
| FR-005–006, SC-002 | Contract and PostgreSQL tests for missing key, matching replay with a replacement token ignored, changed order/method reuse (422), same-key in-flight `PAYMENT_IN_PROGRESS` conflict (409), concurrent distinct attempts, one successful capture per order, and retry after definitive decline with a new key. |
| FR-007–009, SC-003 | Fixed-Clock tests for confirmation before cutoff and exactly at cutoff, repeated success notification, late success compensation, and no order reopening or second refund. |
| FR-008–009, SC-006 | Parameterized tests across each supported method and payment result (`SUCCEEDED`, `DECLINED`, `PROCESSING`, `EXPIRED`, `COMPENSATION_PENDING`, and `COMPENSATED`); separately verify unresolved refund status and assert the visible result and order state agree. |
| FR-010, SC-004 | PostgreSQL refund tests for full/partial amount, exceeding remaining capture, concurrent partial requests, same-key replay, definitive failure/new key, unknown result/reconciliation, and exactly-once totals. |
| FR-011 | `ContractValidityTest`, `ContractConformanceTest`, and generated `PaymentsApi` compilation verify the payment request/response, amount/method/outcome fields, security, CSRF, headers, and safe error shapes; assert the shared `PAYMENT_IN_PROGRESS` code maps to 409. |
| Constitution / module boundary | Extend `ModuleBoundaryTest` to assert Payment depends only on named Order confirmation, Contract, and Platform APIs; verify Order does not depend on Payment. |
| Schema and compatibility | `PaymentMigrationTest` covers fresh V1–V7, upgrade from V6, constraints/indexes, and Hibernate validation. Existing V1–V6 migrations remain unchanged. |
| Regression | Rerun the F-005 lifecycle/history selector (9 tests), the F-004 regression selector (26 tests), then full offline Maven `clean verify`. Record actual results in `quickstart.md`; run `graphify update .` after code changes. |

**Baseline evidence**: the focused F-005 lifecycle/history selector passed before planning (9 tests, 0 failures/errors/skips). No F-006 code, API contract, migration, or tests have been authored or run at this planning gate. Manual UI journeys are deferred to F-009.

## Migration, Compatibility, and Rollback

- Add only `V7__payments.sql`; never edit V1–V6. Add UUID-keyed submission, attempt, and refund records with INR `NUMERIC` values, explicit checks, unique idempotency constraints, indexed foreign keys, and an active/successful-attempt uniqueness guard per order.
- Keep the public API additive under `/api/v1`; preserve current Orders response shapes and status transitions. Generated interfaces must compile against the canonical OpenAPI file.
- Roll back the application without dropping V7 payment/refund/idempotency data after writes occur. Schema cleanup or retention/purge policies require a separate approved data-handling decision.

## Complexity Tracking

| Complexity | Why required | Simpler alternative rejected because |
|---|---|---|
| Separate payment submission and payment attempt records | Zero-payable requests need an idempotency result but must not create a payment attempt or call the gateway. | Using a zero-amount gateway attempt contradicts the clarified requirement; omitting the submission record weakens replay semantics. |
| Durable unknown states and bounded reconciliation | Prevents duplicate charges/refunds after timeouts or process interruption and completes late-success compensation. | Holding a DB transaction open across adapter calls or relying on an in-memory event is unsafe for unknown outcomes. |
| Separate refund records | PAY-04 needs multiple bounded partial refunds and independent idempotency/reconciliation. | A single mutable refund flag cannot safely represent partial, repeated, or unresolved refunds. |

These are bounded to the payment/refund domain and use existing Spring, PostgreSQL, scheduling, and Testcontainers dependencies; no general-purpose workflow framework is introduced.
