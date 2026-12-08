# Tasks: Payments (F-006)

**Input**: Approved feature design in `specs/006-payments/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/payments.yaml`, and `quickstart.md`

**Tests**: Tests are included because the approved specification defines independent tests and acceptance scenarios, and the plan requires PostgreSQL, security, concurrency, contract, and migration verification. Write focused tests first and confirm they fail before implementation.

**Organization**: Tasks are grouped by the three user stories in `spec.md`. The existing `com.bookworm.payment` module package and the Java/Spring, Flyway, OpenAPI Generator, and PostgreSQL Testcontainers toolchain already exist; no new dependency or project bootstrap task is needed.

## Format

- Every task uses `- [ ] T### [P?] [US#?] Description with exact file path`.
- `[P]` marks work that can proceed in parallel without editing the same file or depending on incomplete work.
- User-story tasks use `[US1]`, `[US2]`, or `[US3]`; setup and foundational tasks do not.

## Phase 1: Setup

**Purpose**: Confirmed by the approved plan. The repository already has the required runtime, contract generation, migration, test database, and empty Payment module scaffolding. No setup work is required.

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish durable payment/refund storage, persistence mappings, and module-boundary guards before implementing any user story.

- [X] T001 [P] Add `PaymentMigrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentMigrationTest.java` for fresh V1-V7 migration, V6 upgrade, Hibernate validation, named checks/uniques, indexed foreign keys, and the one-active-or-captured-attempt-per-order constraint.
- [X] T002 [P] Extend `ModuleBoundaryTest` in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert that Payment may depend only on `order::payment-confirmation`, `contract`, and `platform`, that Order does not depend on Payment, and that no module cycle is introduced.
- [X] T003 Add `V7__payments.sql` in `backend/src/main/resources/db/migration/V7__payments.sql` to create `payment_submission`, `payment_attempt`, and `payment_refund` with UUID primary keys, indexed foreign keys, INR `NUMERIC` amounts, named checks/uniques, `UNIQUE (member_id, operation, idempotency_key)`, unique attempt-to-submission linkage, `UNIQUE (payment_id, operation, idempotency_key)` for refunds, and a partial unique index for `PROCESSING`, `UNKNOWN`, or `CAPTURED` attempts per order; do not alter V1-V6.
- [X] T004 Create `PaymentSubmission.java`, `PaymentAttempt.java`, and `PaymentRefund.java` under `backend/src/main/java/com/bookworm/payment/model/`; preserve the data-model constraints: submission states `NOT_REQUIRED`, `PROCESSING`, `UNKNOWN`, `DECLINED`, `SUCCEEDED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`; attempt methods `CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`; attempt states `PROCESSING`, `UNKNOWN`, `DECLINED`, `CAPTURED`; refund states `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; payment and refund amounts are positive INR `NUMERIC` values; zero-payable submissions have no attempt; never map or persist a payment token.
- [X] T005 Create `PaymentSubmissionRepository.java`, `PaymentAttemptRepository.java`, and `PaymentRefundRepository.java` under `backend/src/main/java/com/bookworm/payment/persistence/` with the row-locking queries needed to reserve an order attempt and a captured-payment refund amount; keep persistence access inside the Payment module.

**Checkpoint**: V7 schema, persistence mappings, and architectural boundaries are ready; no HTTP or gateway behavior is implemented yet.

## Phase 3: User Story 1 - Pay for my pending order (Priority: P1, MVP)

**Goal**: Pay the server-recorded positive payable or complete a zero-payable order through the trusted Order boundary, returning the order snapshot and clear payment result.

**Independent Test**: With PostgreSQL Testcontainers, place an unexpired pending order and verify one mock payment for the exact order amount confirms it once and returns the original items; also verify zero-payable confirmation creates no attempt and makes no gateway call.

### Tests for User Story 1

- [X] T006 [P] [US1] Extend `ContractConformanceTest` in `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` to assert the payment operation, required `Idempotency-Key`, request/response fields, session security, and documented 200/202/4xx response shapes.
- [X] T007 [P] [US1] Add `OrderPaymentContextIntegrationTest` in `backend/src/test/java/com/bookworm/order/OrderPaymentContextIntegrationTest.java` for owner-only context, indistinguishable missing/inaccessible orders, immutable item/amount snapshots, pending state, and exact-cutoff expiry effects.
- [X] T008 [P] [US1] Add `IdempotencyKeyNormalizerTest.java` in `backend/src/test/java/com/bookworm/platform/idempotency/` plus `PaymentServiceTest.java`, `MockPaymentGatewayTest.java`, and `PaymentIntegrationTest.java` under `backend/src/test/java/com/bookworm/payment/`; verify canonical UUID normalization and invalid-key rejection, success for card/debit/UPI/external-wallet, positive payments reject missing method/token, anonymous requests return 401, missing/mismatched-CSRF requests return 403, another member's order returns the indistinguishable 404, and all rejected requests make no gateway call or submission; already-confirmed orders create no attempt or gateway call; verify exact server amount, returned items, rejection of client-supplied amount/currency/owner/status, zero amount with absent/empty body and no attempt/gateway call, supplied zero-payment credentials/raw PAN/CVV rejected, same-key replay ignores replacement token, changed order/method reuse rejected, and no sensitive sentinel in storage/logs/errors.

### Implementation for User Story 1

- [X] T009 [US1] Merge the operation and schemas from `specs/006-payments/contracts/payments.yaml` into `api/openapi.yaml`, including `PaymentRequest` method enum `CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`, token `minLength: 1` and `maxLength: 256`, and `PaymentResult` status values `SUCCEEDED`, `DECLINED`, `PROCESSING`, `NOT_REQUIRED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED` plus server-recorded amount/currency/method fields; regenerate the interface under `backend/target/generated-sources/openapi/src/main/java/com/bookworm/contract/api/PaymentsApi.java`.
- [X] T010 [US1] Add `OrderPaymentContext.java` and owner-checked `OrderPaymentContextService.java` under `backend/src/main/java/com/bookworm/order/payment/`, plus `OrderPaymentContextTransactionService.java` in `backend/src/main/java/com/bookworm/order/service/`; return only order status, server amount/currency, cutoff, and item snapshot, and apply existing expiry effects when the cutoff has passed.
- [X] T011 [US1] Add `PaymentGateway.java` and transient request/result values under `backend/src/main/java/com/bookworm/payment/gateway/`, plus deterministic `MockPaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/adapter/mock/`; support the four specified mock methods, reject raw card/security-code input, and never persist or log the token or full adapter payload.
- [X] T012 [US1] Extract quoted-UUID normalization to `backend/src/main/java/com/bookworm/platform/idempotency/IdempotencyKeyNormalizer.java`, update `OrderPlacementService.java` and `OrderBuyAgainService.java` under `backend/src/main/java/com/bookworm/order/service/` to preserve their current behavior, and implement `PaymentApplicationService.java`, `PaymentTransactionService.java`, and `PaymentFinalizationService.java` under `backend/src/main/java/com/bookworm/payment/service/`; validate owner-checked Order context before persisting a submission, fingerprint only member/order/method, persist positive attempts before gateway work, ignore replacement tokens on replay, confirm zero-payable orders without an attempt, and finalize positive payment only through `order::payment-confirmation`.
- [X] T013 [US1] Implement `PaymentController.java` in `backend/src/main/java/com/bookworm/payment/web/` against generated `PaymentsApi` at `backend/target/generated-sources/openapi/src/main/java/com/bookworm/contract/api/PaymentsApi.java`, mapping authenticated member identity and generated DTOs to the application service; return the payment result plus immutable order snapshot, require no client-supplied amount/owner/status, and rely on the existing authenticated-session, CSRF, and shared Problem Details infrastructure.

**Checkpoint**: User Story 1 is independently testable for positive and zero-payable orders; no real provider or public order-status override exists.

## Phase 4: User Story 2 - Recover safely from an unsuccessful payment (Priority: P1)

**Goal**: Distinguish declines, processing, unknown outcomes, expiry, and success while ensuring retries, races, duplicate outcomes, and late success cannot create duplicate charges or reopen orders.

**Independent Test**: Run PostgreSQL concurrency and reconciliation scenarios: same-key in-flight conflict, concurrent distinct attempts, decline/new-key retry, unknown outcome recovery, exact-cutoff/late success compensation, and duplicate success delivery.

### Tests for User Story 2

- [X] T014 [P] [US2] Extend `PaymentServiceTest.java` under `backend/src/test/java/com/bookworm/payment/` with parameterized assertions for each method (`CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`) and payment result (`SUCCEEDED`, `DECLINED`, `PROCESSING`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`), checking the visible result and matching order state; add `PaymentConcurrencyIntegrationTest.java` in the same directory for same-key races, `PAYMENT_IN_PROGRESS` 409, changed-instruction 422, concurrent distinct attempts, at most one capture per order, and a definitive decline followed by a new key.
- [X] T015 [P] [US2] Add `PaymentReconciliationIntegrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentReconciliationIntegrationTest.java` for unknown-before-processing, timeout-after-capture, stable-reference retry, exact 15-minute cutoff, late-success compensation once, visible `COMPENSATION_PENDING` then `COMPENSATED` result, duplicate outcome delivery, and order/inventory state remaining terminal.

