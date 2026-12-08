# Tasks: Cancel, Return & Shipping (F-007)

**Input**: Approved design documents from `specs/007-cancel-return-shipping/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/openapi-delta.yaml`, `quickstart.md`

**Tests**: Focused tests are included because the approved specification defines independent tests and measurable acceptance criteria. Use the existing JUnit, Spring integration-test, PostgreSQL Testcontainers, architecture, and contract-test patterns; do not use H2.

**Organization**: Tasks are grouped by user story after shared foundation work. The canonical OpenAPI contract and additive V8/V9 migrations are shared prerequisites; user-story work then follows the approved priorities.

## Phase 1: Setup

**Purpose**: Reuse the existing Spring Boot project, Maven Wrapper, OpenAPI generator, and Testcontainers setup.

No project initialization or dependency changes are required.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish the shared persistence, API, module, and idempotency boundaries required by all three user stories.

- [X] T001 [P] Merge `specs/007-cancel-return-shipping/contracts/openapi-delta.yaml` into `api/openapi.yaml`; preserve the canonical contract's documented OpenAPI 3.0-compatible subset, use `nullable` and `enum` rather than 3.1-only schema keywords, and keep OpenAPI as the source for generated interfaces.
- [X] T002 [P] Add `backend/src/main/resources/db/migration/V8__cancel_return_shipping.sql` and `backend/src/main/resources/db/migration/V9__return_decision_idempotency.sql` without editing V1-V7; add Order cancellation, return, refund-work, shipment, shipment-event, return-shipment, Cart points-adjustment, and durable return-decision idempotency persistence with `estimated_delivery_date nullable DATE`, explicit enum/check constraints, foreign-key indexes, and uniqueness rules from `specs/007-cancel-return-shipping/data-model.md`; enforce positive return quantities, one return request per member/order/idempotency key, one request per order/request fingerprint, one outbound shipment per order, one return shipment per return request, and one Cart adjustment per stable source; add `shipping:manage` only to `ADMIN`.
- [X] T003 Update module declarations and allowed dependencies in `backend/src/main/java/com/bookworm/order/package-info.java`, `backend/src/main/java/com/bookworm/payment/package-info.java`, and `backend/src/main/java/com/bookworm/shipping/package-info.java`; preserve Order's existing `cart::order-checkout`, `catalog::order-stock`, and `member::order-address` dependencies and Payment's existing `order::payment-confirmation`, `contract`, and `platform` dependencies; add only Order → `shipping::fulfillment` and Payment → `order::refund-work`, keep Shipping independent of Order and Payment, and retain Cart's existing `@NamedInterface("order-checkout")` in `backend/src/main/java/com/bookworm/cart/order/package-info.java`.
- [X] T004 Create the Order-owned refund-work API and immutable DTOs in `backend/src/main/java/com/bookworm/order/api/RefundWorkService.java` and `backend/src/main/java/com/bookworm/order/api/RefundWorkItem.java`; expose bounded pending-work reads and outcome recording without exposing Order entities or repositories.
- [X] T005 Create the Shipping fulfillment named interface and immutable DTO in `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` and `backend/src/main/java/com/bookworm/shipping/api/ShipmentData.java`; implement the minimal outbound shipment model/repository/service in `backend/src/main/java/com/bookworm/shipping/model/Shipment.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java` with a real READY-shipment cancellation operation so US1 can run independently; keep the interface independent of Order types and extend it with estimate/progress operations in US2 and return operations in US3.
- [X] T006 Add the idempotent Cart points-adjustment interface and implementation in `backend/src/main/java/com/bookworm/cart/order/CartOrderAdjustmentService.java` and `backend/src/main/java/com/bookworm/cart/order/CartOrderAdjustmentData.java`; persist a stable UUID, member ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, whole points amount, and created timestamp; retries must not re-credit the same source, and cancellation must not delete coupon redemption.
- [X] T007 Add an order-scoped refund capability and bounded refund-work processor in `backend/src/main/java/com/bookworm/payment/api/PaymentOrderRefundService.java`, `backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java`, and `backend/src/main/java/com/bookworm/payment/job/PaymentOrderRefundJob.java`; resolve the captured attempt inside Payment, reuse the stable action UUID with `PaymentRefundService`, preserve the existing captured-funds ceiling and reconciliation behavior, and record outcomes through `order::refund-work`.
- [X] T008 Add `backend/src/test/java/com/bookworm/persistence/CancelReturnShippingMigrationTest.java`; verify migration from an empty PostgreSQL database and upgrade from V7, schema constraints/indexes, and that only `ADMIN` receives `shipping:manage`.
- [X] T009 Extend `backend/src/main/java/com/bookworm/order/model/OrderStatus.java`, `backend/src/main/java/com/bookworm/order/model/Order.java`, and `backend/src/main/java/com/bookworm/order/model/OrderStatusHistory.java` with `SHIPPED`, `DELIVERED`, and `CANCELLED` lifecycle transitions plus an immutable nullable `estimated_delivery_date`; preserve purchase, address, line, price, payment, and 15-minute expiry facts.

