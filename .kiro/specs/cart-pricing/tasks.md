# Implementation Plan

## Phase 1: Setup

- [x] T001 Extend `api/openapi.yaml` with the reviewed F-004 cart paths, request/response schemas, guest/member access, member-only benefits, CSRF requirements, and shared Problem Details/correlation responses from `specs/004-cart-pricing/contracts/cart.openapi.yaml`; update the public-operation allowlists in `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` and `backend/src/test/java/com/bookworm/contract/ContractConformanceSliceTest.java`.
- [x] T002 Run `.\mvnw.cmd -B -ntp -o generate-sources` from `backend/`; verify the generated cart interfaces and DTOs appear under `backend/target/generated-sources/openapi/`. Run contract validity and conformance tests after the route handlers are implemented in T033.

## Phase 2: Foundational (Blocking Prerequisites)

- [x] T003 [P] Add PostgreSQL 18 Testcontainers migration coverage (no H2) in `backend/src/test/java/com/bookworm/cart/CartMigrationTest.java` for a clean install and upgrade from V4, including `delivery_class`, cart/line/transfer tables, coupon/redemption tables, points balance constraints, and rejection of invalid coupon rows by database CHECK constraints; reconcile the V1–V4 assertions in the existing migration tests.
- [x] T004 [P] Extend `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert that Cart may depend on Catalog and Member may depend on Cart, with no cross-module repository/entity access.
- [x] T005 Add additive `backend/src/main/resources/db/migration/V5__cart_pricing.sql` without editing V1–V4; enforce `"(cart_id, book_format_id) unique; positive BIGINT desired quantity"`, `"unique member_id FK"`, `"nonnegative BIGINT points_selected"`, `"(coupon_id, member_id) unique"`, `"nonnegative BIGINT available points"`, and optimistic `version` columns. Add PostgreSQL CHECK constraints for coupon kind, exactly one fixed amount or percentage, nonnegative amount/minimum/maximum values, and percentage in `(0,100]`; index foreign keys, cascade the cart-to-line FK, restrict book-format deletion, and constrain `delivery_class` to `PHYSICAL`/`DIGITAL`, default existing formats to `PHYSICAL`, and classify seeded `EBOOK` as `DIGITAL`. Keep V1–V4 unchanged.
- [x] T006 Declare the closed Cart module and only the planned edges in `backend/src/main/java/com/bookworm/cart/package-info.java` and `backend/src/main/java/com/bookworm/member/package-info.java`; satisfy the module-boundary assertions in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java`.

**Checkpoint**: The root contract generates successfully, V5 is additive and PostgreSQL-tested, and the Cart/Catalog/Member module edges are explicit.

## Phase 3: User Story 1 — Build and edit my basket (Priority: P1)

**Goal**: Guests and members can privately read and edit their basket; sign-in merges guest selections once without losing or leaking them.

**Independent Test**: Exercise guest and member add/set/remove/read flows with two isolated sessions/accounts, shared book stock across formats, and the real sign-in/session-fixation path. Verify returned quantity counts, no cross-owner access, no stock reservation, and one-time merge.

### Tests for User Story 1

- [x] T007 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartServiceTest.java` cases for repeated same-format additions, set/remove semantics, aggregate quantity count, unknown formats, non-whole/nonpositive quantities, multi-format shared-stock checks, over-stock rejection without partial writes, and reductions/removals of stale lines. *(Non-whole quantities are rejected during JSON binding before the service is called, so that case is asserted in `CartControllerTest`; `CartServiceTest` covers nonpositive quantities.)*
  _Requirements: 1_
- [x] T008 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartControllerIntegrationTest.java` cases for guest/member CRUD, CSRF on mutations, current-owner isolation, session expiry, a zero-valued empty-cart response, and concurrent member updates returning a safe 409 without a lost update.
  _Requirements: 1_