### Implementation for User Story 2

- [X] T016 [US2] Add `PAYMENT_IN_PROGRESS` to the canonical `ErrorCode` enum in `api/openapi.yaml`, map it to 409 in `backend/src/main/java/com/bookworm/platform/error/ProblemFactory.java`, add `PaymentInProgressException.java` under `backend/src/main/java/com/bookworm/platform/error/`, and handle it in `backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java`; ensure regenerated `ErrorCode` compiles and the code is stable in Problem Details.
- [X] T017 [US2] Extend `PaymentApplicationService.java`, `PaymentTransactionService.java`, and `PaymentFinalizationService.java` under `backend/src/main/java/com/bookworm/payment/service/` to make same-key in-flight requests return `PAYMENT_IN_PROGRESS`, reject changed order/method fingerprints, serialize competing attempts with database constraints/locks, preserve the original outcome on replay, and never map `UNKNOWN` to `DECLINED`.
- [X] T018 [US2] Extend `PaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/gateway/` and `MockPaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/adapter/mock/` with stable-reference payment/refund status lookup and deterministic unknown/timeout/refund outcomes; make retries query or reuse the original payment/refund reference rather than starting a second capture/refund.
- [X] T019 [US2] Add `PaymentReconciliationService.java` under `backend/src/main/java/com/bookworm/payment/service/` and `PaymentReconciliationJob.java` under `backend/src/main/java/com/bookworm/payment/job/`, following `OrderExpiryJob` scheduling conventions and resolving persisted unknown payment/refund operations in bounded batches without holding database transactions across adapter calls.
- [X] T020 [US2] Implement late-success compensation in `PaymentFinalizationService.java` and `PaymentReconciliationService.java` under `backend/src/main/java/com/bookworm/payment/service/` so a captured outcome that cannot confirm an expired/transitioned order creates one durable refund request in the same finalization transaction, deduplicates repeated outcomes by attempt ID, and never reopens the order or reclaims released inventory/benefits.

