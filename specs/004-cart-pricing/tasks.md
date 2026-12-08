# Tasks: Cart & Pricing (F-004)

**Input**: Approved design documents in `specs/004-cart-pricing/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/cart.openapi.yaml`, `quickstart.md`

**Tests**: Focused automated tests are included because the approved specification and plan require independent verification of each journey, security/ownership, PostgreSQL migrations, and API conformance. Write the story tests before implementation and verify that they fail for the missing behavior.

**Organization**: Tasks are grouped by user story. P1 stories are implemented first; the coupon and points stories build on the shared cart and pricing behavior.

## Format

- **[P]**: Can run in parallel with another task in the phase without editing the same files or depending on incomplete work.
- **[US1]–[US4]**: User-story traceability labels from `spec.md`.
- Every task names the source, test, or generated-artifact path it changes or validates.

## Phase 1: Setup

**Purpose**: Make the reviewed feature contract the canonical API contract before generating server types or writing controllers.

- [X] T001 Extend `api/openapi.yaml` with the reviewed F-004 cart paths, request/response schemas, guest/member access, member-only benefits, CSRF requirements, and shared Problem Details/correlation responses from `specs/004-cart-pricing/contracts/cart.openapi.yaml`; update the public-operation allowlists in `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` and `backend/src/test/java/com/bookworm/contract/ContractConformanceSliceTest.java`.
- [X] T002 Run `.\mvnw.cmd -B -ntp -o generate-sources` from `backend/`; verify the generated cart interfaces and DTOs appear under `backend/target/generated-sources/openapi/`. Run contract validity and conformance tests after the route handlers are implemented in T033.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Add the database and module boundaries that all user stories depend on.

- [X] T003 [P] Add PostgreSQL 18 Testcontainers migration coverage (no H2) in `backend/src/test/java/com/bookworm/cart/CartMigrationTest.java` for a clean install and upgrade from V4, including `delivery_class`, cart/line/transfer tables, coupon/redemption tables, points balance constraints, and rejection of invalid coupon rows by database CHECK constraints; reconcile the V1–V4 assertions in the existing migration tests.
- [X] T004 [P] Extend `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to assert that Cart may depend on Catalog and Member may depend on Cart, with no cross-module repository/entity access.
- [X] T005 Add additive `backend/src/main/resources/db/migration/V5__cart_pricing.sql` without editing V1–V4; enforce `"(cart_id, book_format_id) unique; positive BIGINT desired quantity"`, `"unique member_id FK"`, `"nonnegative BIGINT points_selected"`, `"(coupon_id, member_id) unique"`, `"nonnegative BIGINT available points"`, and optimistic `version` columns. Add PostgreSQL CHECK constraints for coupon kind, exactly one fixed amount or percentage, nonnegative amount/minimum/maximum values, and percentage in `(0,100]`; index foreign keys, cascade the cart-to-line FK, restrict book-format deletion, and constrain `delivery_class` to `PHYSICAL`/`DIGITAL`, default existing formats to `PHYSICAL`, and classify seeded `EBOOK` as `DIGITAL`. Keep V1–V4 unchanged.
- [X] T006 Declare the closed Cart module and only the planned edges in `backend/src/main/java/com/bookworm/cart/package-info.java` and `backend/src/main/java/com/bookworm/member/package-info.java`; satisfy the module-boundary assertions in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java`.

**Checkpoint**: The root contract generates successfully, V5 is additive and PostgreSQL-tested, and the Cart/Catalog/Member module edges are explicit.

---

## Phase 3: User Story 1 — Build and edit my basket (Priority: P1)

**Goal**: Guests and members can privately read and edit their basket; sign-in merges guest selections once without losing or leaking them.

**Independent Test**: Exercise guest and member add/set/remove/read flows with two isolated sessions/accounts, shared book stock across formats, and the real sign-in/session-fixation path. Verify returned quantity counts, no cross-owner access, no stock reservation, and one-time merge.

### Tests for User Story 1

- [X] T007 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartServiceTest.java` cases for repeated same-format additions, set/remove semantics, aggregate quantity count, unknown formats, non-whole/nonpositive quantities, multi-format shared-stock checks, over-stock rejection without partial writes, and reductions/removals of stale lines. *(Non-whole quantities are rejected during JSON binding before the service is called, so that case is asserted in `CartControllerTest`; `CartServiceTest` covers nonpositive quantities.)*
- [X] T008 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartControllerIntegrationTest.java` cases for guest/member CRUD, CSRF on mutations, current-owner isolation, session expiry, a zero-valued empty-cart response, and concurrent member updates returning a safe 409 without a lost update.
- [X] T009 [P] [US1] Add `backend/src/test/java/com/bookworm/cart/CartSessionMergeIntegrationTest.java` cases that sign in through the existing `AuthenticationController` and `SessionAuthenticationStrategy`; verify failed authentication does not transfer, same-format lines merge once, over-stock quantities remain flagged, retries do not duplicate, transfer tokens cannot be replayed for another member, and sign-out does not expose the member cart to a guest.

