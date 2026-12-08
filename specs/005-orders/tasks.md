---
description: "Implementation tasks for F-005 Orders"
---

# Tasks: Orders (F-005)

**Input**: Approved design documents in `specs/005-orders/`.

**Prerequisites**: `plan.md` and `spec.md`; also `research.md`, `data-model.md`, `contracts/orders.yaml`, and `quickstart.md`.

**Tests**: Included because the specification defines mandatory independent acceptance tests and measurable success criteria. Add tests before implementation and verify the assertions fail for the missing behavior.

**Organization**: Tasks are grouped by approved user story. F-005 implementation was authorized after review of these tasks and the cross-artifact analysis.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Tasks may run in parallel without editing the same files or depending on incomplete work.
- **[Story]**: User-story trace label; omitted for setup, foundation, and polish tasks.
- Every task names its concrete source, test, contract, migration, or documentation path.

## Phase 1: Setup (Contract-First API)

**Purpose**: Reconcile the reviewed design excerpt with the repository's single canonical OpenAPI contract. No new project or dependency setup is required.

- [X] T001 Merge the F-005 operations and schemas from `specs/005-orders/contracts/orders.yaml` into `api/openapi.yaml`; retain the repository's OpenAPI 3.1.0 / 3.0-compatible subset, session-cookie security, CSRF description, shared Problem responses, and add the stable `IDEMPOTENCY_KEY_REUSED` and `BUY_AGAIN_UNAVAILABLE` error codes before generating interfaces.
- [X] T002 Extend `backend/src/test/java/com/bookworm/contract/ContractValidityTest.java` to assert the checkout quote, order placement, list/detail, and Buy Again operations, required security/idempotency declarations, the quoted UUID `Idempotency-Key`, error codes, response schemas, and order-history `size` maximum of 100; add `backend/src/test/java/com/bookworm/platform/error/ProblemFactoryTest.java` assertions for the new error-code status/title mappings.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish V6 persistence and enforce the module APIs before any user-story implementation.

**⚠️ CRITICAL**: All tasks in this phase block User Stories 1–3.