**Checkpoint**: User Stories 1 and 2 are independently verified; every uncertain charge is represented durably and cannot be retried as a second capture.

## Phase 5: User Story 3 - Reverse a captured payment when authorized (Priority: P2)

**Goal**: Let trusted internal cancellation/return workflows request bounded full or partial refunds with independent idempotency and reliable unresolved-state handling; expose no shopper refund endpoint.

**Independent Test**: Against PostgreSQL, request full and partial refunds, exceed the remaining captured amount, race partial requests, replay the same key, and reconcile unknown/failing results; confirm successful plus unresolved refund reservations never exceed the capture.

### Tests for User Story 3

- [X] T021 [P] [US3] Add `PaymentRefundIntegrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentRefundIntegrationTest.java` for captured-payment eligibility, full/partial refunds, over-refund rejection, concurrent reservations, same-key replay, definitive-failure/new-key retry, unknown reconciliation, total limits, and absence of a public refund route.

### Implementation for User Story 3

- [X] T022 [US3] Add the `payment::refunds` named interface in `backend/src/main/java/com/bookworm/payment/api/package-info.java` and expose a narrow `PaymentRefundService.java` in `backend/src/main/java/com/bookworm/payment/api/`; update `ModuleBoundaryTest.java` in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert the interface and no Order-to-Payment dependency.
- [X] T023 [US3] Implement trusted refund orchestration in `backend/src/main/java/com/bookworm/payment/service/PaymentRefundApplicationService.java` using a payment/operation-scoped refund key and fingerprint, permitting only captured funds and returning the persisted refund state without adding an HTTP refund endpoint.
- [X] T024 [US3] Implement `PaymentRefundTransactionService.java` in `backend/src/main/java/com/bookworm/payment/service/` to lock the captured payment while reserving amounts, include `SUCCEEDED` plus unresolved refunds in remaining-funds calculations, reject amounts above the remainder, and release a reservation only after definitive failure.
- [X] T025 [US3] Extend the existing bounded reconciliation flow in `backend/src/main/java/com/bookworm/payment/service/PaymentReconciliationService.java` to resolve trusted full/partial refund outcomes idempotently by stable refund reference and keep unknown amounts reserved until resolution.