### Implementation for User Story 1

- [X] T010 [P] [US1] Add `backend/src/main/java/com/bookworm/catalog/book/DeliveryClass.java`, persist the constrained `PHYSICAL`/`DIGITAL` value in `backend/src/main/java/com/bookworm/catalog/book/BookFormat.java`, and expose a narrow Catalog-owned price/availability/delivery projection in `backend/src/main/java/com/bookworm/catalog/book/CartOfferData.java` and `backend/src/main/java/com/bookworm/catalog/book/CartOfferReadService.java`; leave public catalogue responses unchanged.
- [X] T011 [P] [US1] Implement `backend/src/main/java/com/bookworm/cart/model/MemberCart.java` with an optimistic `@Version` field, `backend/src/main/java/com/bookworm/cart/model/CartLine.java`, `backend/src/main/java/com/bookworm/cart/model/GuestCartTransfer.java`, and their repositories under `backend/src/main/java/com/bookworm/cart/persistence/`; enforce the data-model constraints `"(cart_id, book_format_id) unique; positive BIGINT desired quantity"`, `"unique member_id FK"`, make every JPA association lazy, and persist the one-use transfer marker in the same transaction as the merge.
- [X] T012 [P] [US1] Implement `backend/src/main/java/com/bookworm/cart/session/GuestBasket.java` and `backend/src/main/java/com/bookworm/cart/session/GuestCartSessionStore.java` with only an opaque guest-basket UUID and a map of format UUID to positive `long` quantity; keep prices, member IDs, cart IDs, session ID strings, coupons, and points out of guest state, and serialize updates on the server session.
- [X] T013 [US1] Implement `backend/src/main/java/com/bookworm/cart/service/CartService.java` with constructor injection to resolve the current owner from the session/principal, use the Catalog projection, combine identical format lines, reject unknown formats and invalid quantities without writes, validate increases against shared book stock without reserving/decrementing it, allow stock-stale line reductions/removals, derive the aggregate count, and map optimistic conflicts to the shared safe 409 response.
- [X] T014 [US1] Implement the public transfer seam in `backend/src/main/java/com/bookworm/cart/service/CartTransferService.java` and invoke it from the successful-authentication path in `backend/src/main/java/com/bookworm/member/web/AuthenticationController.java`; commit the marker and merge atomically, and clear guest state only after the transaction succeeds.
- [X] T015 [US1] Implement generated-contract-backed cart operations in `backend/src/main/java/com/bookworm/cart/web/CartController.java`; use `PUT` quantity as the desired final quantity (not an increment), return explicit response DTOs, and expose no JPA entities or client-authoritative owner, price, stock, balance, or total fields. *(At the T015 checkpoint, basket and coupon routes were implemented while the two points methods remained fail-closed until T032. All seven routes are now implemented. `spring.jackson.deserialization.accept-float-as-int: false` was added because `CartControllerTest` showed `{"quantity":1.5}` being truncated to 1.)*
- [X] T016 [US1] Update `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java` to permit only the intended guest/member cart routes while preserving deny-by-default authorization, the existing session cookie, CSRF protection, and member-only coupon/points restrictions.

**Checkpoint**: User Story 1 tests pass, including the actual custom sign-in/session-fixation transfer, two-owner isolation, invalid inputs, and optimistic conflict handling.

---

## Phase 4: User Story 2 — Understand what I would pay (Priority: P1)

**Goal**: Every cart review uses current format prices and returns an itemized, server-computed INR price preview with configured demo tax and delivery.

**Independent Test**: Use known format prices to verify subtotal, tax and delivery arithmetic, including a pure-pricing calculation with a trusted internal discount adjustment; verify the complete INR 470 HTTP journey after US3 adds coupon support. Also test quantity/live-price changes, half-up rounding, delivery boundaries, digital-only and empty baskets, tampered client fields, and unchanged stock.

### Tests for User Story 2

- [X] T017 [P] [US2] Add `backend/src/test/java/com/bookworm/cart/CartPricingServiceTest.java` assertions for `BigDecimal` calculations, tax rounded once per basket to whole INR using `HALF_UP`, nonnegative payable, and the INR 508 / INR 62 / INR 470 formula using a trusted internal discount input (never a client-supplied value).
- [X] T018 [P] [US2] Add `backend/src/test/java/com/bookworm/cart/CartPricingIntegrationTest.java` cases for current format price/availability on each read, quantity changes, INR 498.99 / 499.00 / 499.01 physical-delivery boundaries, digital-only and empty carts, rejected client-supplied prices/totals, and no stock decrement. *(Executed and passed against PostgreSQL in T039.)*

### Implementation for User Story 2

