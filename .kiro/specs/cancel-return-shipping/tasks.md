# Implementation Plan

## Phase 1: Setup

## Phase 2: Foundational (Blocking Prerequisites)

- [x] T001 [P] Merge `specs/007-cancel-return-shipping/contracts/openapi-delta.yaml` into `api/openapi.yaml`; preserve the canonical contract's documented OpenAPI 3.0-compatible subset, use `nullable` and `enum` rather than 3.1-only schema keywords, and keep OpenAPI as the source for generated interfaces.
- [x] T002 [P] Add `backend/src/main/resources/db/migration/V8__cancel_return_shipping.sql` and `backend/src/main/resources/db/migration/V9__return_decision_idempotency.sql` without editing V1-V7; add Order cancellation, return, refund-work, shipment, shipment-event, return-shipment, Cart points-adjustment, and durable return-decision idempotency persistence with `estimated_delivery_date nullable DATE`, explicit enum/check constraints, foreign-key indexes, and uniqueness rules from `specs/007-cancel-return-shipping/data-model.md`; enforce positive return quantities, one return request per member/order/idempotency key, one request per order/request fingerprint, one outbound shipment per order, one return shipment per return request, and one Cart adjustment per stable source; add `shipping:manage` only to `ADMIN`.
- [x] T003 Update module declarations and allowed dependencies in `backend/src/main/java/com/bookworm/order/package-info.java`, `backend/src/main/java/com/bookworm/payment/package-info.java`, and `backend/src/main/java/com/bookworm/shipping/package-info.java`; preserve Order's existing `cart::order-checkout`, `catalog::order-stock`, and `member::order-address` dependencies and Payment's existing `order::payment-confirmation`, `contract`, and `platform` dependencies; add only Order → `shipping::fulfillment` and Payment → `order::refund-work`, keep Shipping independent of Order and Payment, and retain Cart's existing `@NamedInterface("order-checkout")` in `backend/src/main/java/com/bookworm/cart/order/package-info.java`.
- [x] T004 Create the Order-owned refund-work API and immutable DTOs in `backend/src/main/java/com/bookworm/order/api/RefundWorkService.java` and `backend/src/main/java/com/bookworm/order/api/RefundWorkItem.java`; expose bounded pending-work reads and outcome recording without exposing Order entities or repositories.
- [x] T005 Create the Shipping fulfillment named interface and immutable DTO in `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` and `backend/src/main/java/com/bookworm/shipping/api/ShipmentData.java`; implement the minimal outbound shipment model/repository/service in `backend/src/main/java/com/bookworm/shipping/model/Shipment.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java` with a real READY-shipment cancellation operation so US1 can run independently; keep the interface independent of Order types and extend it with estimate/progress operations in US2 and return operations in US3.
- [x] T006 Add the idempotent Cart points-adjustment interface and implementation in `backend/src/main/java/com/bookworm/cart/order/CartOrderAdjustmentService.java` and `backend/src/main/java/com/bookworm/cart/order/CartOrderAdjustmentData.java`; persist a stable UUID, member ID, order ID, source type (`CANCELLATION` or `RETURN`), source record ID, whole points amount, and created timestamp; retries must not re-credit the same source, and cancellation must not delete coupon redemption.
- [x] T007 Add an order-scoped refund capability and bounded refund-work processor in `backend/src/main/java/com/bookworm/payment/api/PaymentOrderRefundService.java`, `backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java`, and `backend/src/main/java/com/bookworm/payment/job/PaymentOrderRefundJob.java`; resolve the captured attempt inside Payment, reuse the stable action UUID with `PaymentRefundService`, preserve the existing captured-funds ceiling and reconciliation behavior, and record outcomes through `order::refund-work`.
- [x] T008 Add `backend/src/test/java/com/bookworm/persistence/CancelReturnShippingMigrationTest.java`; verify migration from an empty PostgreSQL database and upgrade from V7, schema constraints/indexes, and that only `ADMIN` receives `shipping:manage`.
- [x] T009 Extend `backend/src/main/java/com/bookworm/order/model/OrderStatus.java`, `backend/src/main/java/com/bookworm/order/model/Order.java`, and `backend/src/main/java/com/bookworm/order/model/OrderStatusHistory.java` with `SHIPPED`, `DELIVERED`, and `CANCELLED` lifecycle transitions plus an immutable nullable `estimated_delivery_date`; preserve purchase, address, line, price, payment, and 15-minute expiry facts.

**Checkpoint**: Shared contract, migration, module APIs, points adjustment, refund processing, and Order lifecycle primitives are ready before story work begins.