**Checkpoint**: All three stories are testable; refunds remain internal, bounded by captured funds, and replay-safe.

## Phase 6: Polish and Cross-Cutting Verification

**Purpose**: Run the planned verification, record actual evidence, and refresh the local graph after implementation.

- [X] T026 Run the focused F-006, F-004, and F-005 selectors and `.\mvnw.cmd -B -ntp -o clean verify` from `backend\`; record each exact command and actual result in `specs/006-payments/quickstart.md`, and fix only failures in the approved F-006 scope.
- [X] T027 Run `graphify update .` from the repository root after code changes and verify the local graph under `graphify-out/` reflects the Payment module and its Order named-interface dependency.

## Dependencies and Execution Order

### Phase dependencies

- **Phase 1 Setup**: No tasks; existing Java/Spring, OpenAPI generation, Flyway, and PostgreSQL Testcontainers infrastructure is reused.
- **Phase 2 Foundational**: T001-T005; blocks all user stories. T001 and T002 can run in parallel; T003 follows T001; T004 follows T003; T005 follows T004.
- **Phase 3 US1**: Depends on Phase 2. Contract/context/gateway tests T006-T008 can be authored in parallel. Implement T009-T011 after their matching tests; T012 depends on T004-T005 and T010-T011; T013 depends on T009 and T012.
- **Phase 4 US2**: Depends on US1. T014 and T015 can be authored in parallel. T016 follows T014; T017 follows T016 and T012; T018 follows T011; T019 follows T018; T020 follows T017-T019.
- **Phase 5 US3**: Depends on US1 captures and US2's durable refund/reconciliation primitives. T021 can be authored before implementation; T022-T025 follow T020, with T023 depending on T022 and T024-T025 depending on the shared transaction/reconciliation services.
- **Phase 6 Polish**: T026 depends on all desired stories; T027 follows all code changes.

### User-story dependency graph

```text
Phase 2 Foundation
       |
       v
US1 Pay / zero-payable completion
       |
       v
US2 Safe retries / reconciliation / late compensation
       |
       v
US3 Trusted refunds
       |
       v