- [X] T019 [US2] Bind the configurable tax rate, physical delivery fee, and pre-benefit subtotal threshold in `backend/src/main/java/com/bookworm/cart/config/CartPricingProperties.java` and `backend/src/main/resources/application.yml`; retain the approved 12.2%, INR 40, and INR 499 demo defaults, use the specified `HALF_UP` rounding rule, and support INR only.
- [X] T020 [US2] Implement `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java` with constructor injection and `BigDecimal` only; price current Catalog offers, calculate line totals and subtotal, accept only trusted internal benefit adjustments (never request fields), apply the configured pre-benefit tax and physical-delivery rules, return INR values at API currency scale, and reject negative payable.
- [X] T021 [US2] Add `backend/src/main/java/com/bookworm/cart/web/CartResponseMapper.java` and integrate it with `backend/src/main/java/com/bookworm/cart/service/CartService.java` so every cart read/mutation returns the current itemized response and never stores or trusts a calculated total. *(`CartService` returns a `CartQuote` priced from current Catalog offers on every read and mutation; the mapper is a dependency-free contract mapper.)*

**Checkpoint**: The US2 pricing core and current-price behavior pass. The complete INR 470 coupon journey is verified in US3; do not mark US2/AC1 or SC-003 fully verified before that integration passes.

---

## Phase 5: User Story 3 — Apply a coupon (Priority: P2)

**Goal**: A member can preview, replace, and clear one eligible coupon without redeeming it; invalid attempts leave the prior valid selection unchanged.

**Independent Test**: Apply and clear fixed and percentage offers, verify a 10% discount on INR 149.95 is INR 15.00, reject unknown/expired/redeemed/ineligible codes without changing an existing selection, and verify retries do not create redemptions.

### Tests for User Story 3

- [X] T022 [P] [US3] Add `backend/src/test/java/com/bookworm/cart/CouponApplicationServiceTest.java` cases for normalized unique codes, `FIXED`/`PERCENT` offers, the exact-one-fixed-amount-or-percentage rule, optional nonnegative minimum/maximum discount, percentage in `(0,100]`, inclusive `starts_at` and exclusive `ends_at` using `Clock`, half-up paise rounding, fixed discount capped at subtotal, unknown/expired/redeemed ineligibility, and preservation of the last valid selection. *(13 eligibility/model tests pass. Selection preservation is verified in `CartServiceTest`; database code uniqueness is asserted by `CartMigrationTest`, which passed in T039.)*
- [X] T023 [P] [US3] Add `backend/src/test/java/com/bookworm/cart/CartCouponIntegrationTest.java` cases for member-only apply/replace/clear, guest rejection, preview without redemption insertion, repeated reads without multiplying savings, the end-to-end INR 508 / INR 62 / INR 470 example, and the configured failed-attempt limit returning safe 429 Problem Details. *(The PostgreSQL scenarios, including the INR 15.00 percentage example and stale selection, executed and passed in T039.)*

### Implementation for User Story 3

- [X] T024 [US3] Implement `backend/src/main/java/com/bookworm/cart/model/CouponOffer.java`, `backend/src/main/java/com/bookworm/cart/model/CouponRedemption.java`, and their repositories under `backend/src/main/java/com/bookworm/cart/persistence/`; mirror the V5 database checks for `unique normalized code`, kinds `FIXED`/`PERCENT`, exactly one fixed INR amount or percentage, nonnegative bounds, percentage in `(0,100]`, and `UNIQUE (coupon_id, member_id)` for redemption. *(Repositories expose reads only; V5 is unchanged. Coupon constraint fixtures use canonical uppercase codes so code-case rejection cannot mask invalid-term checks. Migration/schema verification passed in T039.)*
- [X] T025 [US3] Implement `backend/src/main/java/com/bookworm/cart/service/CouponApplicationService.java` to validate enabled offers, the `starts_at` inclusive / `ends_at` exclusive window, minimum subtotal, maximum discount, and prior redemption using injected `Clock`; cap fixed/percentage savings at merchandise subtotal and keep preview reads/writes from inserting a redemption row.
- [X] T026 [US3] Integrate coupon set/replace/clear operations into `backend/src/main/java/com/bookworm/cart/service/CartService.java`, `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java`, and `backend/src/main/java/com/bookworm/cart/web/CartController.java`; apply at most one coupon to merchandise only, never exceed subtotal, and preserve the previous selection when a new one is invalid. *(User-approved US3/AC4: retain stale code with zero savings and `couponEligible: false`; omit the flag without a selection. Contract DTOs regenerated; coupon-clear 409 documents the planned optimistic conflict behavior.)*
- [X] T027 [US3] Implement configurable per-member failed-coupon throttling in `backend/src/main/java/com/bookworm/cart/service/CouponAttemptRateLimiter.java` and `backend/src/main/java/com/bookworm/cart/config/CartPricingProperties.java`, retaining the approved default of five failures per 15-minute window and reusing the existing Caffeine pattern in `backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java`; return 429 Problem Details and never log raw coupon codes or session identifiers. *(Three `CouponAttemptRateLimiterTest` cases pass: member isolation/window expiry, successful or infrastructure-failed attempts release their reservation, and concurrent requests cannot exceed the budget. The HTTP slice verifies safe 429 plus `Retry-After`.)*

