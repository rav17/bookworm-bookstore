# Design Document

## Overview

Add a Payment business module to the existing modular monolith. It exposes one authenticated, owner-scoped order-payment operation, uses a provider-neutral `PaymentGateway` port with a deterministic mock adapter, and persists idempotency and financial outcomes without storing payment tokens or card data. Positive-payable attempts run outside long-held database transactions, then finalize through the existing Order payment-confirmation seam; zero-payable orders are confirmed through that trusted seam without a gateway call or payment attempt. Unknown charge/refund outcomes and late-success compensation are persisted and retried. Refunds are available only to trusted internal workflows for F-007.

**Branch**: `006-payments` (Spec Kit label; no Git branch created; work remains on `main`) | **Date**: 2026-12-05 | **Spec**: [spec.md](requirements.md)

**Input**: Approved F-006 Payments specification, PAY-01 through PAY-04, and the zero-payable clarification.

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

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This plan implements the approved mock-only scope and introduces no constitution exception. The relevant brownfield baseline, existing Order seam, official-source findings, and design decisions are recorded in [research.md](#research). The mandatory [AI-codegen checklist in engineering-standards.md §10](../../../docs/engineering-standards.md#10-ai-codegen-checklist) is addressed below.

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

## Complexity Tracking

| Complexity | Why required | Simpler alternative rejected because |
|---|---|---|
| Separate payment submission and payment attempt records | Zero-payable requests need an idempotency result but must not create a payment attempt or call the gateway. | Using a zero-amount gateway attempt contradicts the clarified requirement; omitting the submission record weakens replay semantics. |
| Durable unknown states and bounded reconciliation | Prevents duplicate charges/refunds after timeouts or process interruption and completes late-success compensation. | Holding a DB transaction open across adapter calls or relying on an in-memory event is unsafe for unknown outcomes. |
| Separate refund records | PAY-04 needs multiple bounded partial refunds and independent idempotency/reconciliation. | A single mutable refund flag cannot safely represent partial, repeated, or unresolved refunds. |

These are bounded to the payment/refund domain and use existing Spring, PostgreSQL, scheduling, and Testcontainers dependencies; no general-purpose workflow framework is introduced.

## Research

### F-006 Payments: brownfield research

**Date**: 2026-12-05
**Purpose**: Record existing behavior, constraints, and the baseline relevant to the Payments specification.

#### Existing behavior and integration boundaries

- The roadmap assigns PAY-01 through PAY-04 to F-006 and calls for a payment gateway boundary, a mock adapter, payment methods, a confirmation payload, and refunds. Approved D-7 requires a mock-first flow that accepts a token and never PAN/CVV.
- F-005 exposes the order-side confirmation capability as `OrderPaymentConfirmationService.confirm(UUID orderId)`. It returns `CONFIRMED`, `ALREADY_CONFIRMED`, `INVALID_TRANSITION`, or `EXPIRED`; the transactional implementation locks the order and uses the injected clock. A late success expires the order rather than reopening it.
- The order payment window is 15 minutes. F-005 retains expired orders and restores reserved inventory and benefits once. Payment must call the trusted order confirmation boundary; it must not write order status directly.
- The canonical OpenAPI contract currently has order placement, history, detail, and Buy Again operations, but no payment operation. The roadmap proposes an order-scoped payments route; the feature's contract excerpt now defines its planned shape for later merge into the canonical contract.
- Repository search found no `PaymentGateway` implementation, payment operation, or refund implementation. F-006 should add only the bounded payment behavior described by PAY-01..04.
- F-005 assigns charging and actual external financial outcomes to F-006. The roadmap assigns cancellation and returns to F-007, while PAY-04 makes refund capability a dependency for those workflows. This spec therefore includes an internal refund capability, not a shopper-facing refund or cancellation flow.

#### Security and engineering constraints

- `.specify/memory/constitution.md` Principle VI forbids storing or logging card PAN/CVV, requires server-side authorization and pricing, and forbids committing secrets.
- `docs/engineering-standards.md` §2 requires module communication through service interfaces/events and an external-boundary payment port with a mock adapter first. §4 requires contract-first API work. §§5.4-5.5 require token-only handling, no sensitive payment data in logs/storage/errors, idempotent payment POSTs, safe gateway response handling, and durable resolution of unknown outcomes. §7 calls for PostgreSQL integration, BOLA, concurrency, and log-sentinel tests.
- No live provider has been selected. External provider documentation is not applicable to this mock-only specification; review current official provider documentation when a provider is separately approved.

#### Baseline verification

From `backend\`, ran:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test
```

**Passed**: 9 tests, 0 failures, 0 errors, 0 skipped; Maven reported `BUILD SUCCESS`. The lifecycle tests cover confirmation/expiry behavior, including the late-success path; the history tests cover owner-scoped order access. This establishes the existing F-005 boundary baseline, not F-006 payment implementation.

The command and outcome also appear in [the F-005 validation quickstart](../../../specs/005-orders/quickstart.md).

#### Clarification and technology research

##### Zero-payable order handling

- **Decision**: The user selected automatic confirmation through the trusted order-confirmation boundary when the owner enters the payment flow for an order whose recorded payable is zero. No payment attempt or gateway call is created.
- **Rationale**: F-004 permits points to offset the entire remaining payable, and F-005's order schema permits a nonnegative payable while creating orders as pending payment. Leaving a zero-balance order pending or requiring a positive balance would contradict those existing behaviors or require a change to earlier feature scope.
- **Alternatives considered**: Leave the order pending until its normal expiry; reject zero-payable orders by changing checkout/order rules. Neither was selected.
- **Approval status**: The user approved the amended specification before planning continued.

##### Payment technology and security findings

- **Idempotency**: The [IETF Idempotency-Key draft](https://www.ietf.org/archive/id/draft-ietf-httpapi-idempotency-key-header-09.html) describes replaying the original result for the same key and payload, rejecting changed-payload reuse, and distinguishing requests that remain in progress. This aligns with the repository's existing scoped keys and 400/409/422 error conventions.
- **Transaction boundaries**: Spring's [programmatic transaction guidance](https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html) recommends `TransactionTemplate` for imperative programmatic transactions; its [declarative transaction documentation](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) explains method transaction boundaries. Design recommendation: persist an attempt before adapter work, make the adapter call without holding a database transaction, and finalize its outcome in a short transaction. This preserves a durable retry point if the adapter result is uncertain.
- **Post-commit work**: Spring's [`@TransactionalEventListener` documentation](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html) establishes `AFTER_COMMIT` behavior. A listener alone is not durable across a process crash; for any required external compensation, persist a pending operation and provide retry/reconciliation rather than relying solely on an in-memory event.
- **Database uniqueness**: PostgreSQL 18 documents [`INSERT ... ON CONFLICT`](https://www.postgresql.org/docs/18/sql-insert.html). Use database uniqueness as the race-safe idempotency guard; verify the exact conflict and transaction behavior with PostgreSQL integration tests before implementation.
- **Sensitive authentication data**: PCI SSC [FAQ 1533](https://www.pcisecuritystandards.org/faqs/1533) says card verification codes and PIN data must not be stored after authorization, even if encrypted. The source review did not establish tokenization's PCI scope effects or a specific merchant SAQ; the plan makes no such compliance claim.
- **Boundaries**: The approved D-7 and engineering standards define a provider-neutral gateway port with a mock adapter first. No real provider is selected, so provider-specific manuals are not applicable. Do not introduce a payment SDK or new dependency for this mock-only milestone.
- **Unknown-outcome handling**: Explicit pending/unknown states, adapter-level idempotency, and reconciliation are design recommendations for this feature, not claims mandated by the cited standards. A retry of an unresolved attempt must use the same reference and must not begin a second capture.

#### Plan decisions

| Decision | Rationale | Alternatives considered |
|---|---|---|
| Add a top-level Payment module; call Orders only through a narrow named interface for owner-checked payment context and confirmation. Expose a narrow named refund interface for the later F-007 workflow. | The repository already treats `payment` as a business module and enforces Modulith boundaries. The existing `OrderPaymentConfirmationService` is the only order-side payment seam; it cannot yet supply owner, amount, expiry, or item snapshots needed by payment. | Direct Order repository/entity access was rejected because it crosses a module boundary. Making Order depend on Payment was rejected because it creates a cycle and violates F-005's payment-seam direction. |
| Use the approved provider-neutral `PaymentGateway` port with a deterministic mock adapter only. Pass the server-authoritative amount and a transient opaque token; do not persist or log the token. | Approved D-7 and Principle VI require mock-first, token-only handling. No provider is selected, and PCI scope reduction is not claimed. | A real provider SDK or card-field collection was rejected as outside approved scope and unnecessary for this mock milestone. |
| Persist one payment submission/idempotency record for each authorized payment operation after owner-checked Order context, and create a payment attempt only for a positive amount. Missing/inaccessible or malformed/unauthorized requests fail before persistence; a zero-payable submission is recorded as `NOT_REQUIRED`, then confirmed through the trusted Order API without a gateway call. | This preserves idempotent operation semantics without creating durable payment records for unauthorized or inaccessible requests, while honoring the user's zero-payable clarification. | Recording unauthorized requests, a zero-amount gateway attempt, or leaving a zero-payable order pending were rejected. |
| Scope payment idempotency by member and operation; fingerprint the order and method but exclude the transient token. Pass the stable persisted attempt ID to the adapter as its idempotency reference. | Token storage, including derived fingerprints, is unnecessary. A replay with a matching key returns or reconciles the original attempt and never forwards a new token; a new attempt after a definitive decline uses a new key. | Persisting a token or token-derived digest was rejected. Generating a new adapter reference on retry was rejected because it could duplicate a capture. |
| Commit a pending attempt before calling the adapter; invoke the adapter without an open database transaction; finalize in a short transaction. Persist unknown outcomes and reconcile them from a bounded job. | The durable attempt plus stable adapter reference supports retries after process interruption. The job also covers an unknown response that receives no client retry. | Holding a database transaction across gateway work was rejected. An in-memory post-commit event alone was rejected because a process crash can lose it. |
| Store refunds separately from payment attempts, each with its own key and state. Lock the payment while reserving/refunding amounts so completed plus unresolved refund amounts cannot exceed captured funds. | PAY-04 must support later full/partial return flows and late-success compensation without duplicate refunds. | An unbounded refund total or a single mutable refund status was rejected because it cannot safely represent multiple partial refunds or retries. |
| Add payment and refund data with an additive V7 migration; keep API design contract-first and merge the feature excerpt into the single canonical OpenAPI file during implementation. | Existing F-005 uses additive Flyway migrations, generated MVC interfaces, and one runtime OpenAPI source. | Editing V1–V6 or keeping a second runtime contract was rejected. |

These are design decisions for the F-006 plan, not implementation evidence. The relevant official sources and limits are listed above; no new dependencies or provider-specific assumptions are proposed.

## Data Models

### F-006 Payments: data model

This design derives from the approved [specification](requirements.md) and the existing F-005 order schema. It is not an applied migration or implementation. Payment owns payment/refund records; Order remains authoritative for order state and immutable item/amount snapshots.

#### Entities and ownership

| Entity | Owner / storage | Fields and invariants |
|---|---|---|
| Payment submission | Payment module, PostgreSQL `payment_submission` | UUID; member and order FKs; fixed operation `PAY_ORDER`; client idempotency key; fingerprint of member/order/method (never the token); result state (`NOT_REQUIRED`, `PROCESSING`, `UNKNOWN`, `DECLINED`, `SUCCEEDED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`); created/updated times. Create only after authenticated owner-checked Order context; missing/inaccessible orders and malformed or unauthorized requests create no row. Unique `(member_id, operation, idempotency_key)`. A zero-payable request records `NOT_REQUIRED` with no attempt; an attempt, when present, references its submission. No raw or derived token value is stored. |
| Payment attempt | Payment module, PostgreSQL `payment_attempt` | UUID; unique submission FK; order/member FKs; method (`CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`); positive INR `NUMERIC` amount copied from the server-owned order; gateway outcome (`PROCESSING`, `UNKNOWN`, `DECLINED`, `CAPTURED`); safe gateway reference; created/updated/completed times. No token, PAN, CVV, expiry, or client-supplied amount. |
| Refund request | Payment module, PostgreSQL `payment_refund` | UUID; captured-payment FK; idempotency key and fingerprint; positive INR amount; state (`PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`); safe refund reference; timestamps. Unique per payment/operation/key. Total `SUCCEEDED` plus unresolved refund amounts cannot exceed captured funds. |
| Order payment context | Order module, immutable in-process DTO | Owner-checked projection containing order ID/member ID, status, payable/currency, placed/expiry times, and the original item lines needed by the payment response. Never a JPA entity; no address or unrelated member data. |
| Gateway request/result | Payment module, transient values | Payment method, opaque token, server-calculated money, stable attempt/refund ID, and provider-neutral result. Request token and full adapter payload are never persisted or logged. |

#### Relationships

```text
MemberAccount 1 ── * PaymentSubmission * ── 1 CustomerOrder
PaymentSubmission 1 ── 0..1 PaymentAttempt
CustomerOrder 1 ── * PaymentAttempt
PaymentAttempt 1 ── * PaymentRefund
```

Runtime calls cross only the named `order::payment-confirmation` interface. Payment does not access Order repositories/entities or Cart/Catalog/Member data. The Payment module exposes a narrow `payment::refunds` named interface for F-007.

#### Validation and state rules

1. Member identity comes from the authenticated principal. The Order context API verifies ownership and returns the same absence result for missing and inaccessible orders.
2. The amount/currency come only from the order snapshot. Positive amounts are INR and use `BigDecimal`/PostgreSQL `NUMERIC`; zero payable creates no attempt and makes no gateway call.
3. Idempotency scope is member + operation + key. The fingerprint covers order ID and method and excludes the transient token. A matching replay returns or reconciles the original operation without forwarding a replacement token; changed order/method is rejected. A definitive decline can be retried only with a new key.
4. Payment attempt transitions are `PROCESSING → CAPTURED | DECLINED | UNKNOWN` and `UNKNOWN → CAPTURED | DECLINED | UNKNOWN`. A captured attempt remains captured even if later compensated; the linked refund record expresses the compensation.
5. Enforce at most one processing, unknown, or captured payment attempt per order with a partial unique index. A decline frees the order for a later attempt while the order remains pending and unexpired. A confirmed or expired order cannot start a new attempt.
6. The Payment submission, attempt, and initial amount snapshot are persisted before the adapter call. No database transaction spans gateway work. Finalization calls Order confirmation through the named interface in a short transaction.
7. If a distinct captured attempt cannot confirm because the order is expired or has transitioned, persist a refund request atomically with the outcome. Repeated notifications for the same attempt are deduplicated.
8. Refund reservation locks the payment attempt, includes successful and unresolved refund amounts, and rejects any request beyond the remaining captured amount. A definitive failure releases its reservation; an unknown outcome remains reserved until resolved.
9. Payment and refund references are stable for adapter retries. `UNKNOWN` outcomes are reconciled by a bounded job and never treated as declines. Terminal outcomes cannot be overwritten by late or duplicate results.
10. Store only non-sensitive references, method, amount/currency, state, and timestamps. Do not store/log PAN, CVV, tokens, passwords, secrets, or full gateway request/response payloads. Safe logs use operation/order/payment IDs and outcome codes only.

#### Migration and compatibility

- Add `V7__payments.sql`; do not edit prior migrations.
- Use named foreign keys/checks/unique constraints and indexes on every FK. Use a partial unique index to guard one active/captured attempt per order.
- Keep payment idempotency records with associated payment/order records; no automatic key purge is introduced without an approved retention policy.
- Verify fresh V1–V7 migration, V6 upgrade, failed-migration rollback/retry, and Hibernate schema validation against PostgreSQL 18.
- Application rollback leaves additive V7 payment data in place. Do not drop payment/refund records after financial state has been written.

## Interfaces

### specs/006-payments/contracts/payments.yaml

```
openapi: 3.1.0
info:
  title: Book Worm Payments API (feature contract excerpt)
  version: 0.1.0
  description: |
    F-006 design excerpt only. Merge this operation and its schemas into the
    single implementation contract at ../../../api/openapi.yaml before code
    generation; this file is not a second runtime source of truth.
servers:
  - url: http://localhost:8080
tags:
  - name: Payments
paths:
  /api/v1/orders/{orderId}/payments:
    parameters:
      - name: orderId
        in: path
        required: true
        schema:
          type: string
          format: uuid
    post:
      tags: [Payments]
      operationId: payForOrder
      summary: Pay for or complete the authenticated member's pending order
      description: |
        Requires the authenticated order owner, the CSRF cookie/header pair,
        and a member-scoped Idempotency-Key. The server uses the recorded
        order amount and currency. For a positive amount, the request body
        must include a supported method and an opaque token. For a zero
        payable order, the body may be omitted and the order is confirmed
        without a gateway call or payment attempt; if a body is supplied, it
        must be empty. Never send PAN, CVV,
        expiry, amount, owner, or status fields. A same-key replay returns or
        reconciles the original operation; any replacement token is ignored.
      security:
        - sessionCookie: []
      parameters:
        - name: Idempotency-Key
          in: header
          required: true
          description: Random UUID identifying this member's intended payment operation; quoted UUID on the wire.
          schema:
            type: string
            pattern: '^"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"$'
          example: '"018f0000-0000-7000-8000-000000000003"'
      requestBody:
        required: false
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/PaymentRequest'
      responses:
        '200':
          description: Payment succeeded, was declined, was not required, or the order was already expired.
          headers:
            X-Correlation-Id:
              $ref: '../../../api/openapi.yaml#/components/headers/CorrelationId'
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/PaymentResult'
        '202':
          description: Payment or late-success compensation is still processing.
          headers:
            X-Correlation-Id:
              $ref: '../../../api/openapi.yaml#/components/headers/CorrelationId'
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/PaymentResult'
        '400':
          $ref: '../../../api/openapi.yaml#/components/responses/BadRequest'
        '401':
          $ref: '../../../api/openapi.yaml#/components/responses/Unauthorized'
        '404':
          $ref: '../../../api/openapi.yaml#/components/responses/NotFound'
        '409':
          description: The original request is still in progress or the order cannot accept payment. An in-flight request uses Problem.code PAYMENT_IN_PROGRESS.
          headers:
            X-Correlation-Id:
              $ref: '../../../api/openapi.yaml#/components/headers/CorrelationId'
          content:
            application/problem+json:
              schema:
                $ref: '../../../api/openapi.yaml#/components/schemas/Problem'
        '422':
          description: The key was already used with different order or method instructions.
          headers:
            X-Correlation-Id:
              $ref: '../../../api/openapi.yaml#/components/headers/CorrelationId'
          content:
            application/problem+json:
              schema:
                $ref: '../../../api/openapi.yaml#/components/schemas/Problem'
        '500':
          $ref: '../../../api/openapi.yaml#/components/responses/InternalError'
        '503':
          $ref: '../../../api/openapi.yaml#/components/responses/ServiceUnavailable'
components:
  schemas:
    PaymentRequest:
      type: object
      additionalProperties: false
      properties:
        method:
          type: string
          enum: [CREDIT_CARD, DEBIT_CARD, UPI, EXTERNAL_WALLET]
        token:
          type: string
          minLength: 1
          maxLength: 256
          writeOnly: true
          description: Transient opaque mock/provider token; never persist or log.
    PaymentResult:
      type: object
      additionalProperties: false
      required: [status, submissionId, amount, currency, order]
      properties:
        status:
          type: string
          enum: [SUCCEEDED, DECLINED, PROCESSING, NOT_REQUIRED, EXPIRED, COMPENSATION_PENDING, COMPENSATED]
        submissionId:
          type: string
          format: uuid
        amount:
          type: number
          minimum: 0
          multipleOf: 0.01
          description: Server-recorded payable amount for this order payment operation.
        currency:
          type: string
          enum: [INR]
        method:
          type: string
          enum: [CREDIT_CARD, DEBIT_CARD, UPI, EXTERNAL_WALLET]
          description: Absent when payment is not required.
        paymentAttemptId:
          type: string
          format: uuid
          description: Absent when payment is not required.
        order:
          $ref: '../../../api/openapi.yaml#/components/schemas/Order'
```

## Testing Strategy

### Verification Plan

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

### F-006 Payments: validation quickstart

This guide records verification for the backend-only F-006 slice. All user stories, focused regressions, and full backend verification passed; the manual UI journey is out of scope.

#### Prerequisites

- JDK 25 and the repository Maven Wrapper.
- The PostgreSQL 18 Testcontainers/Podman setup documented in [docs/runbook.md](../../../docs/runbook.md).
- A disposable test database only; do not point tests at a personal or shared database.
- The payment operation merged into [api/openapi.yaml](../../../api/openapi.yaml), generated interfaces compiled, and additive V7 migration present.

#### Completed validation to date

Run from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentReconciliationServiceTest,PaymentRefundTransactionServiceTest,PaymentTransactionServiceTest,PaymentServiceTest,ModuleBoundaryTest,ContractValidityTest" test
```

**Passed**: 26 tests, 0 failures/errors/skips. Covers bounded payment/refund reconciliation behavior, refund transaction outcomes, existing payment units, module boundaries, and OpenAPI validation.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentIntegrationTest" test
```

**Passed**: 7 PostgreSQL-backed tests, 0 failures/errors/skips. Includes decline replay/new-key retry, in-flight replay as HTTP 409, and late-capture compensation from `COMPENSATION_PENDING` to `COMPENSATED`, with duplicate outcome delivery and terminal order/inventory assertions.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest" test
```

**Passed**: 47 tests, 0 failures/errors/skips. Covers the payment-method/result/order-state matrix, concurrent same-key and distinct-key in-flight submissions, uniqueness-conflict recovery, and payment HTTP flows.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentReconciliationIntegrationTest,MockPaymentGatewayTest,PaymentReconciliationServiceTest,PaymentRefundTransactionServiceTest" test
```

**Passed**: 13 tests, 0 failures/errors/skips. Covers unknown-before-processing status progression, stable attempt references, exact-cutoff late-capture compensation, refund reconciliation primitives, and terminal order/inventory state.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentRefundIntegrationTest,PaymentRefundTransactionServiceTest,PaymentReconciliationIntegrationTest,PaymentReconciliationServiceTest,PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest,MockPaymentGatewayTest,ModuleBoundaryTest,ContractValidityTest" test
```

**Passed**: 79 tests, 0 failures/errors/skips. Covers all focused F-006 payment, reconciliation, refund, contract, and module-boundary selectors, including full/partial and concurrent refund reservations.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentRefundIntegrationTest,PaymentRefundTransactionServiceTest,PaymentReconciliationIntegrationTest,PaymentReconciliationServiceTest,PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest,MockPaymentGatewayTest,PaymentMigrationTest,OrderPaymentContextIntegrationTest,OrderLifecycleIntegrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest,UnexpectedErrorLoggingTest,IdempotencyKeyNormalizerTest" test
```

**Passed**: 101 tests, 0 failures/errors/skips. Includes payment migration, contract conformance, and preserved Order lifecycle coverage.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderPaymentContextIntegrationTest,OrderLifecycleIntegrationTest" test
```

**Passed**: 8 PostgreSQL-backed tests, 0 failures/errors/skips. Confirms exact-cutoff expiry, one-time inventory/benefit restoration, and existing order lifecycle behavior.

From the repository root:

```powershell
graphify update .
```

**Passed**: refreshed the local AST graph after payment reconciliation and compensation changes.

```powershell
git diff --check
```

**Passed**: no whitespace errors.

#### Cross-feature regression verification

The F-004 cart/pricing selector passed from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

**Passed**: 107 tests, 0 failures/errors/skips. Includes cart/pricing, coupon, points, migration, API-conformance, and module-boundary coverage. `CartMigrationTest` verifies the additive V7 payment migration along with its existing cart schema checks.

The F-005 Orders regression selector passed:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest,OrderLifecycleIntegrationTest,OrderHistorySecurityTest,OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,OrdersMigrationTest,ModuleBoundaryTest,ProblemFactoryTest,ProblemFormatTest,UnexpectedErrorLoggingTest" test
```

**Passed**: 101 tests, 0 failures/errors/skips. Includes Buy Again, checkout/placement, order lifecycle/history, migration, contract, module-boundary, and error mapping coverage.

#### Full verification

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Passed**: 547 tests, 0 failures/errors/skips; `BUILD SUCCESS`. This clean run includes all F-006 payment/refund/reconciliation scenarios and the F-004/F-005 regression suites.

From the repository root, `graphify update .` passed and rebuilt the local graph with 4,247 nodes, 12,911 edges, and 255 communities. `graphify path 'PaymentFinalizationService' 'OrderPaymentConfirmationService'` confirmed the extracted one-hop `references` edge. Eight SQL files were skipped because `tree_sitter_sql` is unavailable; AST extraction completed for all 39 code files.

No manual UI journey is part of F-006; customer-facing payment screens are deferred to F-009.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Payments (F-006)

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-05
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
- [x] Success criteria are technology-agnostic (no implementation details)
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

- Scope reconciles PAY-04 with F-005: F-006 provides the trusted refund capability; F-007 owns customer-facing cancellation and return flows.
- A zero-payable order is confirmed through the trusted order flow without a gateway attempt, as clarified by the user.
- D-7 keeps the implementation mock-only. No external gateway documentation is required until a real provider is selected.
- This checklist confirms requirements quality; the specification and zero-payable behavior were approved before planning proceeded.
- Items marked incomplete require spec updates before `/speckit-clarify` or `/speckit-plan`.

## Unmapped Content

### Architecture and Design Decisions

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

#### Public and internal interfaces

- **Public**: One order-scoped payment POST. A completed result is `200`; processing or compensation pending is `202`; invalid request, unauthenticated, inaccessible order, in-flight conflict, and idempotency mismatch use Problem Details. The result identifies the server-recorded amount/currency, payment method when one was used, outcome, and immutable order snapshot including purchased items. A zero-payable result is `NOT_REQUIRED`, reports the zero amount/currency, and contains no method or payment-attempt ID.
- **Internal Order API**: Owner-checked payment context and the existing trusted confirmation method in `order::payment-confirmation`.
- **Internal Payment API**: `PaymentRefundService` in a `payment::refunds` named interface for later cancellation/return workflows.
- No live gateway, webhook, settlement, public refund, or UI API is part of this milestone.

### Migration, Compatibility, and Rollback

- Add only `V7__payments.sql`; never edit V1–V6. Add UUID-keyed submission, attempt, and refund records with INR `NUMERIC` values, explicit checks, unique idempotency constraints, indexed foreign keys, and an active/successful-attempt uniqueness guard per order.
- Keep the public API additive under `/api/v1`; preserve current Orders response shapes and status transitions. Generated interfaces must compile against the canonical OpenAPI file.
- Roll back the application without dropping V7 payment/refund/idempotency data after writes occur. Schema cleanup or retention/purge policies require a separate approved data-handling decision.