- [X] T003 [P] Add `backend/src/test/java/com/bookworm/persistence/OrdersMigrationTest.java` to verify V6 applies to a fresh PostgreSQL 18 database and upgrades a V5 schema, validates the deferred order-submission FK and required indexes/constraints, and leaves V1–V5 checksums unchanged.
- [X] T004 [P] Extend `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to require only the planned `order -> cart::order-checkout`, `order -> catalog::order-stock`, `order -> member::order-address` dependencies and the `order::payment-confirmation` named API, with no module cycle or repository/entity crossing.
- [X] T005 Implement `backend/src/main/resources/db/migration/V6__orders.sql` with `customer_order`, `order_line`, `order_status_history`, `order_submission`, and `cart_buy_again_submission`; add the nullable order link/index to `coupon_redemption`; retain all V1–V5 migrations unchanged; enforce `PENDING_PAYMENT|CONFIRMED|EXPIRED`, `expires_at = placed_at + 15 minutes`, positive order-line quantity, nonnegative money/points, unique `(member_id, operation, idempotency_key)`, unique order submission, FK indexes, and the deferrable `order_submission.order_id` FK.
- [X] T006 Add named-interface package declarations in `backend/src/main/java/com/bookworm/cart/order/package-info.java`, `backend/src/main/java/com/bookworm/catalog/order/package-info.java`, `backend/src/main/java/com/bookworm/member/order/package-info.java`, and `backend/src/main/java/com/bookworm/order/payment/package-info.java`; update `backend/src/main/java/com/bookworm/order/package-info.java` with only the allowed Cart, Catalog, Member, contract, and platform dependencies; map both new generated error codes to their stable status/title in `backend/src/main/java/com/bookworm/platform/error/ProblemFactory.java`.

**Foundation checkpoint (completed before US1/US2)**: The canonical API, V6 schema, and enforced module seams were ready before business use cases began.

---

## Phase 3: User Story 1 - Place the order I reviewed (Priority: P1) 🎯 MVP

**Goal**: A member receives a non-consuming, itemized review and can place exactly that reviewed purchase once, atomically.

**Independent Test**: Review the INR 460 example and prove it changes no stock, benefits, basket, or order history. Place it once and verify exact snapshots/effects; test stale review, invalid address, out-of-stock rollback, same-key retry after basket clearing, changed-key instructions, and two buyers racing for the last shared copy.

### Tests for User Story 1

- [X] T007 [P] [US1] Add `backend/src/test/java/com/bookworm/order/OrderPlacementIntegrationTest.java` for authenticated checkout, physical-versus-digital address rules, non-consuming review, the INR 508/62/100/10 => INR 460 example, stale quote, rollback of earlier stock/benefit writes when a later line fails, missing/malformed key, matching replay after cart clear without clearing a later same-book selection, changed instructions returning `IDEMPOTENCY_KEY_REUSED`/422, two concurrent same-key requests producing one order/result, and two members racing for the last shared copy where the loser retains its complete basket and benefits.
- [X] T008 [P] [US1] Add `backend/src/test/java/com/bookworm/order/CheckoutQuoteIntegrationTest.java` proving the review endpoint returns stable fingerprints for the same sorted server snapshot, changes them when member/basket/price/benefit/address terms change, and never mutates stock, benefits, cart, or order history.

### Implementation for User Story 1

- [X] T009 [P] [US1] Implement `backend/src/main/java/com/bookworm/catalog/order/CatalogOrderStockService.java` as the Catalog-owned current-offer and reservation API; aggregate formats by shared `book_id`, reject quantity overflow, use one conditional stock decrement with `available_quantity >= requested`, process book UUIDs in stable order, reject if any update affects other than one row, and never permit stock below zero.
- [X] T010 [P] [US1] Implement the owner-checked address view in `backend/src/main/java/com/bookworm/member/order/OrderAddressService.java` and `OrderAddressData.java`; copy only an address owned by the authenticated member and preserve contract bounds verbatim: `recipientName maxLength 120`, `contactPhone maxLength 32`, `addressLine1 maxLength 200`, nullable `addressLine2 maxLength 200`, `locality maxLength 120`, `region maxLength 120`, `postalCode maxLength 32`, and `countryCode ^[A-Z]{2}$`.
- [X] T011 [P] [US1] Implement `backend/src/main/java/com/bookworm/cart/order/CartOrderCheckoutService.java` and `CartOrderCheckoutData.java` to expose the existing F-004 `CartPricingService` quote, lock/version-check the member cart, validate the selected coupon and points, debit eligible points, insert the unique `(coupon_id, member_id)` redemption linked to the order, and clear only the exact reviewed cart selections/coupon/points in the caller's transaction; retain nonnegative `BIGINT` points and never debit during review.
- [X] T012 [US1] Implement Order-owned `Order`, `OrderLine`, `OrderAddressSnapshot`, `OrderSubmission`, and initial `OrderStatusHistory` mappings under `backend/src/main/java/com/bookworm/order/model/`; map the member FK, member-visible reference, placement/expiry/optional confirmation instants, all six INR totals, currency, nullable applied coupon, points used, and optimistic version; preserve the exact state enum `PENDING_PAYMENT|CONFIRMED|EXPIRED`, `expires_at = placed_at + 15 minutes`, nullable address only for digital-only orders, INR `NUMERIC` money/currency, `title maxLength 250`, `format code maxLength 32`, positive line quantity, original delivery snapshots, and unique member/operation/key submission semantics.
- [X] T013 [US1] Implement `backend/src/main/java/com/bookworm/order/service/CheckoutReviewFingerprint.java` with a versioned, deterministic, sorted canonical encoding and SHA-256 over member, format IDs/quantities, server-derived amount/benefit terms, and selected address; keep the fingerprint a stale-review guard only, never an authorization token or price source.
- [X] T014 [US1] Implement `backend/src/main/java/com/bookworm/order/service/OrderPlacementService.java` as the transactional coordinator: check a prior member-scoped submission before reading the mutable cart; require the quoted UUID Structured Fields `Idempotency-Key`; return the original order for a matching replay, throw an explicit key-reuse exception mapped by `backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java` to `IDEMPOTENCY_KEY_REUSED`/422 for changed instructions, recalculate and compare the current quote, validate the owned address, create the pending order, reserve stock, consume benefits, save snapshots/history, and roll back every effect if any step fails.
- [X] T015 [US1] Implement the generated MVC operations in `backend/src/main/java/com/bookworm/order/web/OrderController.java` for `GET /api/v1/checkout/quote` and `POST /api/v1/orders`; require an authenticated member and CSRF on placement, return 201 plus `Location`, use shared Problem Details, and expose no client-controlled owner, price, total, status, or payment field.
- [X] T016 [US1] Run `.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest" test` from `backend\`; resolve failures and record the actual command, test count, result, and evidence in `specs/005-orders/tasks.md`.

