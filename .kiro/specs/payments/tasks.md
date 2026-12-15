# Implementation Plan

## Phase 1: Setup

## Phase 2: Foundational (Blocking Prerequisites)

- [x] T001 [P] Add `PaymentMigrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentMigrationTest.java` for fresh V1-V7 migration, V6 upgrade, Hibernate validation, named checks/uniques, indexed foreign keys, and the one-active-or-captured-attempt-per-order constraint.
- [x] T002 [P] Extend `ModuleBoundaryTest` in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert that Payment may depend only on `order::payment-confirmation`, `contract`, and `platform`, that Order does not depend on Payment, and that no module cycle is introduced.
- [x] T003 Add `V7__payments.sql` in `backend/src/main/resources/db/migration/V7__payments.sql` to create `payment_submission`, `payment_attempt`, and `payment_refund` with UUID primary keys, indexed foreign keys, INR `NUMERIC` amounts, named checks/uniques, `UNIQUE (member_id, operation, idempotency_key)`, unique attempt-to-submission linkage, `UNIQUE (payment_id, operation, idempotency_key)` for refunds, and a partial unique index for `PROCESSING`, `UNKNOWN`, or `CAPTURED` attempts per order; do not alter V1-V6.
- [x] T004 Create `PaymentSubmission.java`, `PaymentAttempt.java`, and `PaymentRefund.java` under `backend/src/main/java/com/bookworm/payment/model/`; preserve the data-model constraints: submission states `NOT_REQUIRED`, `PROCESSING`, `UNKNOWN`, `DECLINED`, `SUCCEEDED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`; attempt methods `CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`; attempt states `PROCESSING`, `UNKNOWN`, `DECLINED`, `CAPTURED`; refund states `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; payment and refund amounts are positive INR `NUMERIC` values; zero-payable submissions have no attempt; never map or persist a payment token.
- [x] T005 Create `PaymentSubmissionRepository.java`, `PaymentAttemptRepository.java`, and `PaymentRefundRepository.java` under `backend/src/main/java/com/bookworm/payment/persistence/` with the row-locking queries needed to reserve an order attempt and a captured-payment refund amount; keep persistence access inside the Payment module.

**Checkpoint**: V7 schema, persistence mappings, and architectural boundaries are ready; no HTTP or gateway behavior is implemented yet.

## Phase 3: User Story 1 - Pay for my pending order (Priority: P1, MVP)

**Goal**: Pay the server-recorded positive payable or complete a zero-payable order through the trusted Order boundary, returning the order snapshot and clear payment result.

**Independent Test**: With PostgreSQL Testcontainers, place an unexpired pending order and verify one mock payment for the exact order amount confirms it once and returns the original items; also verify zero-payable confirmation creates no attempt and makes no gateway call.

### Tests for User Story 1

- [x] T006 [P] [US1] Extend `ContractConformanceTest` in `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` to assert the payment operation, required `Idempotency-Key`, request/response fields, session security, and documented 200/202/4xx response shapes.
  _Requirements: 1_
- [x] T007 [P] [US1] Add `OrderPaymentContextIntegrationTest` in `backend/src/test/java/com/bookworm/order/OrderPaymentContextIntegrationTest.java` for owner-only context, indistinguishable missing/inaccessible orders, immutable item/amount snapshots, pending state, and exact-cutoff expiry effects.
  _Requirements: 1_
- [x] T008 [P] [US1] Add `IdempotencyKeyNormalizerTest.java` in `backend/src/test/java/com/bookworm/platform/idempotency/` plus `PaymentServiceTest.java`, `MockPaymentGatewayTest.java`, and `PaymentIntegrationTest.java` under `backend/src/test/java/com/bookworm/payment/`; verify canonical UUID normalization and invalid-key rejection, success for card/debit/UPI/external-wallet, positive payments reject missing method/token, anonymous requests return 401, missing/mismatched-CSRF requests return 403, another member's order returns the indistinguishable 404, and all rejected requests make no gateway call or submission; already-confirmed orders create no attempt or gateway call; verify exact server amount, returned items, rejection of client-supplied amount/currency/owner/status, zero amount with absent/empty body and no attempt/gateway call, supplied zero-payment credentials/raw PAN/CVV rejected, same-key replay ignores replacement token, changed order/method reuse rejected, and no sensitive sentinel in storage/logs/errors.
  _Requirements: 1_

### Implementation for User Story 1

- [x] T009 [US1] Merge the operation and schemas from `specs/006-payments/contracts/payments.yaml` into `api/openapi.yaml`, including `PaymentRequest` method enum `CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`, token `minLength: 1` and `maxLength: 256`, and `PaymentResult` status values `SUCCEEDED`, `DECLINED`, `PROCESSING`, `NOT_REQUIRED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED` plus server-recorded amount/currency/method fields; regenerate the interface under `backend/target/generated-sources/openapi/src/main/java/com/bookworm/contract/api/PaymentsApi.java`.
  _Requirements: 1_
- [x] T010 [US1] Add `OrderPaymentContext.java` and owner-checked `OrderPaymentContextService.java` under `backend/src/main/java/com/bookworm/order/payment/`, plus `OrderPaymentContextTransactionService.java` in `backend/src/main/java/com/bookworm/order/service/`; return only order status, server amount/currency, cutoff, and item snapshot, and apply existing expiry effects when the cutoff has passed.
  _Requirements: 1_
- [x] T011 [US1] Add `PaymentGateway.java` and transient request/result values under `backend/src/main/java/com/bookworm/payment/gateway/`, plus deterministic `MockPaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/adapter/mock/`; support the four specified mock methods, reject raw card/security-code input, and never persist or log the token or full adapter payload.
  _Requirements: 1_
- [x] T012 [US1] Extract quoted-UUID normalization to `backend/src/main/java/com/bookworm/platform/idempotency/IdempotencyKeyNormalizer.java`, update `OrderPlacementService.java` and `OrderBuyAgainService.java` under `backend/src/main/java/com/bookworm/order/service/` to preserve their current behavior, and implement `PaymentApplicationService.java`, `PaymentTransactionService.java`, and `PaymentFinalizationService.java` under `backend/src/main/java/com/bookworm/payment/service/`; validate owner-checked Order context before persisting a submission, fingerprint only member/order/method, persist positive attempts before gateway work, ignore replacement tokens on replay, confirm zero-payable orders without an attempt, and finalize positive payment only through `order::payment-confirmation`.
  _Requirements: 1_
- [x] T013 [US1] Implement `PaymentController.java` in `backend/src/main/java/com/bookworm/payment/web/` against generated `PaymentsApi` at `backend/target/generated-sources/openapi/src/main/java/com/bookworm/contract/api/PaymentsApi.java`, mapping authenticated member identity and generated DTOs to the application service; return the payment result plus immutable order snapshot, require no client-supplied amount/owner/status, and rely on the existing authenticated-session, CSRF, and shared Problem Details infrastructure.
  _Requirements: 1_

**Checkpoint**: User Story 1 is independently testable for positive and zero-payable orders; no real provider or public order-status override exists.

## Phase 4: User Story 2 - Recover safely from an unsuccessful payment (Priority: P1)

**Goal**: Distinguish declines, processing, unknown outcomes, expiry, and success while ensuring retries, races, duplicate outcomes, and late success cannot create duplicate charges or reopen orders.

**Independent Test**: Run PostgreSQL concurrency and reconciliation scenarios: same-key in-flight conflict, concurrent distinct attempts, decline/new-key retry, unknown outcome recovery, exact-cutoff/late success compensation, and duplicate success delivery.

### Tests for User Story 2

- [x] T014 [P] [US2] Extend `PaymentServiceTest.java` under `backend/src/test/java/com/bookworm/payment/` with parameterized assertions for each method (`CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`) and payment result (`SUCCEEDED`, `DECLINED`, `PROCESSING`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`), checking the visible result and matching order state; add `PaymentConcurrencyIntegrationTest.java` in the same directory for same-key races, `PAYMENT_IN_PROGRESS` 409, changed-instruction 422, concurrent distinct attempts, at most one capture per order, and a definitive decline followed by a new key.
  _Requirements: 2_