## Phase 3: User Story 1 - Cancel an eligible order (Priority: P1)

**Goal**: Let the owner cancel a confirmed, unshipped order before the strict 48-hour cutoff; restore stock and points once, keep the coupon consumed, and expose separate refund progress.

**Independent Test**: Exercise an owned confirmed order immediately before and at the 48-hour boundary, a shipped order, a cross-owner request, a replay, and an unknown refund result. Confirm exactly-once stock/points effects, unchanged coupon redemption, immediate cancellation status, and bounded refund reconciliation.

### Tests for User Story 1

- [x] T010 [US1] Add cancellation boundary, ownership, replay, race, side-effect, and refund-outcome tests in `backend/src/test/java/com/bookworm/order/OrderCancellationIntegrationTest.java`; assert acceptance only when `now < confirmedAt + 48 hours`, rejection at the cutoff and after shipment, one stock/points restoration, no coupon reversal, no duplicate refund, and `NOT_REQUIRED` with no Payment work for zero-payable orders.
  _Requirements: 1_

### Implementation for User Story 1

- [x] T011 [US1] Add the cancellation request entity, repository, and fingerprint handling in `backend/src/main/java/com/bookworm/order/model/CancellationRequest.java` and `backend/src/main/java/com/bookworm/order/persistence/CancellationRequestRepository.java`; scope idempotency to member + order + cancellation operation and persist the accepted result and separate refund status.
  _Requirements: 1_
- [x] T012 [US1] Implement the transactional cancellation use case in `backend/src/main/java/com/bookworm/order/service/OrderCancellationTransactionService.java`; lock Order before Shipping, derive the owner from authentication, require `CONFIRMED`, not shipped, and `now < confirmedAt + 48 hours`, then cancel once, release Catalog stock, apply the Cart points-only adjustment, cancel any READY shipment, and persist the cancellation without reversing the coupon; create durable refund work only for positive payable and report `NOT_REQUIRED` for zero-payable orders.
  _Requirements: 1_
- [x] T013 [US1] Implement owner-scoped cancellation POST/GET handlers and response mapping in `backend/src/main/java/com/bookworm/order/web/OrderCancellationController.java` and `backend/src/main/java/com/bookworm/order/mapping/OrderCancellationResponseMapper.java`; return the original result on matching replay and expose refund progress separately from Order status; because the approved cancellation operation is bodyless, fingerprint its canonical route/operation input and retain mismatch rejection as a defensive invariant without inventing client instructions.
  _Requirements: 1_

**Checkpoint**: Cancellation is independently testable with persisted shipment state and the shared Payment refund-work processor.

## Phase 4: User Story 2 - Review shipping cost and delivery estimate (Priority: P1)

**Goal**: Show the unchanged server-derived F-004 delivery charge and a deterministic, explicitly approximate destination estimate before order placement; let trusted operations record legal outbound shipment progress.

**Independent Test**: Quote physical baskets to two configured supported PIN prefixes, an unsupported/malformed destination, and a digital-only basket. Verify stable estimate dates with a fixed Clock, unchanged tariff, immutable placement snapshot, shipment activation only after payment, and ADMIN-only manual progress.

### Tests for User Story 2

- [x] T014 [US2] Add fixed-Clock policy and checkout quote tests in `backend/src/test/java/com/bookworm/shipping/ShippingEstimateServiceTest.java` and `backend/src/test/java/com/bookworm/order/OrderPlacementIntegrationTest.java`; cover supported and unsupported prefixes, malformed destinations, digital-only baskets, stable review fingerprints, unchanged F-004 amounts, and quote-to-order estimate consistency.
  _Requirements: 2_
- [x] T015 [US2] Add shipment lifecycle and authorization tests in `backend/src/test/java/com/bookworm/order/OrderLifecycleIntegrationTest.java`; prove payment confirmation activates a dormant shipment, expiry/cancellation cancels READY shipment, legal SHIPPED/DELIVERED transitions are recorded once, `CUSTOMER` is denied, and `ADMIN` with `shipping:manage` is allowed.
  _Requirements: 2_

### Implementation for User Story 2

- [x] T016 [US2] Add explicit delivery-zone and return-instruction configuration in `backend/src/main/java/com/bookworm/shipping/config/ShippingProperties.java` and `backend/src/main/resources/application.yml`; validate six-digit Indian PIN prefixes and positive coarse day bands, do not invent production zones or a return address, and fail closed for absent/unsupported estimate data.
  _Requirements: 2_