**Checkpoint**: Coupon preview tests pass; the redemption table remains unchanged during cart reads and coupon selection.

**Current checkpoint status (2026-12-05)**: Unit/WebMvc checks and PostgreSQL non-redemption/HTTP acceptance verification passed in T039.

---

## Phase 6: User Story 4 — Use available gift points (Priority: P3)

**Goal**: A member can preview and clear whole points against their own balance after coupon savings; cart activity never debits points.

**Independent Test**: With a zero balance and a positive test-fixture balance, verify valid selection/removal, rejection above balance or remaining payable without replacing the prior selection, INR 470 to INR 460 with ten points, and no balance debit.

### Tests for User Story 4

- [X] T028 [P] [US4] Add `backend/src/test/java/com/bookworm/cart/GiftPointsServiceTest.java` cases for `nonnegative BIGINT available points`, missing balance treated as zero, whole-point INR 1 conversion, selection bounded by both current balance and post-coupon payable, and rejected selection preserving the last valid value. *(Service and model tests added; run results below.)*
- [X] T029 [P] [US4] Add `backend/src/test/java/com/bookworm/cart/CartPointsIntegrationTest.java` cases for member-only select/clear, guest rejection, 471 points rejected against INR 470, ten points changing INR 470 to INR 460, repeated reads, and no balance debit or coupon redemption. *(PostgreSQL-backed scenarios executed and passed in T039.)*

### Implementation for User Story 4

- [X] T030 [US4] Implement `backend/src/main/java/com/bookworm/cart/model/GiftPointsBalance.java` with its optimistic `@Version` field and `backend/src/main/java/com/bookworm/cart/persistence/GiftPointsBalanceRepository.java`; enforce `nonnegative BIGINT available points` and initialize absent member balances to zero without adding a points-grant or earn operation. *(Read-only repository returns absent balances as zero; the existing V5 constraint remains authoritative. No grant or balance-write operation was introduced.)*
- [X] T031 [US4] Implement member-owned point selection and clearing in `backend/src/main/java/com/bookworm/cart/service/GiftPointsService.java` and `backend/src/main/java/com/bookworm/cart/service/CartService.java`; accept only whole points, reject over-balance/over-payable selections without changing the prior selection, and never debit the balance. *(Service-level tests and PostgreSQL write/read acceptance scenarios pass in T039.)*
- [X] T032 [US4] Integrate points into `backend/src/main/java/com/bookworm/cart/service/CartPricingService.java`, `backend/src/main/java/com/bookworm/cart/web/CartController.java`, and `backend/src/main/java/com/bookworm/cart/web/CartResponseMapper.java`; apply INR 1 per point after coupon savings, expose only the current member's balance, and verify the combined coupon/points result without consuming either benefit. *(Reused the existing pricing benefit arithmetic; member quotes assess staleness and apply zero points when ineligible. Service, WebMvc binding/delegation/auth/CSRF, contract, security, and PostgreSQL acceptance checks pass in T039.)*

**Checkpoint**: All four user stories pass their independent tests; previews remain non-consuming.