- [x] T015 [P] [US2] Add `PaymentReconciliationIntegrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentReconciliationIntegrationTest.java` for unknown-before-processing, timeout-after-capture, stable-reference retry, exact 15-minute cutoff, late-success compensation once, visible `COMPENSATION_PENDING` then `COMPENSATED` result, duplicate outcome delivery, and order/inventory state remaining terminal.
  _Requirements: 2_

### Implementation for User Story 2

- [x] T016 [US2] Add `PAYMENT_IN_PROGRESS` to the canonical `ErrorCode` enum in `api/openapi.yaml`, map it to 409 in `backend/src/main/java/com/bookworm/platform/error/ProblemFactory.java`, add `PaymentInProgressException.java` under `backend/src/main/java/com/bookworm/platform/error/`, and handle it in `backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java`; ensure regenerated `ErrorCode` compiles and the code is stable in Problem Details.
  _Requirements: 2_
- [x] T017 [US2] Extend `PaymentApplicationService.java`, `PaymentTransactionService.java`, and `PaymentFinalizationService.java` under `backend/src/main/java/com/bookworm/payment/service/` to make same-key in-flight requests return `PAYMENT_IN_PROGRESS`, reject changed order/method fingerprints, serialize competing attempts with database constraints/locks, preserve the original outcome on replay, and never map `UNKNOWN` to `DECLINED`.
  _Requirements: 2_