- [x] T017 [US2] Implement the deterministic local estimate policy in `backend/src/main/java/com/bookworm/shipping/service/DeliveryEstimatePolicy.java`; use injected `Clock`, UTC calendar dates, configured PIN-prefix day bands, and an explicitly approximate result, returning no estimate for unsupported prefixes.
  _Requirements: 2_
- [x] T018 [US2] Extend `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` and the foundational outbound shipment model/service in `backend/src/main/java/com/bookworm/shipping/model/Shipment.java`, `backend/src/main/java/com/bookworm/shipping/model/ShipmentEvent.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java` with estimate, dormant creation, payment activation, append-only manual events, and legal transitions; enforce one outbound shipment per physical Order and statuses `PENDING_PAYMENT`, `READY`, `SHIPPED`, `DELIVERED`, and `CANCELLED`.
  _Requirements: 2_
- [x] T019 [US2] Extend checkout quote calculation and review fingerprinting in `backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java`, `backend/src/main/java/com/bookworm/order/service/CheckoutReviewFingerprint.java`, and `backend/src/main/java/com/bookworm/order/mapping/OrderResponseMapper.java`; derive estimates from the verified saved address and current server-owned cart, preserve the F-004 tariff, and include estimate terms in stale-review validation.
  _Requirements: 2_
- [x] T020 [US2] Integrate the accepted estimate and outbound shipment lifecycle in `backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java`, `backend/src/main/java/com/bookworm/order/service/OrderPaymentConfirmationTransactionService.java`, and `backend/src/main/java/com/bookworm/order/service/OrderExpiryEffects.java`; snapshot the accepted estimate, create a `PENDING_PAYMENT` intent at placement, activate it on payment confirmation, and cancel it on expiry or accepted cancellation without altering the F-005 cutoff.
  _Requirements: 2_
- [x] T021 [US2] Implement trusted manual outbound shipment-progress operations in `backend/src/main/java/com/bookworm/shipping/service/ShipmentOperationsService.java` and `backend/src/main/java/com/bookworm/order/web/ShipmentOperationsController.java` for the `Outbound Shipping Operations` generated API tag; require `shipping:manage`, enforce legal transitions and operations idempotency, append safe bounded event references, and synchronize Order lifecycle status through the Shipping named interface.
  _Requirements: 2_

**Checkpoint**: Physical and digital quotes, immutable estimate snapshots, outbound shipment state, and trusted manual progress pass independently.

## Phase 5: User Story 3 - Request an eligible return (Priority: P2)

**Goal**: Let an owner request eligible partial returns within seven UTC calendar days, follow return shipment instructions/progress, and receive proportional cash/points value only after trusted goods acceptance.

**Independent Test**: Use delivered physical lines with partial and full quantities, repeated payloads under different keys, invalid reasons/windows/quantities, and trusted accept/reject decisions. Confirm no refund or points credit before acceptance, deterministic non-overallocating calculations after acceptance, and no delivery refund.

### Tests for User Story 3

- [x] T022 [US3] Add proportional allocation and cumulative rounding tests in `backend/src/test/java/com/bookworm/order/ReturnValueAllocatorTest.java`; verify discount, tax, and redeemed points use returned original merchandise subtotal / original order merchandise subtotal, cash equals returned subtotal minus allocated discount plus allocated tax minus allocated points value, delivery is excluded, and sequential partial returns cannot over-allocate paise or whole points.
  _Requirements: 3_
- [x] T023 [US3] Add return eligibility, ownership, deduplication, shipment, and refund integration tests in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; assert only `DAMAGED`, `DEFECTIVE`, and `INCORRECT`, the seventh UTC calendar date is inclusive, quantities are positive and do not exceed purchased quantities, identical payloads deduplicate across keys, and no refund/points credit occurs before trusted acceptance.
  _Requirements: 3_

### Implementation for User Story 3

- [x] T024 [US3] Add Order-owned ReturnRequest and ReturnLine entities/repositories in `backend/src/main/java/com/bookworm/order/model/ReturnRequest.java`, `backend/src/main/java/com/bookworm/order/model/ReturnLine.java`, and `backend/src/main/java/com/bookworm/order/persistence/ReturnRequestRepository.java`; enforce positive quantities, unique line selection per request, one request per member/order/idempotency key, one request per order/request fingerprint, and only physical lines with reasons `DAMAGED`, `DEFECTIVE`, or `INCORRECT`.
  _Requirements: 3_