**Checkpoint**: Shared contract, migration, module APIs, points adjustment, refund processing, and Order lifecycle primitives are ready before story work begins.

---

## Phase 3: User Story 1 - Cancel an eligible order (Priority: P1)

**Goal**: Let the owner cancel a confirmed, unshipped order before the strict 48-hour cutoff; restore stock and points once, keep the coupon consumed, and expose separate refund progress.

**Independent Test**: Exercise an owned confirmed order immediately before and at the 48-hour boundary, a shipped order, a cross-owner request, a replay, and an unknown refund result. Confirm exactly-once stock/points effects, unchanged coupon redemption, immediate cancellation status, and bounded refund reconciliation.

### Tests for User Story 1

- [X] T010 [US1] Add cancellation boundary, ownership, replay, race, side-effect, and refund-outcome tests in `backend/src/test/java/com/bookworm/order/OrderCancellationIntegrationTest.java`; assert acceptance only when `now < confirmedAt + 48 hours`, rejection at the cutoff and after shipment, one stock/points restoration, no coupon reversal, no duplicate refund, and `NOT_REQUIRED` with no Payment work for zero-payable orders.

### Implementation for User Story 1

- [X] T011 [US1] Add the cancellation request entity, repository, and fingerprint handling in `backend/src/main/java/com/bookworm/order/model/CancellationRequest.java` and `backend/src/main/java/com/bookworm/order/persistence/CancellationRequestRepository.java`; scope idempotency to member + order + cancellation operation and persist the accepted result and separate refund status.
- [X] T012 [US1] Implement the transactional cancellation use case in `backend/src/main/java/com/bookworm/order/service/OrderCancellationTransactionService.java`; lock Order before Shipping, derive the owner from authentication, require `CONFIRMED`, not shipped, and `now < confirmedAt + 48 hours`, then cancel once, release Catalog stock, apply the Cart points-only adjustment, cancel any READY shipment, and persist the cancellation without reversing the coupon; create durable refund work only for positive payable and report `NOT_REQUIRED` for zero-payable orders.
- [X] T013 [US1] Implement owner-scoped cancellation POST/GET handlers and response mapping in `backend/src/main/java/com/bookworm/order/web/OrderCancellationController.java` and `backend/src/main/java/com/bookworm/order/mapping/OrderCancellationResponseMapper.java`; return the original result on matching replay and expose refund progress separately from Order status; because the approved cancellation operation is bodyless, fingerprint its canonical route/operation input and retain mismatch rejection as a defensive invariant without inventing client instructions.

**Checkpoint**: Cancellation is independently testable with persisted shipment state and the shared Payment refund-work processor.

---

## Phase 4: User Story 2 - Review shipping cost and delivery estimate (Priority: P1)

**Goal**: Show the unchanged server-derived F-004 delivery charge and a deterministic, explicitly approximate destination estimate before order placement; let trusted operations record legal outbound shipment progress.

**Independent Test**: Quote physical baskets to two configured supported PIN prefixes, an unsupported/malformed destination, and a digital-only basket. Verify stable estimate dates with a fixed Clock, unchanged tariff, immutable placement snapshot, shipment activation only after payment, and ADMIN-only manual progress.

### Tests for User Story 2

- [X] T014 [US2] Add fixed-Clock policy and checkout quote tests in `backend/src/test/java/com/bookworm/shipping/ShippingEstimateServiceTest.java` and `backend/src/test/java/com/bookworm/order/OrderPlacementIntegrationTest.java`; cover supported and unsupported prefixes, malformed destinations, digital-only baskets, stable review fingerprints, unchanged F-004 amounts, and quote-to-order estimate consistency.
- [X] T015 [US2] Add shipment lifecycle and authorization tests in `backend/src/test/java/com/bookworm/order/OrderLifecycleIntegrationTest.java`; prove payment confirmation activates a dormant shipment, expiry/cancellation cancels READY shipment, legal SHIPPED/DELIVERED transitions are recorded once, `CUSTOMER` is denied, and `ADMIN` with `shipping:manage` is allowed.