**Checkpoint**: User Story 1 independently satisfies reviewed checkout and atomic, idempotent placement; payment remains due.

---

## Phase 4: User Story 2 - Know what I ordered and its status (Priority: P1)

**Goal**: Members can inspect their own immutable order history; trusted payment success and the 15-minute expiry race to one terminal outcome with exactly-once restoration.

**Independent Test**: With two members and fixed `Clock`, verify empty/newest-first history, cross-member 404, immutable snapshots, one trusted confirmation, pending at `14:59:59.999`, expiry at exactly `15:00:00`, restored stock/points/coupon, and no double transition under duplicate or concurrent work.

### Tests for User Story 2

- [X] T017 [P] [US2] Add `backend/src/test/java/com/bookworm/order/OrderLifecycleIntegrationTest.java` for pending/confirmed/expired transitions, duplicate trusted success, late success, the exact `now < expires_at` versus `now >= expires_at` boundary, stock/points/coupon restoration, repeat expiry, and a concurrent confirmation/expiry race using an injected fixed `Clock`.
- [X] T018 [P] [US2] Add `backend/src/test/java/com/bookworm/order/OrderHistorySecurityTest.java` for empty and newest-first member history, maximum page size 100, original totals/line/address/status snapshots after catalogue/address edits, and indistinguishable 404 for another member's order.

### Implementation for User Story 2

