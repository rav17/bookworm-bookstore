# F-006 Payments: brownfield research

**Date**: 2026-12-05
**Purpose**: Record existing behavior, constraints, and the baseline relevant to the Payments specification.

## Existing behavior and integration boundaries

- The roadmap assigns PAY-01 through PAY-04 to F-006 and calls for a payment gateway boundary, a mock adapter, payment methods, a confirmation payload, and refunds. Approved D-7 requires a mock-first flow that accepts a token and never PAN/CVV.
- F-005 exposes the order-side confirmation capability as `OrderPaymentConfirmationService.confirm(UUID orderId)`. It returns `CONFIRMED`, `ALREADY_CONFIRMED`, `INVALID_TRANSITION`, or `EXPIRED`; the transactional implementation locks the order and uses the injected clock. A late success expires the order rather than reopening it.
- The order payment window is 15 minutes. F-005 retains expired orders and restores reserved inventory and benefits once. Payment must call the trusted order confirmation boundary; it must not write order status directly.
- The canonical OpenAPI contract currently has order placement, history, detail, and Buy Again operations, but no payment operation. The roadmap proposes an order-scoped payments route; the feature's contract excerpt now defines its planned shape for later merge into the canonical contract.
- Repository search found no `PaymentGateway` implementation, payment operation, or refund implementation. F-006 should add only the bounded payment behavior described by PAY-01..04.
- F-005 assigns charging and actual external financial outcomes to F-006. The roadmap assigns cancellation and returns to F-007, while PAY-04 makes refund capability a dependency for those workflows. This spec therefore includes an internal refund capability, not a shopper-facing refund or cancellation flow.

## Security and engineering constraints

- `.specify/memory/constitution.md` Principle VI forbids storing or logging card PAN/CVV, requires server-side authorization and pricing, and forbids committing secrets.
- `docs/engineering-standards.md` §2 requires module communication through service interfaces/events and an external-boundary payment port with a mock adapter first. §4 requires contract-first API work. §§5.4-5.5 require token-only handling, no sensitive payment data in logs/storage/errors, idempotent payment POSTs, safe gateway response handling, and durable resolution of unknown outcomes. §7 calls for PostgreSQL integration, BOLA, concurrency, and log-sentinel tests.
- No live provider has been selected. External provider documentation is not applicable to this mock-only specification; review current official provider documentation when a provider is separately approved.

## Baseline verification

From `backend\`, ran:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test
```

**Passed**: 9 tests, 0 failures, 0 errors, 0 skipped; Maven reported `BUILD SUCCESS`. The lifecycle tests cover confirmation/expiry behavior, including the late-success path; the history tests cover owner-scoped order access. This establishes the existing F-005 boundary baseline, not F-006 payment implementation.

The command and outcome also appear in [the F-005 validation quickstart](../005-orders/quickstart.md).

## Clarification and technology research

### Zero-payable order handling

- **Decision**: The user selected automatic confirmation through the trusted order-confirmation boundary when the owner enters the payment flow for an order whose recorded payable is zero. No payment attempt or gateway call is created.
- **Rationale**: F-004 permits points to offset the entire remaining payable, and F-005's order schema permits a nonnegative payable while creating orders as pending payment. Leaving a zero-balance order pending or requiring a positive balance would contradict those existing behaviors or require a change to earlier feature scope.
- **Alternatives considered**: Leave the order pending until its normal expiry; reject zero-payable orders by changing checkout/order rules. Neither was selected.
- **Approval status**: The user approved the amended specification before planning continued.

### Payment technology and security findings

- **Idempotency**: The [IETF Idempotency-Key draft](https://www.ietf.org/archive/id/draft-ietf-httpapi-idempotency-key-header-09.html) describes replaying the original result for the same key and payload, rejecting changed-payload reuse, and distinguishing requests that remain in progress. This aligns with the repository's existing scoped keys and 400/409/422 error conventions.
- **Transaction boundaries**: Spring's [programmatic transaction guidance](https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html) recommends `TransactionTemplate` for imperative programmatic transactions; its [declarative transaction documentation](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) explains method transaction boundaries. Design recommendation: persist an attempt before adapter work, make the adapter call without holding a database transaction, and finalize its outcome in a short transaction. This preserves a durable retry point if the adapter result is uncertain.
- **Post-commit work**: Spring's [`@TransactionalEventListener` documentation](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html) establishes `AFTER_COMMIT` behavior. A listener alone is not durable across a process crash; for any required external compensation, persist a pending operation and provide retry/reconciliation rather than relying solely on an in-memory event.
- **Database uniqueness**: PostgreSQL 18 documents [`INSERT ... ON CONFLICT`](https://www.postgresql.org/docs/18/sql-insert.html). Use database uniqueness as the race-safe idempotency guard; verify the exact conflict and transaction behavior with PostgreSQL integration tests before implementation.
- **Sensitive authentication data**: PCI SSC [FAQ 1533](https://www.pcisecuritystandards.org/faqs/1533) says card verification codes and PIN data must not be stored after authorization, even if encrypted. The source review did not establish tokenization's PCI scope effects or a specific merchant SAQ; the plan makes no such compliance claim.
- **Boundaries**: The approved D-7 and engineering standards define a provider-neutral gateway port with a mock adapter first. No real provider is selected, so provider-specific manuals are not applicable. Do not introduce a payment SDK or new dependency for this mock-only milestone.
- **Unknown-outcome handling**: Explicit pending/unknown states, adapter-level idempotency, and reconciliation are design recommendations for this feature, not claims mandated by the cited standards. A retry of an unresolved attempt must use the same reference and must not begin a second capture.

## Plan decisions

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