### Implementation for User Story 2

- [X] T016 [US2] Add explicit delivery-zone and return-instruction configuration in `backend/src/main/java/com/bookworm/shipping/config/ShippingProperties.java` and `backend/src/main/resources/application.yml`; validate six-digit Indian PIN prefixes and positive coarse day bands, do not invent production zones or a return address, and fail closed for absent/unsupported estimate data.
- [X] T017 [US2] Implement the deterministic local estimate policy in `backend/src/main/java/com/bookworm/shipping/service/DeliveryEstimatePolicy.java`; use injected `Clock`, UTC calendar dates, configured PIN-prefix day bands, and an explicitly approximate result, returning no estimate for unsupported prefixes.
- [X] T018 [US2] Extend `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` and the foundational outbound shipment model/service in `backend/src/main/java/com/bookworm/shipping/model/Shipment.java`, `backend/src/main/java/com/bookworm/shipping/model/ShipmentEvent.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java` with estimate, dormant creation, payment activation, append-only manual events, and legal transitions; enforce one outbound shipment per physical Order and statuses `PENDING_PAYMENT`, `READY`, `SHIPPED`, `DELIVERED`, and `CANCELLED`.
- [X] T019 [US2] Extend checkout quote calculation and review fingerprinting in `backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java`, `backend/src/main/java/com/bookworm/order/service/CheckoutReviewFingerprint.java`, and `backend/src/main/java/com/bookworm/order/mapping/OrderResponseMapper.java`; derive estimates from the verified saved address and current server-owned cart, preserve the F-004 tariff, and include estimate terms in stale-review validation.
- [X] T020 [US2] Integrate the accepted estimate and outbound shipment lifecycle in `backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java`, `backend/src/main/java/com/bookworm/order/service/OrderPaymentConfirmationTransactionService.java`, and `backend/src/main/java/com/bookworm/order/service/OrderExpiryEffects.java`; snapshot the accepted estimate, create a `PENDING_PAYMENT` intent at placement, activate it on payment confirmation, and cancel it on expiry or accepted cancellation without altering the F-005 cutoff.
- [X] T021 [US2] Implement trusted manual outbound shipment-progress operations in `backend/src/main/java/com/bookworm/shipping/service/ShipmentOperationsService.java` and `backend/src/main/java/com/bookworm/order/web/ShipmentOperationsController.java` for the `Outbound Shipping Operations` generated API tag; require `shipping:manage`, enforce legal transitions and operations idempotency, append safe bounded event references, and synchronize Order lifecycle status through the Shipping named interface.

**Checkpoint**: Physical and digital quotes, immutable estimate snapshots, outbound shipment state, and trusted manual progress pass independently.

---

## Phase 5: User Story 3 - Request an eligible return (Priority: P2)

**Goal**: Let an owner request eligible partial returns within seven UTC calendar days, follow return shipment instructions/progress, and receive proportional cash/points value only after trusted goods acceptance.

**Independent Test**: Use delivered physical lines with partial and full quantities, repeated payloads under different keys, invalid reasons/windows/quantities, and trusted accept/reject decisions. Confirm no refund or points credit before acceptance, deterministic non-overallocating calculations after acceptance, and no delivery refund.

### Tests for User Story 3

- [X] T022 [US3] Add proportional allocation and cumulative rounding tests in `backend/src/test/java/com/bookworm/order/ReturnValueAllocatorTest.java`; verify discount, tax, and redeemed points use returned original merchandise subtotal / original order merchandise subtotal, cash equals returned subtotal minus allocated discount plus allocated tax minus allocated points value, delivery is excluded, and sequential partial returns cannot over-allocate paise or whole points.
- [X] T023 [US3] Add return eligibility, ownership, deduplication, shipment, and refund integration tests in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; assert only `DAMAGED`, `DEFECTIVE`, and `INCORRECT`, the seventh UTC calendar date is inclusive, quantities are positive and do not exceed purchased quantities, identical payloads deduplicate across keys, and no refund/points credit occurs before trusted acceptance.

### Implementation for User Story 3

