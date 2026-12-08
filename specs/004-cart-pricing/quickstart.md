# F-004 Cart & Pricing: validation guide

This guide records the intended verification and current evidence for F-004. Basket, pricing, coupon, and gift-points preview code is implemented. The focused F-004 PostgreSQL selector passed with 103 tests, and the full backend `clean verify` passed with 439 tests on 2026-12-05. The manual local API journey below has not been run. Verification uses the repository's existing [runbook](../../docs/runbook.md) and PostgreSQL 18 Testcontainers conventions.

## Prerequisites

- Java 25 and Podman with the Docker-compatible API configured, as documented in [runbook setup](../../docs/runbook.md).
- No live database, production account, coupon, session, or secret is needed for automated tests; integration tests use isolated PostgreSQL 18 Testcontainers.

## Earlier verification history (before PostgreSQL API recovery)

From `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartServiceTest,CartPricingServiceTest,CartResponseMapperTest,CartControllerTest,ContractValidityTest,ContractConformanceSliceTest,ModuleBoundaryTest,SecurityDenyByDefaultTest" test
```

Result: **BUILD SUCCESS; 87 tests, 0 failures, 0 errors**. This includes real coupon/cart/pricing services over stubbed repositories and a WebMvc controller slice over a stubbed service. It verifies the INR 470 service example, coupon rounding/eligibility/replacement, stale flags, concurrent failed-attempt limiting, guest/CSRF rejection, request validation, and contract-valid responses including 429. It does not establish PostgreSQL persistence, transactional rollback, or end-to-end cart behavior. See the [verification table](./tasks.md#verification-table) for per-criterion evidence and the earlier 65-test result.

The historical pre-recovery PostgreSQL attempt for `CartPricingIntegrationTest` and `CartControllerIntegrationTest` failed before any test ran. Testcontainers reported `faccessat /usr/share/containers/seccomp.json: input/output error`, and `podman machine list` failed with `getpwnam(root) failed`. The runtime was later restored and the focused selector passed in T039; see [research.md](./research.md) for the earlier environment investigation.

Another pre-recovery US3 retry also failed before any scenario ran:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartCouponIntegrationTest,CartMigrationTest" test
```

Result: **BUILD FAILURE; 2 class-initialization errors** (`No container runtime is reachable`). A read-only `podman machine list` check still fails with `getpwnam(root) failed 5`. The shared machine was not restarted or modified.

US4 unit and service checks:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,GiftPointsServiceTest,CartControllerTest,CartResponseMapperTest,ModuleBoundaryTest,SecurityDenyByDefaultTest,ContractValidityTest,ContractConformanceSliceTest" test
```

Result: **BUILD SUCCESS; 77 tests, 0 failures, 0 errors, 0 skipped**. This covered point-balance defaulting and bounds, rejection of negative balances, stale selections, coupon-before-points arithmetic, member-only service access, points-route binding/delegation/response mapping, authentication and CSRF rejection, contract validity/conformance, module boundaries, and deny-by-default security. It does not establish PostgreSQL persistence or non-debit behavior against the database.

The pre-recovery US4 PostgreSQL acceptance tests were compiled but could not start:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartPointsIntegrationTest" test
```

Result: **BUILD FAILURE; 1 class-initialization error before any scenario ran**. `ContainerRuntimeGuard` reported `No container runtime is reachable`; Testcontainers could not connect to the configured Docker pipe (`The pipe has been ended`). No container settings or shared runtime were changed.

Initial full focused F-004 attempt (T033, before API recovery):

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD FAILURE; 72 tests reported, 0 assertion failures, 7 errors, 0 skipped**. The seven errors occurred during integration-test class initialization for `CartControllerIntegrationTest`, `CartCouponIntegrationTest`, `CartMigrationTest`, `CartPointsIntegrationTest`, `CartPricingIntegrationTest`, `CartSessionMergeIntegrationTest`, and `ContractConformanceTest`. Each was stopped by `ContainerRuntimeGuard` before its database-backed scenarios ran. The selected unit, WebMvc-slice, and service suites passed. This pre-recovery failure was superseded by the passing T039 focused rerun below.

## Coupon behavior and configuration

- Members set/replace a coupon with `PUT /api/v1/cart/coupon` and `{"code":"..."}`; `DELETE` clears it. Both require the existing session and CSRF pair.
- Codes are trimmed and uppercased. Unknown, disabled, not-yet-active, expired, redeemed, or below-minimum attempts return generic `400 VALIDATION_FAILED` without replacing the prior selection.
- Every cart response rechecks the selected offer against current merchandise subtotal and eligibility. A stale selection retains `couponCode`, returns `couponEligible: false`, and has zero coupon savings; cart review and item removal still work. Eligible selections return true. Guests and carts without a selection omit the flag.
- `bookworm.cart.pricing.coupon-max-failed-attempts` defaults to 5; `coupon-attempt-window-seconds` defaults to 900. After five failures in that window, another application returns `429 TOO_MANY_REQUESTS` with `Retry-After`. Reads and clearing are not throttled. Successful checks and infrastructure failures release their attempt reservation.
- The bounded Caffeine limiter is per member and per application process, not distributed or restart-persistent. It stores no raw coupon code/session ID.
- Offers/redemptions are read-only to this feature. No coupon-management or redemption endpoint, production offer seed, or points-grant operation was added. Integration tests create their own offers.

## Latest focused PostgreSQL verification (T039; 2026-12-05)

After the user-approved Podman machine restart restored Windows API forwarding, this focused command passed from `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD SUCCESS; 103 tests, 0 failures, 0 errors, 0 skipped**. This run exercised the F-004 PostgreSQL-backed cart, pricing, coupon, points, merge, migration, and API-conformance tests. The three directly affected test fixtures/conformance cases were corrected before this full selector passed.

Verified acceptance areas include:

- The service arithmetic returns subtotal INR 508, tax INR 62, coupon INR 100, delivery INR 0 and payable INR 470; adding ten points returns INR 460.
- Tax rounding and coupon paise rounding are half-up; delivery boundary values INR 498.99 / 499.00 / 499.01 yield INR 40 / 40 / 0 for physical items. Digital-only and empty carts have zero delivery fee.
- Two same-format guest/member quantities merge once; an over-stocked merged line is retained and flagged. Invalid credentials do not transfer, sign-out never exposes the member cart as guest state, and independent sessions/accounts remain isolated.
- Mutations require the existing CSRF pair. Cross-member IDs/requests cannot view or edit another cart. Client price, owner, total, stock and balance fields are rejected.
- Coupon and points preview does not create redemption/debit rows. Invalid coupon attempts reach 429 at the configured threshold. Stale stock never changes the inventory table.
- V5 migrates an empty database and a V4 database, and Hibernate validates the resulting PostgreSQL 18 schema. Catalog's public responses remain unchanged.

The earlier baseline command from [research.md](./research.md) passed 15 existing catalogue, member-session and contract tests before F-004; it did not exercise cart behavior. T040 later reran these same suites successfully as part of the full regression.

## Full backend regression and contract checks (T040)

Run from `backend/` after the focused PostgreSQL-backed tests pass:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Expected result: `BUILD SUCCESS`, all tests pass, module boundaries and generated OpenAPI interfaces stay in sync, PostgreSQL migration/schema validation is green. The pre-recovery T034 attempt failed at Surefire with 28 container-initialization errors; its current catalogue/member integration scenarios did not execute then.

**First T040 post-recovery result (historical):** The first clean run exposed a duplicate V5 migration because the test-only failing fixture used the new production migration's version. The fixture was moved to V6 and `FailedMigrationTest` was updated to assert the V1–V5 history after the V6 failure. The clean targeted migration test passed: **1 test, 0 failures, 0 errors, 0 skipped**. On the subsequent `clean verify`, all 69 Surefire report files showed 0 failures and 0 errors, including the current catalogue/member integration tests. However, Maven exited 1 because Surefire could not write fork output: `There is not enough space on the disk`. The `verify` lifecycle did not complete at that time; T040 passed on the later rerun below.

**T040 host-resource reruns (2026-12-05):** Several `clean verify` attempts did not complete:

1. Without a heap cap, Surefire could not start its test JVM: `The paging file is too small for this operation to complete`.
2. With command-scoped `JAVA_TOOL_OPTIONS='-Xms64m -Xmx1g'` and `MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'`, the run reported **369 tests, 0 failures, 28 errors, 0 skipped** and `BUILD FAILURE`. All 28 errors were `No container runtime is reachable`; the Podman machine had stopped.
3. After the earlier user-approved Podman restart, `podman info` and a Docker API `/_ping` on `npipe:////./pipe/docker_engine` returned `200 OK`. A bounded-heap rerun still failed before any tests ran with the paging-file error.

No application assertion failed in those attempts.

### Earlier authorized retry (2026-12-05, finished 10:48:44 UTC)

After the user selected another full-verification retry, the following command ran from `backend/` with process-local heap limits only:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o clean verify
```

An initial PowerShell logging invocation stopped on Java's informational `Picked up JAVA_TOOL_OPTIONS` stderr message and produced no usable log. The actual retry used native command redirection to capture stdout/stderr without treating that message as a terminating PowerShell error.

Actual Maven output:

```text
[ERROR] Tests run: 369, Failures: 0, Errors: 28, Skipped: 0
[INFO] BUILD FAILURE
[INFO] Total time:  01:39 min
[INFO] Finished at: 2026-12-05T10:48:44Z
```

Maven exited **1**. Testcontainers' `NpipeSocketClientProviderStrategy` failed with `The pipe has been ended`, followed by `No container runtime is reachable`. All 28 reported errors were container-runtime initialization errors; the PostgreSQL scenarios did not run. This retry did not report the earlier paging-file or disk-write errors, but it does not establish that those host limits are permanently resolved.

The 69 generated Surefire XML reports independently totaled **369 tests, 0 failures, 28 errors, 0 skipped**. `ContractValidityTest` passed all five tests; `CatalogueBookDetailIntegrationTest` and `MemberSessionIntegrationTest` each failed initialization. These reports have since been replaced by the successful rerun below.

That retry did not restart Podman or change persistent JVM settings, production code, or test behavior.

### Successful full-regression verification (T040; 2026-12-05)

The read-only runtime check found `podman-machine-default` stopped. Starting that machine emitted a warning that Docker API forwarding could not be started because the expected pipe was unavailable, but the machine itself started. `podman info` then succeeded and a direct `GET /_ping` to `npipe:////./pipe/docker_engine` returned `HTTP/1.1 200 OK` and `OK`.

The full command ran from `backend/` with process-local heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o clean verify
```

Actual Maven output:

```text
[INFO] Tests run: 439, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  02:59 min
[INFO] Finished at: 2026-12-05T10:57:58Z
```

Maven exited **0**. All 69 Surefire XML reports confirm **439 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL 18.7 Testcontainers scenarios, migration/schema checks, contract checks, and module-boundary checks completed. The previously blocked regressions now pass: `CatalogueBookDetailIntegrationTest` 4/4, `MemberSessionIntegrationTest` 6/6, and `ContractValidityTest` 5/5, matching the same 15 tests and suite counts in the pre-F-004 baseline recorded in [research.md](./research.md). T040 is complete.

The local API journey below remains **not run**; the full automated suite does not claim that manual/browser procedure was executed. No cleanup or persistent JVM configuration change was made. The local Graphify update after the migration-fixture source correction reported 3,285 nodes, 9,181 edges, and 205 communities; six SQL files were skipped because `tree_sitter_sql` is unavailable. Graphify extraction remained local and code-only.

## Manual local API journey

Not run in this implementation step. Points endpoints are implemented and the focused PostgreSQL-backed automated scenarios now pass; a manual database-backed journey has not been performed.

Use the [local profile instructions](../../docs/runbook.md#4-run-the-backend). Obtain the existing CSRF cookie/header pair before each state-changing request. With two separate browser contexts:

1. In guest A, add one catalog format, read the cart, set the desired quantity to two, and read again. Confirm the count is two and the current format price is returned.
2. In guest B, read the cart; confirm it is empty and no guest A data appears.
3. Register/sign in member A, then add a second format. Sign out and sign in again; confirm the persistent member cart returns. A guest cart transferred during sign-in must not return on a retry.
4. Apply an eligible demo coupon and points selection in a test member. Read the cart repeatedly; confirm preview totals stay stable and no redemption/debit is persisted. An invalid coupon cannot replace the last valid selection.
5. Change stock or format price in an isolated test database, read the cart again, and confirm the current catalog data/availability appears without a stock decrement.
6. Attempt a cross-member cart mutation and a state-changing call without CSRF; confirm shared Problem Details and no state change.

Do not use production account data or actual payment credentials. F-004 has no checkout/payment endpoint.