- [X] T019 [US2] Implement guarded transitions and dated history in `backend/src/main/java/com/bookworm/order/model/Order.java` and `OrderStatusHistory.java`; allow only `PENDING_PAYMENT -> CONFIRMED` strictly before expiry or `PENDING_PAYMENT -> EXPIRED` at/after expiry, require one initial pending event and at most one terminal event, and enforce unique `(order_id, status)`.
- [X] T020 [P] [US2] Add grouped stock release to `backend/src/main/java/com/bookworm/catalog/order/CatalogOrderStockService.java`; restore the recorded quantity by shared `book_id` only when called inside the owning order's pending-to-expired transaction.
- [X] T021 [P] [US2] Add order-linked benefit restoration to `backend/src/main/java/com/bookworm/cart/order/CartOrderCheckoutService.java`; restore the exact recorded points without making `available_points` negative and delete only the matching `(coupon_id, member_id, order_id)` redemption so a confirmed order's coupon remains used.
- [X] T022 [US2] Implement the internal `backend/src/main/java/com/bookworm/order/payment/OrderPaymentConfirmationService.java` named API for trusted F-006 callers; lock and recheck ownership/state/cutoff, make duplicate success harmless, write `confirmed_at` and one status-history row, and when `now >= expires_at` commit guarded expiry/restoration then return a conflict outcome without rolling those writes back; never confirm a late success and do not add a public shopper confirmation endpoint or gateway/payment code.
- [X] T023 [US2] Implement `backend/src/main/java/com/bookworm/order/service/OrderExpiryService.java` and `backend/src/main/java/com/bookworm/order/job/OrderExpiryJob.java`; process due orders in bounded PostgreSQL `FOR UPDATE SKIP LOCKED` batches, invoke the separate transactional service through a Spring bean proxy, and commit status/history, stock, points, and coupon reversal together; expose due-order processing to placement and invoke it for affected books before stock reservation; document that the scheduled sweep is eventual, not a hard real-time SLA.
- [X] T024 [US2] Implement owner-scoped order list/detail queries and MVC routes in `backend/src/main/java/com/bookworm/order/service/OrderQueryService.java` and `backend/src/main/java/com/bookworm/order/web/OrderController.java`; return original snapshots, newest first, cap `size` at 100, and return the shared not-found response for absent or inaccessible IDs.
- [X] T025 [US2] Run `.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test` from `backend\`; resolve failures and record the actual command, test count, result, and evidence in `specs/005-orders/tasks.md`.

**Checkpoint**: User Story 2 works without payment gateway integration and never confirms and expires the same order.

---

## Phase 5: User Story 3 - Buy Again without placing another order (Priority: P2)

**Goal**: A member can merge all formats/quantities from their own confirmed order into the current basket at today's terms, or receive a complete no-change failure.

**Independent Test**: Merge a confirmed order into an existing basket and verify totals use today's prices with zero orders, stock, or benefits consumed; make one line unavailable and verify every affected format is identified and the complete basket remains unchanged; retry the same key and verify no duplicate addition.

### Tests for User Story 3

- [X] T026 [P] [US3] Add `backend/src/test/java/com/bookworm/order/BuyAgainIntegrationTest.java` for owner/confirmed-order checks, current-price preview, existing quantities, same-book format aggregation, successful full merge, unavailable/removed format, insufficient shared stock, every affected format in Problem Details, zero partial writes, and same-key replay without double-add.

### Implementation for User Story 3

- [X] T027 [US3] Implement `backend/src/main/java/com/bookworm/cart/order/CartBuyAgainService.java` using a single Cart transaction and `cart_buy_again_submission`; validate every current format and aggregate same-book desired quantity before writing, add the entire order snapshot or none, store a member/operation/key fingerprint, return affected format IDs on failure, and copy no old address/coupon/points or stock reservation.
- [X] T028 [US3] Implement `backend/src/main/java/com/bookworm/order/service/OrderBuyAgainService.java` and the generated `POST /api/v1/orders/{orderId}/buy-again` method in `backend/src/main/java/com/bookworm/order/web/OrderController.java`; require an owner-scoped confirmed order and quoted UUID Structured Fields `Idempotency-Key`, delegate its immutable line snapshot to Cart, and map `BUY_AGAIN_UNAVAILABLE` through `backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java` to 409 Problem errors whose `field` is `bookFormatId/<uuid>` without rejected values.
- [X] T029 [US3] Run `.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest" test` from `backend\`; resolve failures and record the actual command, test count, result, and evidence in `specs/005-orders/tasks.md`. Passed: 3 tests, 0 failures/errors/skips.

**Checkpoint**: User Story 3 reconstructs a basket only; it never creates an order or consumes stock/benefits.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Validate the complete feature, refresh its evidence, and keep the maintained design documents aligned with the implementation.