Polish and full verification
```

US2 depends on US1's payment attempt and idempotency model. US3 depends on captured-payment and durable-refund primitives established by US1/US2; this sequencing avoids duplicating adapter and reconciliation logic.

### Parallel execution examples

- **Foundation**: T001 migration tests and T002 architecture-boundary tests touch different files and can be authored in parallel.
- **US1**: T006 contract tests, T007 Order-context tests, and T008 payment integration tests can be authored in parallel. Afterward, T010 (Order context) and T011 (gateway adapter) can be implemented in parallel.
- **US2**: T014 concurrency tests and T015 reconciliation tests can be authored in parallel. T018 gateway status support can proceed separately from T016 error-code mapping after US1 is complete.
- **US3**: T021 refund integration tests can be authored before T022-T025; do not implement a public refund route.

## Implementation Strategy

1. Complete foundational schema, persistence, and module-boundary work.
2. Deliver US1 as the mock-only MVP: authenticated positive payment, zero-payable confirmation, result/order snapshot, and safe idempotency.
3. Complete US2 before treating payment as operationally reliable: concurrency guards, durable unknown-state reconciliation, and late-success compensation.
4. Complete US3 for trusted F-007 workflows using the shared refund/reconciliation path.
5. Run the focused and full verification in T026, then refresh Graphify in T027.

The MVP is suitable only for mock demonstrations. No production or real-money gateway is in scope, and later production readiness requires a separately approved provider/security/compliance design.

## Verification Matrix

All rows below record completed implementation and verification evidence. The baseline recorded in `research.md` is existing F-005 evidence, not F-006 verification.

| Requirement / acceptance criterion | Tasks | Test assertion or procedure | Actual result | Evidence |
|---|---|---|---|---|
| US1/AC1, FR-001, FR-002, FR-007, SC-001 | T007-T013 | Capture exactly the server-recorded payable once; reject client-supplied pricing/owner/status; confirm once; response includes order reference and exact purchased items. | PASS — `PaymentIntegrationTest` (5) and `OrderPaymentContextIntegrationTest` (2); 7 tests, 0 failures. | `PaymentIntegrationTest`, `OrderPaymentContextIntegrationTest` |
| US1/AC2, FR-004, FR-012, SC-005 | T008, T011-T013 | No PAN/CVV requested or accepted; scan persistence, logs, and errors for sensitive sentinels. | PASS — PAN/CVV and extra fields rejected; token absent from response/log output and payment schema; included in `PaymentIntegrationTest` (5). | `PaymentIntegrationTest` |
| US1/AC3, FR-003, SC-006 | T008, T011-T013 | UPI and external-wallet mock paths enforce the same owner, amount, idempotency, and token-only rules; no internal wallet balance is debited. | PASS — all four methods map to the mock gateway with the server-recorded amount; `PaymentServiceTest` (5), `MockPaymentGatewayTest` (5). | `PaymentServiceTest`, `MockPaymentGatewayTest` |
| US1/AC4, FR-004, SC-005 | T008, T011 | Raw PAN/CVV supplied as token is rejected and absent from durable data, logs, and error bodies. | PASS — raw PAN/CVV requests rejected before submission; sentinel absent from error body/logs; included in `PaymentIntegrationTest` (5). | `PaymentIntegrationTest`, `MockPaymentGatewayTest` |
| US1/AC5, FR-001, FR-006, SC-001 | T007-T013 | Zero-payable request with no body or an empty body confirms through Order and creates no attempt or gateway call; payment credentials are rejected. | PASS — omitted body confirms the order, rejects credentials, and creates no attempt/gateway call; included in `PaymentIntegrationTest` (5). | `PaymentIntegrationTest` |
| FR-001 authorization and CSRF | T007-T008, T013 | Anonymous returns 401, missing/mismatched CSRF returns 403, another member's order returns indistinguishable 404, and each rejected request makes no gateway call. | PASS — anonymous, missing-CSRF, and foreign-order requests are rejected before submission; included in `PaymentIntegrationTest` (5). | `PaymentIntegrationTest`, `OrderPaymentContextIntegrationTest` |
| US2/AC1, FR-008, SC-003 | T014, T017 | A definitive decline leaves the order pending; a new key may retry only while pending and unexpired. | PASS — decline replay preserves the decline without a second gateway call; a new key succeeds while the order remains pending. Included in `PaymentIntegrationTest` (7). | `PaymentIntegrationTest` |
| US2/AC2, FR-005, SC-002 | T008, T014, T017 | Same key/order/method returns original outcome; replacement token is ignored; changed order/method is rejected with 422. | PASS — same-key replay ignores the replacement token, preserves the original result, and rejects changed order/method; in-flight retry returns HTTP 409. Included in `PaymentIntegrationTest` (7). | `PaymentIntegrationTest` |
| US2/AC3, FR-006, SC-002 | T014, T017 | Concurrent distinct attempts result in no more than one successful capture/order confirmation. | PASS — concurrent in-flight request with a distinct key returned `PAYMENT_IN_PROGRESS`; one attempt and one capture were persisted in `PaymentConcurrencyIntegrationTest` (2). | `PaymentConcurrencyIntegrationTest` |
| US2/AC4, FR-005, FR-008, SC-002, SC-006 | T014-T019 | Unknown result remains distinct from decline; retries/status lookup reuse the stable attempt reference and cannot start another capture. | PASS — unknown-before-processing remained unresolved at the first lookup and captured on the next lookup by the same attempt ID; timeout-after-capture reconciled using the stable ID. | `PaymentReconciliationIntegrationTest` (2), `MockPaymentGatewayTest` (6), `PaymentReconciliationServiceTest` (3) |
| US2/AC5, FR-007, FR-009, SC-003, SC-006 | T007, T014-T015, T020 | Success at/after the exact cutoff leaves the order expired, reports `COMPENSATION_PENDING` until resolved and `COMPENSATED` afterward, and compensates captured funds exactly once without reclaiming inventory/benefits. | PASS — capture discovered at the exact 15-minute cutoff persisted one compensation, exposed pending then compensated, and left order expired/stock restored. Existing expiry lifecycle checks also passed. | `PaymentReconciliationIntegrationTest` (2), `OrderPaymentContextIntegrationTest` (2), `OrderLifecycleIntegrationTest` (6) |
| US2/AC6, FR-009, SC-003 | T015, T020 | Repeated same-attempt success does not create another charge/refund or change terminal order state. | PASS — duplicate captured outcome retained `COMPENSATION_PENDING`, one refund, expired order, and restored stock in `PaymentReconciliationIntegrationTest` (2). | `PaymentReconciliationIntegrationTest` |
| US3/AC1, FR-010, SC-004 | T021-T024 | Full/partial refund against captured funds is recorded at most once against the original payment. | PASS — one full refund and two bounded partial refunds passed; same-key replay returned one persisted refund ID. | `PaymentRefundIntegrationTest` (7) |
| US3/AC2, FR-010, SC-004 | T021, T024 | Refund above remaining captured amount is rejected without changing successful or reserved totals. | PASS — over-refund and concurrent partial reservation rejected while successful plus unresolved totals remained within the capture; uncaptured payment refunds were rejected. | `PaymentRefundIntegrationTest` (7) |
| US3/AC3, FR-010, SC-004, SC-006 | T021, T023-T025 | Unknown refund replay reconciles the original reference; pending amount remains reserved until resolved; no duplicate refund occurs. | PASS — unknown refund remained reserved through the intermediate lookup, resolved on the same refund ID, and replay returned its persisted success without another refund. Definitive failure released funds and a new key created a distinct retry. | `PaymentRefundIntegrationTest` (7), `PaymentReconciliationIntegrationTest` (2) |
| SC-006, FR-011 | T008, T014-T015, T021 | Each supported payment method returns an unambiguous result across success, decline, processing, expiry, compensation-pending, and compensated cases; unresolved refund state is separately visible to the trusted workflow. | PASS — 28 method/outcome/order-state assertions and refund status transitions passed. | `PaymentFinalizationServiceTest` (28), `PaymentRefundIntegrationTest` (7) |
| FR-011, contract behavior | T006, T009, T013, T016 | Contract validation and generated API compilation verify amount/currency/method/outcome, required key, auth/CSRF conventions, and `PAYMENT_IN_PROGRESS` 409 Problem Details. | PASS — OpenAPI validation, generated API compilation, auth/CSRF checks, and same-key `PAYMENT_IN_PROGRESS` HTTP 409 passed. | `ContractValidityTest` (6), `PaymentIntegrationTest` (7) |
| FR-012, SC-005, data minimization | T001, T003-T005, T008, T021 | Persist only the specified non-sensitive references, method, amount/currency, state, and timestamps; no token/PAN/CVV/secret columns or values. | PASS — payment schema contains no token-named columns; payment integration suites assert transient tokens are not returned/logged; full verification passed. | `PaymentIntegrationTest` (7), `PaymentRefundIntegrationTest` (7), `PaymentMigrationTest` |
| Preserved F-005 behavior (owner, 15-minute cutoff, one-time expiry effects) | T007, T015, T026 | Verify owner scoping, exact cutoff, inventory/benefit restoration once, and no direct Order status mutation; rerun F-005 lifecycle/history tests. | PASS — exact-cutoff compensation, owner-scoped history, expiry effects, and F-005 regression selector passed. | `OrderPaymentContextIntegrationTest` (2), `OrderLifecycleIntegrationTest` (6), `OrderHistorySecurityTest` (3); F-005 selector (101) |
| Constitution/module boundaries and additive migration | T001-T005, T022, T026 | Fresh V1-V7 and V6 upgrade pass; Payment accesses only named Order confirmation, Contract, and Platform; no Order-to-Payment dependency or cycle. | PASS — fresh V1-V7 and V6-to-V7 migration checks, module-boundary tests, and full verification passed. | `PaymentMigrationTest` (2), `CartMigrationTest` (2), `ModuleBoundaryTest` (6), full `clean verify` (547) |

## Notes

- Keep all payment/refund behavior mock-only. No new dependency, real provider, shopper-facing refund endpoint, or UI is authorized.
- Preserve V1-V6 and existing Order behavior; rollback leaves payment data intact after financial state is written.
- Record only actual test results in the verification matrix/quickstart during implementation; never replace pending status with expected outcomes.