- [x] T025 [US3] Implement return eligibility, owner checks, and idempotent request creation in `backend/src/main/java/com/bookworm/order/service/OrderReturnService.java`; require a delivered owned order, accept requests through the seventh UTC calendar date after delivery, serialize cumulative quantities under the Order lock, and return the existing request for identical payloads even when idempotency keys differ.
  _Requirements: 3_
- [x] T026 [US3] Extend `backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java` with return-shipment issuance/progress methods and add the immutable `backend/src/main/java/com/bookworm/shipping/api/ReturnShipmentData.java`; implement `backend/src/main/java/com/bookworm/shipping/model/ReturnShipment.java`, `backend/src/main/java/com/bookworm/shipping/persistence/ReturnShipmentRepository.java`, and `backend/src/main/java/com/bookworm/shipping/service/ReturnShipmentService.java`; enforce one `ReturnShipment` per eligible ReturnRequest, return configured instructions with a maximum length of 2000 characters, and allow only `INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, and `CLOSED`.
  _Requirements: 3_
- [x] T027 [US3] Implement immutable-snapshot partial-return allocation in `backend/src/main/java/com/bookworm/order/service/ReturnValueAllocator.java`; calculate the returned original merchandise subtotal ratio, allocate order-level discount/tax/points with deterministic cumulative rounding, exclude delivery, and report a zero-cash refund as `NOT_REQUIRED`.
  _Requirements: 3_
- [x] T028 [US3] Implement trusted return acceptance/rejection in `backend/src/main/java/com/bookworm/order/service/OrderReturnOperationsService.java`; require `shipping:manage`, create refund work and re-credit attributable points exactly once only after accepted goods receipt, create no Payment work for zero-cash returns, and keep shipment receipt distinct from acceptance.
  _Requirements: 3_
- [x] T029 [US3] Implement owner-scoped return create/list responses and progress/decision handlers in `backend/src/main/java/com/bookworm/order/web/OrderReturnController.java`, `backend/src/main/java/com/bookworm/order/web/ReturnOperationsController.java`, and `backend/src/main/java/com/bookworm/order/mapping/OrderReturnResponseMapper.java` for the distinct `Return Operations` generated API tag; keep return/refund progress separate from original Order and Payment snapshots.
  _Requirements: 3_

**Checkpoint**: Returns are independently testable from eligibility through accepted-goods accounting and bounded Payment reconciliation.

## Phase 6: Polish & Cross-Cutting Concerns

- [x] T030 Update `docs/runbook.md` with the required deployment configuration for supported PIN-prefix estimate bands and return instructions; state that production values must be supplied by the operator and are not fabricated defaults.
- [x] T031 Update `specs/007-cancel-return-shipping/quickstart.md` and `specs/007-cancel-return-shipping/tasks.md` to use the implemented test class names and record actual results for each verification-table row after implementation.
- [x] T032 Run contract validity and conformance checks for `api/openapi.yaml` and the generated interfaces with `.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml -Dtest=ContractValidityTest,ContractConformanceTest test`; record the exact result in `specs/007-cancel-return-shipping/tasks.md`.
- [x] T033 Run focused F-007 PostgreSQL integration tests and then `.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify`; record actual pass/fail counts, environment limitations, and preserved F-003/F-004/F-005 regression outcomes in `specs/007-cancel-return-shipping/tasks.md`.

## Phase 7: Convergence

- [x] T034 [US3] Add a PostgreSQL-backed concurrent identical-return submission case in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; submit the same payload with different idempotency keys and assert both callers receive one request identity, one return shipment is created, and no duplicate refund or points adjustment occurs (SC-002, plan: concurrency verification).
  _Requirements: 3_
- [x] T035 [US3] Extend `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java` to reject a return for an undelivered order and a digital order line; assert the rejected requests create no return request, return shipment, refund work, or points adjustment (US3/AC2, SC-005).
  _Requirements: 3_
- [x] T036 [US3] Add end-to-end return decision cases in `backend/src/test/java/com/bookworm/order/ReturnRequestIntegrationTest.java`; verify rejection closes the return shipment without refund or points credit, and zero-cash acceptance reports `NOT_REQUIRED`, re-credits points exactly once, and creates no Payment refund work (FR-008, SC-003, SC-008, plan: zero-cash returns).
  _Requirements: 3_
- [x] T037 [US3] Extend `backend/src/test/java/com/bookworm/payment/PaymentRefundIntegrationTest.java` to process a RETURN refund-work item through an unknown result and successful reconciliation; assert the stable refund identity is reused, the return's shopper-visible refund status advances correctly, and only one provider refund is created (FR-008, SC-006, plan: Payment reconciliation).
  _Requirements: 3_

### Convergence Verification