- [X] T030 Run the contract, migration, schema-validation, and module-boundary selectors from `backend\` (including `ContractValidityTest`, `OrdersMigrationTest`, and `ModuleBoundaryTest`) and correct any OpenAPI 3.1 drift, fresh/V5 migration failure, FK/index/constraint issue, or boundary violation in `api/openapi.yaml`, `backend/src/main/resources/db/migration/V6__orders.sql`, or the named module API files. Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=OrdersMigrationTest,ProblemFactoryTest,ContractValidityTest,ModuleBoundaryTest" test` — 56 tests, 0 failures/errors/skips; fresh and V5-upgrade migrations plus Hibernate validation passed.
- [X] T031 Run `.\mvnw.cmd -B -ntp -o clean verify` from `backend\`; record the exact test count, failures/errors/skips, and outcome in `specs/005-orders/tasks.md`, and compare the member/catalogue/cart regression selectors with the recorded 26-test baseline in `specs/005-orders/research.md`. Passed: 469 tests, 0 failures/errors/skips; the post-feature baseline selectors also passed all 26 tests.
- [X] T032 Run `graphify update .` from the repository root after implementation and verify the refreshed local graph is under `graphify-out/`; do not enable external LLM extraction or cloud publishing. Final refresh rebuilt 3,751 nodes and 10,848 edges; optional SQL AST extraction was skipped because `tree_sitter_sql` is not installed.
- [X] T033 Update `specs/005-orders/quickstart.md` and the verification table in `specs/005-orders/tasks.md` with the actual commands, assertions, results, and evidence for SC-001–SC-005; explicitly leave any unavailable or unrun check marked as not run, and reconcile documentation with the final contract and behavior.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Canonical contract and contract-shape test first; no project/dependency initialization is needed.
- **Foundational (Phase 2)**: Migration and module-boundary tests precede V6 and module declarations; blocks every user story.
- **User Story 1 (Phase 3)**: Depends on Setup and Foundational. Delivers the MVP checkout/placement path.
- **User Story 2 (Phase 4)**: Depends on the Order aggregate and placement from US1; adds lifecycle and private history.
- **User Story 3 (Phase 5)**: Depends on the confirmed-order history/state from US2 and Cart checkout/offer APIs from US1.
- **Polish (Phase 6)**: Depends on all three user stories being complete.

### User Story Dependencies

- **US1 (P1)**: Starts after Phase 2; no dependency on US2 or US3.
- **US2 (P1)**: Depends on US1's order persistence, snapshots, and placement flow.
- **US3 (P2)**: Depends on US1's Cart/offer module API and US2's confirmed order and owner-scoped history.

### Within Each User Story

- Add focused tests first and verify they fail for the missing behavior.
- Build module-owned APIs and persistence before the transactional use case/controller that consumes them.
- Do not parallelize tasks that edit the same file.
- Each story's final targeted test task must pass before moving to the next story.

### Parallel Opportunities

- Phase 2: T003 migration tests and T004 module tests can proceed independently; after those tests are written, T005 migration and T006 module declarations can proceed in parallel.
- US1: T007 and T008 tests can proceed in parallel. After tests, T009 Catalog, T010 Member, T011 Cart, and T012 Order model work touch separate files/modules and can proceed in parallel; T013–T015 follow their API/model dependencies.
- US2: T017 and T018 tests can proceed in parallel. T020 Catalog stock release and T021 Cart restoration can proceed in parallel after T019's lifecycle invariants are agreed; T022/T023 then compose them. T024 history reads can proceed separately from lifecycle service work after US1.
- US3: T026 tests precede implementation; T027 Cart merge precedes T028 Order delegation/controller because the Order API depends on the Cart operation.
- Polish: T031 full verification and T032 local Graphify refresh can run independently after implementation; T033 records their actual outcomes afterward.

## Verification Table

Update each row with exact test assertions, command/result, and evidence when the corresponding tasks execute.

| Requirement / acceptance criterion | Task IDs | Planned assertion or procedure | Result / evidence |
|---|---|---|---|
| F-005 foundation: canonical contract, error mapping, V6 schema, and module seams | T001–T006, T030 | `.\mvnw.cmd -B -ntp -o "-Dtest=OrdersMigrationTest,ProblemFactoryTest,ContractValidityTest,ModuleBoundaryTest" test` from `backend\` | Passed: 56 tests, 0 failures/errors/skips; fresh-schema and V5-upgrade migrations, Hibernate validation, contract, and module boundaries passed. |
| FR-001, FR-002; US1/AC1 and US1/AC5; SC-001 and SC-003 | T007, T010–T016 | Member-only checkout; physical address ownership; digital address omission; exact INR 460 review; stale quote/invalid address leaves no effects. | Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest" test` — 15 tests, 0 failures/errors/skips. |
| FR-003; US1/AC2 and US1/AC4; SC-001 and SC-002 | T007, T009–T016 | One transaction persists order/snapshots, reserves shared stock, uses benefits, clears only reviewed basket; every failure rolls back all effects. | Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest" test` — 15 tests, 0 failures/errors/skips. |
| FR-004; US1/AC3 and idempotency edge cases; SC-002 and SC-003 | T007, T013–T016 | Missing/malformed key rejected; matching replay after clear returns original; changed instructions rejected; concurrent same key creates one result. | Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest" test` — 15 tests, 0 failures/errors/skips. |
| FR-005; US2/AC3; SC-004 | T017, T019, T022–T025 | Only trusted success confirms once; invalid/duplicate transitions add no history or side effects; no public payment override. | Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test` — 9 tests total (6 lifecycle, 3 history/security), 0 failures/errors/skips; covers duplicate, late, and pre-placement confirmation outcomes. |
| FR-006; US2/AC4; SC-004 | T017, T019–T023 | Before/at cutoff checks; expiry releases stock, points, and linked coupon exactly once; parallel confirmation/expiry has one terminal result. | Passed: same command — 9 tests total, 0 failures/errors/skips; fixed-clock cutoff, restoration, repeat expiry, placement stock reuse, and concurrent confirmation/expiry verified. |
| FR-007; US2/AC1 and US2/AC2; SC-003 and SC-004 | T018, T024–T025 | Empty/newest-first history; original snapshots survive edits; cross-member access returns 404. | Passed: same command — 9 tests total (3 history/security tests), 0 failures/errors/skips; empty/newest-first results, bounded page size, immutable snapshots, and cross-member 404 verified. |
| FR-008; US3/AC1; SC-005 | T026–T029 | Full current-term basket merge; no copied address/benefits, order, stock reservation, or benefit consumption; same-key retry does not add twice. | Passed: `.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest" test` — 3 tests, 0 failures/errors/skips. `BuyAgainIntegrationTest.mergesConfirmedOrderAtCurrentTermsAndReplaysOnce` verifies merge totals, existing quantities, no order/stock/benefit effects, and matching replay. |
| FR-009; US3/AC2; SC-005 | T026–T029 | If any format cannot be added in full, identify all affected IDs and leave every current basket line unchanged. | Passed: same selector — 3 tests, 0 failures/errors/skips. `BuyAgainIntegrationTest.rejectsUnavailableFormatsWithoutPartialChanges` verifies all affected format paths, no rejected values, and unchanged cart, stock, order, and idempotency state. |
| Complete F-005 regression and F-004 preservation | T031 | `.\mvnw.cmd -B -ntp -o clean verify` and the documented 26-test member/catalogue/cart selector. | Passed: full clean verify — 469 tests, 0 failures/errors/skips; baseline selector — 26 tests, 0 failures/errors/skips, matching the recorded pre-F-005 baseline. |