- [x] T009 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartSessionMergeIntegrationTest.java` cases that sign in through the existing `AuthenticationController` and `SessionAuthenticationStrategy`; verify failed authentication does not transfer, same-format lines merge once, over-stock quantities remain flagged, retries do not duplicate, transfer tokens cannot be replayed for another member, and sign-out does not expose the member cart to a guest.
  _Requirements: 1_

### Implementation for User Story 1

- [x] T010 [P] [US1] Add `backend/src/main/java/com/bookworm/catalog/book/DeliveryClass.java`, persist the constrained `PHYSICAL`/`DIGITAL` value in `backend/src/main/java/com/bookworm/catalog/book/BookFormat.java`, and expose a narrow Catalog-owned price/availability/delivery projection in `backend/src/main/java/com/bookworm/catalog/book/CartOfferData.java` and `backend/src/main/java/com/bookworm/catalog/book/CartOfferReadService.java`; leave public catalogue responses unchanged.
  _Requirements: 1_
- [x] T011 [P] [US1] Implement `backend/src/main/java/com/bookworm/cart/model/MemberCart.java` with an optimistic `@Version` field, `backend/src/main/java/com/bookworm/cart/model/CartLine.java`, `backend/src/main/java/com/bookworm/cart/model/GuestCartTransfer.java`, and their repositories under `backend/src/main/java/com/bookworm/cart/persistence/`; enforce the data-model constraints `"(cart_id, book_format_id) unique; positive BIGINT desired quantity"`, `"unique member_id FK"`, make every JPA association lazy, and persist the one-use transfer marker in the same transaction as the merge.
  _Requirements: 1_
- [x] T012 [P] [US1] Implement `backend/src/main/java/com/bookworm/cart/session/GuestBasket.java` and `backend/src/main/java/com/bookworm/cart/session/GuestCartSessionStore.java` with only an opaque guest-basket UUID and a map of format UUID to positive `long` quantity; keep prices, member IDs, cart IDs, session ID strings, coupons, and points out of guest state, and serialize updates on the server session.
  _Requirements: 1_
- [x] T013 [US1] Implement `backend/src/main/java/com/bookworm/cart/service/CartService.java` with constructor injection to resolve the current owner from the session/principal, use the Catalog projection, combine identical format lines, reject unknown formats and invalid quantities without writes, validate increases against shared book stock without reserving/decrementing it, allow stock-stale line reductions/removals, derive the aggregate count, and map optimistic conflicts to the shared safe 409 response.
  _Requirements: 1_
- [x] T014 [US1] Implement the public transfer seam in `backend/src/main/java/com/bookworm/cart/service/CartTransferService.java` and invoke it from the successful-authentication path in `backend/src/main/java/com/bookworm/member/web/AuthenticationController.java`; commit the marker and merge atomically, and clear guest state only after the transaction succeeds.
  _Requirements: 1_
- [x] T015 [US1] Implement generated-contract-backed cart operations in `backend/src/main/java/com/bookworm/cart/web/CartController.java`; use `PUT` quantity as the desired final quantity (not an increment), return explicit response DTOs, and expose no JPA entities or client-authoritative owner, price, stock, balance, or total fields. *(At the T015 checkpoint, basket and coupon routes were implemented while the two points methods remained fail-closed until T032. All seven routes are now implemented. `spring.jackson.deserialization.accept-float-as-int: false` was added because `CartControllerTest` showed `{"quantity":1.5}` being truncated to 1.)*
  _Requirements: 1_
- [x] T016 [US1] Update `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java` to permit only the intended guest/member cart routes while preserving deny-by-default authorization, the existing session cookie, CSRF protection, and member-only coupon/points restrictions.
  _Requirements: 1_

**Checkpoint**: User Story 1 tests pass, including the actual custom sign-in/session-fixation transfer, two-owner isolation, invalid inputs, and optimistic conflict handling.

## Phase 4: User Story 2 — Understand what I would pay (Priority: P1)

**Goal**: Every cart review uses current format prices and returns an itemized, server-computed INR price preview with configured demo tax and delivery.

**Independent Test**: Use known format prices to verify subtotal, tax and delivery arithmetic, including a pure-pricing calculation with a trusted internal discount adjustment; verify the complete INR 470 HTTP journey after US3 adds coupon support. Also test quantity/live-price changes, half-up rounding, delivery boundaries, digital-only and empty baskets, tampered client fields, and unchanged stock.

### Tests for User Story 2

- [x] T017 [P] [US2] Add `backend/src/test/java/com/bookworm/cart/CartPricingServiceTest.java` assertions for `BigDecimal` calculations, tax rounded once per basket to whole INR using `HALF_UP`, nonnegative payable, and the INR 508 / INR 62 / INR 470 formula using a trusted internal discount input (never a client-supplied value).
  _Requirements: 2_
- [x] T018 [P] [US2] Add `backend/src/test/java/com/bookworm/cart/CartPricingIntegrationTest.java` cases for current format price/availability on each read, quantity changes, INR 498.99 / 499.00 / 499.01 physical-delivery boundaries, digital-only and empty carts, rejected client-supplied prices/totals, and no stock decrement. *(Executed and passed against PostgreSQL in T039.)*
  _Requirements: 2_

### Implementation for User Story 2

- [x] T019 [US2] Bind the configurable tax rate, physical delivery fee, and pre-benefit subtotal threshold in `backend/src/main/java/com/bookworm/cart/config/CartPricingProperties.java` and `backend/src/main/resources/application.yml`; retain the approved 12.2%, INR 40, and INR 499 demo defaults, use the specified `HALF_UP` rounding rule, and support INR only.
  _Requirements: 2_
- [x] T020 [US2] Implement `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java` with constructor injection and `BigDecimal` only; price current Catalog offers, calculate line totals and subtotal, accept only trusted internal benefit adjustments (never request fields), apply the configured pre-benefit tax and physical-delivery rules, return INR values at API currency scale, and reject negative payable.
  _Requirements: 2_
- [x] T021 [US2] Add `backend/src/main/java/com/bookworm/cart/web/CartResponseMapper.java` and integrate it with `backend/src/main/java/com/bookworm/cart/service/CartService.java` so every cart read/mutation returns the current itemized response and never stores or trusts a calculated total. *(`CartService` returns a `CartQuote` priced from current Catalog offers on every read and mutation; the mapper is a dependency-free contract mapper.)*
  _Requirements: 2_

**Checkpoint**: The US2 pricing core and current-price behavior pass. The complete INR 470 coupon journey is verified in US3; do not mark US2/AC1 or SC-003 fully verified before that integration passes.

## Phase 5: User Story 3 — Apply a coupon (Priority: P2)

**Goal**: A member can preview, replace, and clear one eligible coupon without redeeming it; invalid attempts leave the prior valid selection unchanged.

**Independent Test**: Apply and clear fixed and percentage offers, verify a 10% discount on INR 149.95 is INR 15.00, reject unknown/expired/redeemed/ineligible codes without changing an existing selection, and verify retries do not create redemptions.

### Tests for User Story 3

- [x] T022 [P] [US3] Add `backend/src/test/java/com/bookworm/cart/CouponApplicationServiceTest.java` cases for normalized unique codes, `FIXED`/`PERCENT` offers, the exact-one-fixed-amount-or-percentage rule, optional nonnegative minimum/maximum discount, percentage in `(0,100]`, inclusive `starts_at` and exclusive `ends_at` using `Clock`, half-up paise rounding, fixed discount capped at subtotal, unknown/expired/redeemed ineligibility, and preservation of the last valid selection. *(13 eligibility/model tests pass. Selection preservation is verified in `CartServiceTest`; database code uniqueness is asserted by `CartMigrationTest`, which passed in T039.)*
  _Requirements: 3_
- [x] T023 [P] [US3] Add `backend/src/test/java/com/bookworm/cart/CartCouponIntegrationTest.java` cases for member-only apply/replace/clear, guest rejection, preview without redemption insertion, repeated reads without multiplying savings, the end-to-end INR 508 / INR 62 / INR 470 example, and the configured failed-attempt limit returning safe 429 Problem Details. *(The PostgreSQL scenarios, including the INR 15.00 percentage example and stale selection, executed and passed in T039.)*
  _Requirements: 3_

### Implementation for User Story 3

- [x] T024 [US3] Implement `backend/src/main/java/com/bookworm/cart/model/CouponOffer.java`, `backend/src/main/java/com/bookworm/cart/model/CouponRedemption.java`, and their repositories under `backend/src/main/java/com/bookworm/cart/persistence/`; mirror the V5 database checks for `unique normalized code`, kinds `FIXED`/`PERCENT`, exactly one fixed INR amount or percentage, nonnegative bounds, percentage in `(0,100]`, and `UNIQUE (coupon_id, member_id)` for redemption. *(Repositories expose reads only; V5 is unchanged. Coupon constraint fixtures use canonical uppercase codes so code-case rejection cannot mask invalid-term checks. Migration/schema verification passed in T039.)*
  _Requirements: 3_
- [x] T025 [US3] Implement `backend/src/main/java/com/bookworm/cart/service/CouponApplicationService.java` to validate enabled offers, the `starts_at` inclusive / `ends_at` exclusive window, minimum subtotal, maximum discount, and prior redemption using injected `Clock`; cap fixed/percentage savings at merchandise subtotal and keep preview reads/writes from inserting a redemption row.
  _Requirements: 3_
- [x] T026 [US3] Integrate coupon set/replace/clear operations into `backend/src/main/java/com/bookworm/cart/service/CartService.java`, `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java`, and `backend/src/main/java/com/bookworm/cart/web/CartController.java`; apply at most one coupon to merchandise only, never exceed subtotal, and preserve the previous selection when a new one is invalid. *(User-approved US3/AC4: retain stale code with zero savings and `couponEligible: false`; omit the flag without a selection. Contract DTOs regenerated; coupon-clear 409 documents the planned optimistic conflict behavior.)*
  _Requirements: 3_
- [x] T027 [US3] Implement configurable per-member failed-coupon throttling in `backend/src/main/java/com/bookworm/cart/service/CouponAttemptRateLimiter.java` and `backend/src/main/java/com/bookworm/cart/config/CartPricingProperties.java`, retaining the approved default of five failures per 15-minute window and reusing the existing Caffeine pattern in `backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java`; return 429 Problem Details and never log raw coupon codes or session identifiers. *(Three `CouponAttemptRateLimiterTest` cases pass: member isolation/window expiry, successful or infrastructure-failed attempts release their reservation, and concurrent requests cannot exceed the budget. The HTTP slice verifies safe 429 plus `Retry-After`.)*
  _Requirements: 3_

**Checkpoint**: Coupon preview tests pass; the redemption table remains unchanged during cart reads and coupon selection.

## Phase 6: User Story 4 — Use available gift points (Priority: P3)

**Goal**: A member can preview and clear whole points against their own balance after coupon savings; cart activity never debits points.

**Independent Test**: With a zero balance and a positive test-fixture balance, verify valid selection/removal, rejection above balance or remaining payable without replacing the prior selection, INR 470 to INR 460 with ten points, and no balance debit.

### Tests for User Story 4

- [x] T028 [P] [US4] Add `backend/src/test/java/com/bookworm/cart/GiftPointsServiceTest.java` cases for `nonnegative BIGINT available points`, missing balance treated as zero, whole-point INR 1 conversion, selection bounded by both current balance and post-coupon payable, and rejected selection preserving the last valid value. *(Service and model tests added; run results below.)*
  _Requirements: 4_
- [x] T029 [P] [US4] Add `backend/src/test/java/com/bookworm/cart/CartPointsIntegrationTest.java` cases for member-only select/clear, guest rejection, 471 points rejected against INR 470, ten points changing INR 470 to INR 460, repeated reads, and no balance debit or coupon redemption. *(PostgreSQL-backed scenarios executed and passed in T039.)*
  _Requirements: 4_

### Implementation for User Story 4

- [x] T030 [US4] Implement `backend/src/main/java/com/bookworm/cart/model/GiftPointsBalance.java` with its optimistic `@Version` field and `backend/src/main/java/com/bookworm/cart/persistence/GiftPointsBalanceRepository.java`; enforce `nonnegative BIGINT available points` and initialize absent member balances to zero without adding a points-grant or earn operation. *(Read-only repository returns absent balances as zero; the existing V5 constraint remains authoritative. No grant or balance-write operation was introduced.)*
  _Requirements: 4_
- [x] T031 [US4] Implement member-owned point selection and clearing in `backend/src/main/java/com/bookworm/cart/service/GiftPointsService.java` and `backend/src/main/java/com/bookworm/cart/service/CartService.java`; accept only whole points, reject over-balance/over-payable selections without changing the prior selection, and never debit the balance. *(Service-level tests and PostgreSQL write/read acceptance scenarios pass in T039.)*
  _Requirements: 4_
- [x] T032 [US4] Integrate points into `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java`, `backend/src/main/java/com/bookworm/cart/web/CartController.java`, and `backend/src/main/java/com/bookworm/cart/web/CartResponseMapper.java`; apply INR 1 per point after coupon savings, expose only the current member's balance, and verify the combined coupon/points result without consuming either benefit. *(Reused the existing pricing benefit arithmetic; member quotes assess staleness and apply zero points when ineligible. Service, WebMvc binding/delegation/auth/CSRF, contract, security, and PostgreSQL acceptance checks pass in T039.)*
  _Requirements: 4_

**Checkpoint**: All four user stories pass their independent tests; previews remain non-consuming.

## Phase 7: Polish and Cross-Cutting Verification

- [x] T033 Run the focused backend verification from `backend/`: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test`; record actual totals and failures in `specs/004-cart-pricing/tasks.md` and correct only F-004 failures. *(Initial pre-recovery attempt: BUILD FAILURE with 72 tests reported, 0 assertion failures, 7 errors, and 0 skipped. The errors were class-initialization failures from `ContainerRuntimeGuard` because no container runtime was reachable. The rerun and final result are recorded under T039.)*
- [x] T034 Run the full backend regression from `backend/` with `.\mvnw.cmd -B -ntp -o clean verify`; record actual results in `specs/004-cart-pricing/tasks.md` and compare existing catalogue/member regressions with the baseline in `specs/004-cart-pricing/research.md`. *(Initial pre-recovery attempt: BUILD FAILURE at Surefire, with 369 tests reported, 0 failures, 28 errors, and 0 skipped. Container initialization prevented catalogue/member integration scenarios from running; the post-recovery rerun is tracked by T040.)*
- [x] T035 Update `specs/004-cart-pricing/quickstart.md` with the implemented test selectors, runnable commands, expected outputs, and actual verification evidence; keep unrun manual/browser scenarios clearly marked as not run. *(Records the T039 focused PostgreSQL pass, the complete T040 `clean verify` success, historical blocked retries, baseline comparison, and the unrun manual API journey.)*
- [x] T036 After the F-004 implementation is reviewed and accepted through the architecture-diagrams workflow in `.specify/templates/architecture-diagrams/workflow.md`, update only the affected current-state Draw.io views and index under `docs/architecture/solution/current/`; do not edit diagrams before that approval checkpoint. *(Completed the approved Stage 1–3 current-state updates; the user accepted the final Stage 3 security viewpoint and architecture-on-a-page on 2026-12-05. Evidence and scope are recorded in `docs/architecture/solution/current/index.md`. This acceptance does not claim database-backed behavior passed.)*
- [x] T037 Run `graphify update .` from the repository root after code changes and verify the local AST graph at `graphify-out/graph.json` is refreshed without external extraction or cloud publishing. *(Initial update: 3,284 nodes, 9,181 edges, 209 communities. Refreshed again on 2026-12-05 after the migration-test fixture correction: 3,285 nodes, 9,181 edges, 205 communities. No external extraction/cloud publishing; six SQL files were skipped because the optional `tree_sitter_sql` dependency is unavailable.)*
- [x] T038 Complete the verification table below with actual results and evidence paths in `specs/004-cart-pricing/tasks.md`; do not mark any criterion verified based only on task completion or a passing structural check. *(The table records actual focused PostgreSQL outcomes for each F-004 acceptance criterion and the successful full backend regression, including current catalogue/member results compared with baseline.)*

## Phase 8: Convergence

- [x] T039 Rerun the focused F-004 PostgreSQL/Testcontainers verification from `backend/`; record actual results and resolve any failing F-004 assertions per SC-001–SC-004 and the plan's PostgreSQL verification decision. *(2026-12-05: after the user-approved Podman API-forwarding restart and test-fixture corrections, BUILD SUCCESS; 103 tests, 0 failures, 0 errors, 0 skipped. Both migration scenarios and all focused F-004 PostgreSQL scenarios ran. See the latest focused verification above and the per-criterion table.)*
- [x] T040 After T039 passes, rerun `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`; record the full result and compare current catalogue/member regression behavior with the pre-F-004 baseline per SC-005 and FR-009. *(2026-12-05: after confirming and starting the stopped Podman machine, `podman info` succeeded and Docker API `/_ping` returned 200 OK. With process-local heap limits, `clean verify` returned BUILD SUCCESS; exit 0; 439 tests, 0 failures, 0 errors, 0 skipped. Current CatalogueBookDetailIntegrationTest 4/4, MemberSessionIntegrationTest 6/6 and ContractValidityTest 5/5 match the 15-test pre-F-004 baseline. The manual API journey remains not run. Full command and prior failed attempts are recorded in `quickstart.md`.)*