- [X] T024 [US3] Add Order-owned ReturnRequest and ReturnLine entities/repositories in `backend/src/main/java/com/bookworm/order/model/ReturnRequest.java`, `backend/src/main/java/com/bookworm/order/model/ReturnLine.java`, and `backend/src/main/java/com/bookworm/order/persistence/ReturnRequestRepository.java`; enforce positive quantities, unique line selection per request, one request per member/order/idempotency key, one request per order/request fingerprint, and only physical lines with reasons `DAMAGED`, `DEFECTIVE`, or `INCORRECT`.
- [X] T025 [US3] Implement return eligibility, owner checks, and idempotent request creation in `backend/src/main/java/com/bookworm/order/service/OrderReturnService.java`; require a delivered owned order, accept requests through the seventh UTC calendar date after delivery, serialize cumulative quantities under the Order lock, and return the existing request for identical payloads even when idempotency keys differ.
- [X] T026 [US3] Extend `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` with return-shipment issuance/progress methods and add the immutable `backend/src/main/java/com/bookworm/shipping/api/ReturnShipmentData.java`; implement `backend/src/main/java/com/bookworm/shipping/model/ReturnShipment.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ReturnShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ReturnShipmentService.java`; enforce one `ReturnShipment` per eligible ReturnRequest, return configured instructions with a maximum length of 2000 characters, and allow only `INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, and `CLOSED`.
- [X] T027 [US3] Implement immutable-snapshot partial-return allocation in `backend/src/main/java/com/bookworm/order/service/ReturnValueAllocator.java`; calculate the returned original merchandise subtotal ratio, allocate order-level discount/tax/points with deterministic cumulative rounding, exclude delivery, and report a zero-cash refund as `NOT_REQUIRED`.
- [X] T028 [US3] Implement trusted return acceptance/rejection in `backend/src/main/java/com/bookworm/order/service/OrderReturnOperationsService.java`; require `shipping:manage`, create refund work and re-credit attributable points exactly once only after accepted goods receipt, create no Payment work for zero-cash returns, and keep shipment receipt distinct from acceptance.
- [X] T029 [US3] Implement owner-scoped return create/list responses and progress/decision handlers in `backend/src/main/java/com/bookworm/order/web/OrderReturnController.java`, `backend/src/main/java/com/bookworm/order/web/ReturnOperationsController.java`, and `backend/src/main/java/com/bookworm/order/mapping/OrderReturnResponseMapper.java` for the distinct `Return Operations` generated API tag; keep return/refund progress separate from original Order and Payment snapshots.

**Checkpoint**: Returns are independently testable from eligibility through accepted-goods accounting and bounded Payment reconciliation.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Close operational/documentation gaps, verify contracts and preserved behavior, and record evidence against every acceptance criterion.

- [X] T030 Update `docs/runbook.md` with the required deployment configuration for supported PIN-prefix estimate bands and return instructions; state that production values must be supplied by the operator and are not fabricated defaults.
- [X] T031 Update `specs/007-cancel-return-shipping/quickstart.md` and `specs/007-cancel-return-shipping/tasks.md` to use the implemented test class names and record actual results for each verification-table row after implementation.
- [X] T032 Run contract validity and conformance checks for `api/openapi.yaml` and the generated interfaces with `.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml -Dtest=ContractValidityTest,ContractConformanceTest test`; record the exact result in `specs/007-cancel-return-shipping/tasks.md`.
- [X] T033 Run focused F-007 PostgreSQL integration tests and then `.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify`; record actual pass/fail counts, environment limitations, and preserved F-003/F-004/F-005 regression outcomes in `specs/007-cancel-return-shipping/tasks.md`.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Existing project infrastructure; no setup tasks.
- **Foundational (Phase 2)**: Contract, migration, module boundaries, shared adjustment/refund APIs, migration verification, and lifecycle primitives must complete before story tasks.
- **User Stories (Phase 3+)**: Each story depends on Phase 2. Execute in priority order for the MVP; shared Order lifecycle and Shipping persistence changes mean the implementation work should be sequenced where the same source files are touched.
- **Polish (Phase 6)**: Depends on all accepted stories and their focused tests.

### User Story Dependencies

- **US1 (P1)**: Starts after Phase 2; no business dependency on US2 or US3. Uses the shared fulfillment interface to cancel any READY shipment.
- **US2 (P1)**: Starts after Phase 2; the foundational shipment model and `cancelReady` service let it be implemented and tested independently of US1.
- **US3 (P2)**: Starts after Phase 2; return shipment and refund processing use the shared Shipping and Order refund-work interfaces. It must not depend on cancellation state or mutate original purchase snapshots.

### Within Each User Story

- Add focused tests before or alongside implementation and make them pass before the story checkpoint.
- Keep contract changes in the shared foundational task before generated controller implementations.
- Persisted models and repositories precede transactional services; services precede controllers/mappers.
- Lock Order before Shipping, use stable action IDs, and preserve module ownership at every call boundary.

### Parallel Opportunities

- T001 contract merge and T002 migration can proceed in parallel because they touch separate files.
- T004 Order refund-work API and T005 Shipping fulfillment API can proceed in parallel after T003 module declarations.
- T010 cancellation tests can be authored against the agreed contract while T011 cancellation persistence/model work is prepared.
- T014 estimate tests and T015 shipment/security tests are separate test files; implementation tasks that touch shared Order files should remain sequenced.
- T022 allocator tests and T023 return workflow integration tests can be authored in parallel; return model and API implementation should remain sequenced where files overlap.

---

## Parallel Example: Shared Foundation

```text
Task: T001 Merge the F-007 OpenAPI delta into api/openapi.yaml
Task: T002 Add the additive V8 migration in backend/src/main/resources/db/migration/V8__cancel_return_shipping.sql
```

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 2: Shared contract, schema, module boundaries, and durable refund/adjustment interfaces.
2. Complete Phase 3: Cancellation and its focused tests.
3. Stop and validate strict cutoff, ownership, exactly-once effects, coupon preservation, and refund reconciliation independently.
4. Do not deploy until the required operator-owned configuration and all applicable stories are complete.

### Incremental Delivery

1. Deliver cancellation (US1) with shared durable refund processing.
2. Add destination quote and outbound shipment tracking (US2) without changing the existing tariff or catalogue estimate.
3. Add eligible returns (US3) with acceptance-gated proportional refund and points re-credit.
4. Complete contract, migration, and full regression checks before declaring F-007 complete.

## Verification Traceability

Focused verification command:

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml "-Dtest=PaymentRefundIntegrationTest,OrderCancellationIntegrationTest,ModuleBoundaryTest,CancelReturnShippingMigrationTest,ShippingEstimateServiceTest,OrderPlacementIntegrationTest,OrderLifecycleIntegrationTest,ReturnValueAllocatorTest,ReturnRequestIntegrationTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD SUCCESS**, 57 tests, 0 failures, 0 errors, 0 skipped.

| Acceptance criterion | Tasks | Verification evidence | Result |
|---|---|---|---|
| SC-001: strict 48-hour cancellation cutoff and shipped-order rejection | T010-T012 | `OrderCancellationIntegrationTest`: cutoff and shipped-state cases | PASS; covered by the focused command above |
| SC-002: one accepted cancellation/return and at most one refund/shipment under retries/concurrency | T010, T023-T025, T028, T034 | Cancellation replay/race; sequential and concurrent cross-key return deduplication with one request and shipment; migration uniqueness checks | PASS; focused convergence tests below |
| SC-004: estimate is approximate, deterministic, and consistent with quote/order; delivery tariff unchanged | T014-T020 | `ShippingEstimateServiceTest`, `OrderPlacementIntegrationTest`, and `OrderLifecycleIntegrationTest` | PASS; covered by the focused command above |
| SC-003: one-time stock/points restoration; coupon remains consumed; rejected requests have no side effects | T010-T013, T036 | `OrderCancellationIntegrationTest` side-effect assertions; `ReturnRequestIntegrationTest` verifies rejected returns create no refund/points credit and zero-cash acceptance re-credits once | PASS; focused convergence tests below |
| SC-005: eligible partial returns; rejected requests create no refund/shipment | T023-T026, T035 | `ReturnRequestIntegrationTest`: inclusive seventh calendar date, later-date rejection, invalid reason/quantity, cumulative quantity, undelivered-order and digital-line rejection, and no side effects | PASS; focused convergence tests below |
| SC-006: successful plus unresolved refunds do not exceed captured funds | T007, T010, T023, T028, T037 | `PaymentRefundIntegrationTest` verifies captured-funds limits and RETURN work through UNKNOWN reconciliation to one successful provider refund | PASS; focused convergence tests below |
| SC-007: shopper access is owner-scoped; operations require `shipping:manage` | T008, T015, T023, T029 | `CancelReturnShippingMigrationTest`, `OrderLifecycleIntegrationTest`, and `ReturnRequestIntegrationTest` authorization/ownership assertions | PASS; covered by the focused command above |
| SC-008: partial-return cash/points allocation is proportional and excludes delivery | T022, T027-T028, T036 | `ReturnValueAllocatorTest` cumulative rounding and zero-cash cases; `ReturnRequestIntegrationTest` accepted-return allocation and zero-cash points-only acceptance | PASS; focused convergence tests below |
| Preservation: F-003 estimate, F-004 tariff, F-005 placement/expiry, and F-006 payment behavior remain unchanged | T014-T020, T032-T033 | Focused estimate, placement, lifecycle, refund, contract, and module-boundary regressions; full `clean verify` below | PASS; focused and full checks passed |

Full regression command:

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify
```