**Historical US4 verification note (2026-12-04; before T039)**: The focused unit, WebMvc-slice, contract, module-boundary, and security command recorded in [quickstart.md](./quickstart.md#us4-unit-and-service-checks) passed 77 tests (0 failures, errors, or skips), including points-route binding/authentication/CSRF and the negative-balance assertion. At that time, `CartPointsIntegrationTest` stopped at `ContainerRuntimeGuard` before any scenario because Testcontainers could not connect to Docker/Podman. The PostgreSQL-backed scenarios subsequently passed in T039.

---

## Phase 7: Polish and Cross-Cutting Verification

**Purpose**: Confirm regression, preserve implementation evidence, and update the accepted shared architecture baseline only after its review checkpoint.

- [X] T033 Run the focused backend verification from `backend/`: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test`; record actual totals and failures in `specs/004-cart-pricing/tasks.md` and correct only F-004 failures. *(Initial pre-recovery attempt: BUILD FAILURE with 72 tests reported, 0 assertion failures, 7 errors, and 0 skipped. The errors were class-initialization failures from `ContainerRuntimeGuard` because no container runtime was reachable. The rerun and final result are recorded under T039.)*
- [X] T034 Run the full backend regression from `backend/` with `.\mvnw.cmd -B -ntp -o clean verify`; record actual results in `specs/004-cart-pricing/tasks.md` and compare existing catalogue/member regressions with the baseline in `specs/004-cart-pricing/research.md`. *(Initial pre-recovery attempt: BUILD FAILURE at Surefire, with 369 tests reported, 0 failures, 28 errors, and 0 skipped. Container initialization prevented catalogue/member integration scenarios from running; the post-recovery rerun is tracked by T040.)*
- [X] T035 Update `specs/004-cart-pricing/quickstart.md` with the implemented test selectors, runnable commands, expected outputs, and actual verification evidence; keep unrun manual/browser scenarios clearly marked as not run. *(Records the T039 focused PostgreSQL pass, the complete T040 `clean verify` success, historical blocked retries, baseline comparison, and the unrun manual API journey.)*
- [X] T036 After the F-004 implementation is reviewed and accepted through the architecture-diagrams workflow in `.specify/templates/architecture-diagrams/workflow.md`, update only the affected current-state Draw.io views and index under `docs/architecture/solution/current/`; do not edit diagrams before that approval checkpoint. *(Completed the approved Stage 1–3 current-state updates; the user accepted the final Stage 3 security viewpoint and architecture-on-a-page on 2026-12-05. Evidence and scope are recorded in `docs/architecture/solution/current/index.md`. This acceptance does not claim database-backed behavior passed.)*
- [X] T037 Run `graphify update .` from the repository root after code changes and verify the local AST graph at `graphify-out/graph.json` is refreshed without external extraction or cloud publishing. *(Initial update: 3,284 nodes, 9,181 edges, 209 communities. Refreshed again on 2026-12-05 after the migration-test fixture correction: 3,285 nodes, 9,181 edges, 205 communities. No external extraction/cloud publishing; six SQL files were skipped because the optional `tree_sitter_sql` dependency is unavailable.)*
- [X] T038 Complete the verification table below with actual results and evidence paths in `specs/004-cart-pricing/tasks.md`; do not mark any criterion verified based only on task completion or a passing structural check. *(The table records actual focused PostgreSQL outcomes for each F-004 acceptance criterion and the successful full backend regression, including current catalogue/member results compared with baseline.)*

---

## Dependencies and Execution Order

### Phase dependencies

- **Setup (Phase 1)**: T001 precedes T002; the canonical OpenAPI contract must be updated before generation or controller implementation.
- **Foundational (Phase 2)**: T003/T004 test work may proceed in parallel; T005/T006 implement the V5 migration and module boundaries; all user stories depend on this phase.
- **US1 (Phase 3)**: Depends on Setup and Foundational. Catalog projection, cart persistence, and guest-session storage can be implemented in parallel after the tests are written; cart service, sign-in transfer, controller, and security follow their required inputs.
- **US2 (Phase 4)**: Depends on US1 cart read/response behavior and live Catalog projection.
- **US3 (Phase 5)**: Depends on US1 member cart ownership and US2 pricing calculations.
- **US4 (Phase 6)**: Depends on US1 member ownership and US2/US3 calculation order (points apply after coupon).
- **Polish (Phase 7)**: Depends on all four stories. Focused and full regression must pass before final documentation/evidence handoff; diagram updates require their separate workflow approval.

### User-story dependency graph

```text
Setup -> Foundational -> US1 -> US2 -> US3 -> US4 -> Polish
```

Stories are intentionally sequential: the cart API response is shared, pricing consumes the cart aggregate, coupon savings feed pricing, and points apply after coupon savings. Parallelism is within independent test files, the US1 Catalog projection/cart entities/session store, and documentation/graph refresh after their prerequisites.

### Parallel execution examples

- After T001, T003 and T004 can be authored in parallel because they target separate migration-test and architecture-test files.
- After US1 tests T007–T009 are in place, T010, T011, and T012 can be implemented in parallel because Catalog projection, persistent cart model, and guest-session state use separate files.
- Within each story, independent unit and integration test files marked `[P]` can be authored in parallel; implementation starts only after the corresponding tests fail for the missing behavior.

## Implementation Strategy

### MVP

Deliver **US1 + US2 + the required US3 coupon slice** as the first spec-complete increment: both US1 and US2 are P1, and US2/AC1 requires an eligible coupon to produce INR 470. US1 establishes private, persistent/editable baskets; US2 prices them; US3 supplies the coupon used by the required example. Do not claim the P1 acceptance set or deploy the incomplete interim state before the end-to-end example passes.

### Incremental delivery

1. Complete Setup and Foundational phases.
2. Implement and independently test US1, then the US2 pricing core; defer the full P1 acceptance claim until the required US3 coupon example passes.
3. Add US3 coupon preview and test that it does not redeem or stack offers.
4. Add US4 points preview and test that it does not debit balances.
5. Run focused and full regressions; complete architecture, quickstart, and verification evidence after their approval gates.

## Verification Table

### Latest focused PostgreSQL verification (2026-12-05)

After the user-approved Podman machine restart restored Windows API forwarding, the focused F-004 selector passed against PostgreSQL:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD SUCCESS; 103 tests, 0 failures, 0 errors, 0 skipped**. This includes the PostgreSQL-backed cart, coupon, points, merge, migration, and contract-conformance tests. T039 is complete; full `clean verify` also passed under T040 below.

Full-regression verification (2026-12-05, finished `10:57:58Z`): `.\mvnw.cmd -B -ntp -o clean verify`, with process-local `JAVA_TOOL_OPTIONS='-Xms64m -Xmx1g'` and `MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'`, returned **BUILD SUCCESS; exit 0; 439 tests, 0 failures, 0 errors, 0 skipped**. All 69 Surefire XML reports confirm the totals. Catalogue detail, member session, and contract validity regressions passed 4/4, 6/6, and 5/5 respectively, matching the 15-test pre-F-004 baseline. See the [full result and prior attempts](./quickstart.md#successful-full-regression-verification-t040-2026-12-05).

The earlier `10:48:44Z` failed retry and other runtime-resource attempts are retained as history in quickstart. Surefire reports are overwritten by clean reruns; T039's focused PostgreSQL evidence remains separately recorded.

Earlier unit and WebMvc-only verification from `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartPricingServiceTest,CartResponseMapperTest,CartControllerTest,ModuleBoundaryTest,SecurityDenyByDefaultTest,ContractValidityTest,ContractConformanceSliceTest" test
```

Result: **BUILD SUCCESS, 65 tests, 0 failures, 0 errors** (`CartControllerTest` 10, `CartServiceTest` 9, `CartPricingServiceTest` 4, `CartResponseMapperTest` 1, `ModuleBoundaryTest` 4, `SecurityDenyByDefaultTest` 23, `ContractConformanceSliceTest` 9, `ContractValidityTest` 5). The first run failed in one case: `CartControllerTest` showed that `{"quantity":1.5}` was truncated to 1 and passed to the service. After `accept-float-as-int: false` was added, it returns `400 MALFORMED_REQUEST`. These are unit and WebMvc-slice tests only.

The initial PostgreSQL-backed attempt, before API recovery, did not execute:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartPricingIntegrationTest,CartControllerIntegrationTest" test
```

Result: **BUILD FAILURE, 2 errors before any test ran**. `ContainerRuntimeGuard` reported `No container runtime is reachable`. Testcontainers failed with `faccessat /usr/share/containers/seccomp.json: input/output error`, and `podman machine list` failed with `getpwnam(root) failed`. This was resolved by the approved Podman API-forwarding restart; the later T039 focused selector passed.

### US3 implementation verification (2026-12-04)

Before coupon changes, the existing service/controller/pricing/mapper baseline passed **24 tests**:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartPricingServiceTest,CartResponseMapperTest" test
```

The new coupon tests were authored first. The first run failed compilation because coupon models/services/limiter did not exist. During integration, the test fixtures were corrected to use the existing `AUTHENTICATION_REQUIRED` code, supply the session cookie required by OpenAPI validation, and match the authenticated MockMvc session rather than a null session. No contract validation was disabled.

Final focused command:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartServiceTest,CartPricingServiceTest,CartResponseMapperTest,CartControllerTest,ContractValidityTest,ContractConformanceSliceTest,ModuleBoundaryTest,SecurityDenyByDefaultTest" test
```

Result: **BUILD SUCCESS; 87 tests, 0 failures, 0 errors, 0 skipped**. Counts: coupon eligibility/model 13, limiter 3, cart service 12, pricing 4, mapper 1, controller slice 13, contract validity 5, contract conformance slice 9, module boundaries 4, security 23. The final controller slice also verifies both coupon mutations reject guests and missing CSRF before calling the service.

Pre-recovery PostgreSQL retry:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartCouponIntegrationTest,CartMigrationTest" test
```

Result: **BUILD FAILURE; 2 class-initialization errors, no scenario executed**. `ContainerRuntimeGuard` reported `No container runtime is reachable`; Testcontainers could not find a valid Docker environment. A read-only `podman machine list` check also failed with `getpwnam(root) failed 5`. No machine restart, shared-container changes, H2 substitution, or guard bypass was attempted.

Historical pre-recovery note: `git diff --check` passed, `graphify update .` refreshed the local AST graph, and `.specify/extensions.yml` had no implementation hooks. At that time T033/T034's database-backed verification was blocked; T039/T040 have since passed. The manual/browser journey remains unrun.

| Acceptance criterion | Task IDs | Test assertion / procedure | Actual result | Evidence |
|---|---|---|---|---|
| US1 / AC1: add formats, combine repeated lines, count quantities | T007, T008 | `CartServiceTest` and `CartControllerIntegrationTest`: two lines, count three, repeated format combines | Service and PostgreSQL controller integration assertions pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartControllerIntegrationTest.txt` |
| US1 / AC2: set/remove and empty cart | T007, T008, T015 | `CartServiceTest`: desired-final quantity, idempotent removal, and guest read/remove without a session; `CartControllerTest`: a guest read returns a contract-valid zero cart without creating a session; `CartControllerIntegrationTest`: count decreases after set/remove | Service, WebMvc-slice, and PostgreSQL controller integration assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartControllerIntegrationTest.txt` |
| US1 / AC3: one-time guest/member merge, retain over-stock quantity | T009 | `CartSessionMergeIntegrationTest`: same format totals four, flagged, retry remains four | PostgreSQL merge and replay scenario passes in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartSessionMergeIntegrationTest.txt` |
| US1 / AC4: isolation and guest expiry | T008, T009 | Separate sessions/accounts cannot read or change another cart; expired session has no old guest basket | PostgreSQL isolation and guest-session scenarios pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartSessionMergeIntegrationTest.txt` |
| US2 / AC1: INR 470 example | T017, T018, T022, T023, T026 | Pure formula and real Cart/Coupon/Pricing services over repository stubs produce 508 / 62 / 0 / 100 / 470; PostgreSQL HTTP journey uses real member sign-in | Service and PostgreSQL HTTP journey pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| US2 / AC2: current format price and client tampering | T015, T018, T021 | `CartServiceTest`: each read uses current Catalog prices (2 × 254 → 508 / 62 / 0 / 570); `CartControllerTest`: price, total, owner, and stock fields and non-whole quantities return 400 and never reach the service; `CartPricingIntegrationTest`: a JDBC price change appears on the next read, and tampered price/tax/total/balance fields leave the cart unchanged | Service, WebMvc-slice, and PostgreSQL pricing/tampering assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartPricingIntegrationTest.txt` |
| US2 / AC3: stale availability is advisory | T007, T018 | `CartServiceTest`: a line over current stock is flagged unavailable; `CartPricingIntegrationTest`: stock change flags the next read, exact stock is not exposed, and reads and writes leave stock unchanged | Service and PostgreSQL stale-stock assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartPricingIntegrationTest.txt` |
| US2 / AC4: delivery boundaries and digital-only | T017, T018 | Assert 498.99/499.00/499.01 physical fees are 40/40/0; digital-only fee is 0 | Pricing unit and PostgreSQL integration suites pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartPricingServiceTest.txt`; `com.bookworm.cart.CartPricingIntegrationTest.txt` |
| US3 / AC1: coupon preview, remove and repeat read | T022, T023, T026 | `CartServiceTest`: savings appears/restores once; `CartCouponIntegrationTest`: no redemption row is created | Service and PostgreSQL preview/non-redemption assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| US3 / AC2: invalid/expired/redeemed coupon preserves valid selection | T022, T023, T026 | Eligibility rejects unknown/disabled/future/expired/redeemed codes; cart-level invalid replacement keeps the prior code and discount | Unit/service and PostgreSQL persistence/eligibility assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CouponApplicationServiceTest.txt`; `com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| US3 / AC3: percentage rounding and replacement | T022, T023, T026 | 10% of INR 149.95 is INR 15.00; another code replaces rather than stacks; configured cap and minimum apply | Unit/service and PostgreSQL coupon assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CouponApplicationServiceTest.txt`; `com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| US3 / AC4: stale coupon explicitly flagged, basket remains editable | T022, T023, T026 | Expired/minimum-stale selection retains code with zero savings; `couponEligible` is false; removal leaves zero payable; flag omitted after clear | Eligibility/service and PostgreSQL HTTP assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CouponApplicationServiceTest.txt`; `com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| FR-007 abuse control: failed-attempt throttling | T023, T027 | Five failures allowed, next denied; other member unaffected; reset at 900 seconds; concurrent reservations bounded; HTTP 429 includes Retry-After | Limiter, HTTP-slice, and PostgreSQL integration assertions pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CouponAttemptRateLimiterTest.txt`; `com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt` |
| FR-007 member-only and CSRF boundary | T023, T026 | Guest PUT/DELETE and authenticated mutations missing the CSRF header are rejected before the service is called | WebMvc-slice and PostgreSQL guest/member CSRF scenarios pass; anonymous denial follows the configured 401 policy | `backend/target/surefire-reports/com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartControllerIntegrationTest.txt` |
| US4 / AC1: select/remove valid points | T028, T029, T031, T032 | `CartServiceTest`: ten points after coupon produce INR 460; `CartControllerTest`: set/clear mapping and response fields; `CartPointsIntegrationTest`: repeated HTTP reads | Service, HTTP-slice, and PostgreSQL points selection/removal assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartPointsIntegrationTest.txt` |
| US4 / AC2: no balance, over-balance and guest restrictions | T028, T029, T031 | `GiftPointsServiceTest`: absent balance is zero, negative balance rejected, over-balance rejected; controller slice rejects missing auth/CSRF; `CartPointsIntegrationTest` covers guest and invalid replacement | Service, WebMvc auth/CSRF, and PostgreSQL ownership/replacement assertions pass | `backend/target/surefire-reports/com.bookworm.cart.GiftPointsServiceTest.txt`; `com.bookworm.cart.CartControllerTest.txt`; `com.bookworm.cart.CartPointsIntegrationTest.txt` |
| US4 / AC3: points after coupon without consumption | T028, T029, T032 | `CartServiceTest`: INR 470 becomes INR 460 and invalid selection preserves prior value; `CartPointsIntegrationTest` covers 471 against INR 470 and no balance/redemption write | Service and PostgreSQL no-debit/no-redemption and over-payable assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartPointsIntegrationTest.txt` |
| SC-001: count and empty payable | T007, T008 | Assert sum of line quantities equals returned count; empty payable is zero | Service and PostgreSQL HTTP count/empty-cart assertions pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `backend/target/surefire-reports/com.bookworm.cart.CartControllerIntegrationTest.txt` |
| SC-002: one-time merge and ownership | T008, T009 | Verify merge exactly once and deny cross-shopper reads/mutations | PostgreSQL merge and ownership scenarios pass | `backend/target/surefire-reports/com.bookworm.cart.CartSessionMergeIntegrationTest.txt` |
| SC-003: all price examples reconcile | T017, T018, T022, T023 | Verify the INR 470 coupon journey, quantity changes, rounding, and delivery boundaries | Pure pricing, service composition, and PostgreSQL HTTP cases pass in the focused selector | `backend/target/surefire-reports/com.bookworm.cart.CartPricingServiceTest.txt`; `com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.CartPricingIntegrationTest.txt` |
| SC-004: benefits preview without loss | T022, T023, T028, T029, T031, T032 | Verify apply/remove/invalid/repeat cases do not consume coupon or points | Coupon and points service assertions and PostgreSQL non-redemption/non-debit checks pass | `backend/target/surefire-reports/com.bookworm.cart.CartServiceTest.txt`; `com.bookworm.cart.GiftPointsServiceTest.txt`; `com.bookworm.cart.CartCouponIntegrationTest.txt`; `com.bookworm.cart.CartPointsIntegrationTest.txt` |
| SC-005: live catalogue behavior and preserved regressions | T018, T033, T034, T040 | Re-read changed price/availability, assert no stock/order writes, run catalogue/member regression suites | Full `clean verify` passed: 439 tests, 0 failures, 0 errors, 0 skipped. Current `CatalogueBookDetailIntegrationTest` passed 4/4 and `MemberSessionIntegrationTest` passed 6/6; `ContractValidityTest` passed 5/5. This matches the 15 pre-F-004 baseline tests and suite counts. Focused F-004 PostgreSQL pricing assertions also passed in T039. | `backend/target/surefire-reports/com.bookworm.catalog.CatalogueBookDetailIntegrationTest.txt`; `com.bookworm.member.MemberSessionIntegrationTest.txt`; `com.bookworm.contract.ContractValidityTest.txt`; [baseline](./research.md); [full result](./quickstart.md#successful-full-regression-verification-t040-2026-12-05) |
| T036: shared current-state architecture updated and accepted | T036 | Verify approved F-004 scope, changed-view XML/mappings/links, local renders, and separate user acceptance | Approved Stage 1–3 updates are recorded; the user accepted both final Stage 3 views on 2026-12-05. All 60 F-004 mapped cell references and 122 index links resolve. This documents diagram review, not application behavior. | `docs/architecture/solution/current/index.md`; `docs/architecture/solution/current/security-viewpoint.drawio`; `docs/architecture/solution/current/architecture-on-a-page.drawio`; `docs/architecture/solution/current/architecture-on-a-page.png` |

## Phase 8: Convergence

- [X] T039 Rerun the focused F-004 PostgreSQL/Testcontainers verification from `backend/`; record actual results and resolve any failing F-004 assertions per SC-001–SC-004 and the plan's PostgreSQL verification decision. *(2026-12-05: after the user-approved Podman API-forwarding restart and test-fixture corrections, BUILD SUCCESS; 103 tests, 0 failures, 0 errors, 0 skipped. Both migration scenarios and all focused F-004 PostgreSQL scenarios ran. See the latest focused verification above and the per-criterion table.)*
- [X] T040 After T039 passes, rerun `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`; record the full result and compare current catalogue/member regression behavior with the pre-F-004 baseline per SC-005 and FR-009. *(2026-12-05: after confirming and starting the stopped Podman machine, `podman info` succeeded and Docker API `/_ping` returned 200 OK. With process-local heap limits, `clean verify` returned BUILD SUCCESS; exit 0; 439 tests, 0 failures, 0 errors, 0 skipped. Current CatalogueBookDetailIntegrationTest 4/4, MemberSessionIntegrationTest 6/6 and ContractValidityTest 5/5 match the 15-test pre-F-004 baseline. The manual API journey remains not run. Full command and prior failed attempts are recorded in `quickstart.md`.)*