## Parallel Example: User Story 1

```text
After Phase 2 is complete:
- T007: Write OrderPlacementIntegrationTest in backend/src/test/java/com/bookworm/order/OrderPlacementIntegrationTest.java
- T008: Write CheckoutQuoteIntegrationTest in backend/src/test/java/com/bookworm/order/CheckoutQuoteIntegrationTest.java

After both tests are ready:
- T009: Implement Catalog stock API in backend/src/main/java/com/bookworm/catalog/order/CatalogOrderStockService.java
- T010: Implement Member address API in backend/src/main/java/com/bookworm/member/order/OrderAddressService.java
- T011: Implement Cart checkout API in backend/src/main/java/com/bookworm/cart/order/CartOrderCheckoutService.java
- T012: Implement Order persistence model in backend/src/main/java/com/bookworm/order/model/
```

## Implementation Strategy

### MVP First (User Story 1)

1. Complete contract setup and the foundational migration/module boundaries.
2. Implement and independently verify User Story 1.
3. Stop at the US1 checkpoint; review its evidence before proceeding to US2.

### Incremental Delivery

1. Complete US1 for reviewed, atomic, idempotent placement.
2. Complete US2 for private history, trusted confirmation, and expiry.
3. Complete US3 for safe all-or-nothing Buy Again.
4. Run full regression, schema/contract/module checks, Graphify refresh, and retain actual evidence.