Result: **BUILD SUCCESS**, 564 tests, 0 failures, 0 errors, 0 skipped; completed in 4 minutes 6 seconds. PostgreSQL 18 Testcontainers ran successfully. The verification includes the prior F-003/F-004/F-005/F-006 regression suites.

## Notes

- `[P]` marks tasks that touch separate files and have no dependency on unfinished work.
- Every implementation task uses repository paths and the approved `plan.md`, `data-model.md`, and `contracts/openapi-delta.yaml` as its design references.
- The cancellation endpoint is bodyless by approved design; there are no client instruction fields to vary. Same-key retries use the stable canonical route/operation fingerprint, and the generic mismatch guard is defensive rather than an additional cancellation input contract.
- Supported production PIN prefixes, delivery-day bands, fulfillment-origin assumptions, and return instructions remain operator-supplied configuration; do not commit invented real-world values.

## Phase 7: Convergence

**Purpose**: Close remaining F-007 return verification gaps identified against the approved specification and plan.

- [X] T034 [US3] Add a PostgreSQL-backed concurrent identical-return submission case in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; submit the same payload with different idempotency keys and assert both callers receive one request identity, one return shipment is created, and no duplicate refund or points adjustment occurs (SC-002, plan: concurrency verification).
- [X] T035 [US3] Extend `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java` to reject a return for an undelivered order and a digital order line; assert the rejected requests create no return request, return shipment, refund work, or points adjustment (US3/AC2, SC-005).
- [X] T036 [US3] Add end-to-end return decision cases in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; verify rejection closes the return shipment without refund or points credit, and zero-cash acceptance reports `NOT_REQUIRED`, re-credits points exactly once, and creates no Payment refund work (FR-008, SC-003, SC-008, plan: zero-cash returns).
- [X] T037 [US3] Extend `backend/src/test/java/com/bookworm/payment/PaymentRefundIntegrationTest.java` to process a RETURN refund-work item through an unknown result and successful reconciliation; assert the stable refund identity is reused, the return's shopper-visible refund status advances correctly, and only one provider refund is created (FR-008, SC-006, plan: Payment reconciliation).