- [x] T018 [US2] Extend `PaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/gateway/` and `MockPaymentGateway.java` in `backend/src/main/java/com/bookworm/payment/adapter/mock/` with stable-reference payment/refund status lookup and deterministic unknown/timeout/refund outcomes; make retries query or reuse the original payment/refund reference rather than starting a second capture/refund.
  _Requirements: 2_
- [x] T019 [US2] Add `PaymentReconciliationService.java` under `backend/src/main/java/com/bookworm/payment/service/` and `PaymentReconciliationJob.java` under `backend/src/main/java/com/bookworm/payment/job/`, following `OrderExpiryJob` scheduling conventions and resolving persisted unknown payment/refund operations in bounded batches without holding database transactions across adapter calls.
  _Requirements: 2_
- [x] T020 [US2] Implement late-success compensation in `PaymentFinalizationService.java` and `PaymentReconciliationService.java` under `backend/src/main/java/com/bookworm/payment/service/` so a captured outcome that cannot confirm an expired/transitioned order creates one durable refund request in the same finalization transaction, deduplicates repeated outcomes by attempt ID, and never reopens the order or reclaims released inventory/benefits.
  _Requirements: 2_

**Checkpoint**: User Stories 1 and 2 are independently verified; every uncertain charge is represented durably and cannot be retried as a second capture.

## Phase 5: User Story 3 - Reverse a captured payment when authorized (Priority: P2)

**Goal**: Let trusted internal cancellation/return workflows request bounded full or partial refunds with independent idempotency and reliable unresolved-state handling; expose no shopper refund endpoint.

**Independent Test**: Against PostgreSQL, request full and partial refunds, exceed the remaining captured amount, race partial requests, replay the same key, and reconcile unknown/failing results; confirm successful plus unresolved refund reservations never exceed the capture.

### Tests for User Story 3

- [x] T021 [P] [US3] Add `PaymentRefundIntegrationTest` in `backend/src/test/java/com/bookworm/payment/PaymentRefundIntegrationTest.java` for captured-payment eligibility, full/partial refunds, over-refund rejection, concurrent reservations, same-key replay, definitive-failure/new-key retry, unknown reconciliation, total limits, and absence of a public refund route.
  _Requirements: 3_

### Implementation for User Story 3

- [x] T022 [US3] Add the `payment::refunds` named interface in `backend/src/main/java/com/bookworm/payment/api/package-info.java` and expose a narrow `PaymentRefundService.java` in `backend/src/main/java/com/bookworm/payment/api/`; update `ModuleBoundaryTest.java` in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert the interface and no Order-to-Payment dependency.
  _Requirements: 3_
- [x] T023 [US3] Implement trusted refund orchestration in `backend/src/main/java/com/bookworm/payment/service/PaymentRefundApplicationService.java` using a payment/operation-scoped refund key and fingerprint, permitting only captured funds and returning the persisted refund state without adding an HTTP refund endpoint.
  _Requirements: 3_
- [x] T024 [US3] Implement `PaymentRefundTransactionService.java` in `backend/src/main/java/com/bookworm/payment/service/` to lock the captured payment while reserving amounts, include `SUCCEEDED` plus unresolved refunds in remaining-funds calculations, reject amounts above the remainder, and release a reservation only after definitive failure.
  _Requirements: 3_
- [x] T025 [US3] Extend the existing bounded reconciliation flow in `backend/src/main/java/com/bookworm/payment/service/PaymentReconciliationService.java` to resolve trusted full/partial refund outcomes idempotently by stable refund reference and keep unknown amounts reserved until resolution.
  _Requirements: 3_

**Checkpoint**: All three stories are testable; refunds remain internal, bounded by captured funds, and replay-safe.

## Phase 6: Polish and Cross-Cutting Verification

- [x] T026 Run the focused F-006, F-004, and F-005 selectors and `.\mvnw.cmd -B -ntp -o clean verify` from `backend\`; record each exact command and actual result in `specs/006-payments/quickstart.md`, and fix only failures in the approved F-006 scope.
- [x] T027 Run `graphify update .` from the repository root after code changes and verify the local graph under `graphify-out/` reflects the Payment module and its Order named-interface dependency.