### Convergence Verification

| Task | Test coverage | Result |
|---|---|---|
| T034 | `ReturnRequestIntegrationTest.concurrentMatchingReturnRequestsWithDifferentKeysCreateOneRequestAndShipment`: both requests return one ID; one request/shipment persists; no refund work or points adjustment is duplicated | PASS |
| T035 | `ReturnRequestIntegrationTest.rejectsUndeliveredOrdersAndDigitalLinesWithoutReturnSideEffects`: undelivered and delivered digital-line requests conflict without return state or financial side effects | PASS |
| T036 | `ReturnRequestIntegrationTest.rejectionAndZeroCashAcceptanceHaveOnlyTheirExpectedSideEffects`: rejected return closes without credits; zero-cash acceptance is `NOT_REQUIRED`, credits once, and creates no refund work | PASS |
| T037 | `PaymentRefundIntegrationTest.processesReturnRefundWorkThroughReconciliation`: RETURN status transitions through UNKNOWN to SUCCEEDED/REFUNDED while one provider refund is created | PASS |

Focused convergence command:

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml "-Dtest=ReturnRequestIntegrationTest,PaymentRefundIntegrationTest" test
```

Result: **BUILD SUCCESS**, 13 tests, 0 failures, 0 errors, 0 skipped. The earlier full-suite result remains 564 tests passing before these convergence tests were added; the full suite was not rerun for this test-only change.
