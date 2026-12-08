# F-005 Orders: validation quickstart

This guide records the verified F-005 backend selectors and the remaining manual acceptance procedures. US1–US3, schema/contract checks, and full backend verification are complete. Manual UI journeys were not run; the feature is backend-only.

## Prerequisites

- JDK 25 and the repository Maven Wrapper.
- The repository's PostgreSQL 18 Testcontainers/Podman setup, as documented in [docs/runbook.md](../../docs/runbook.md).
- A clean disposable test database; do not point tests at a personal or shared database.
- The F-005 OpenAPI changes merged into the canonical [api/openapi.yaml](../../api/openapi.yaml) and generated interfaces compiled.

## Completed focused backend validation

Run from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderLifecycleIntegrationTest,OrderHistorySecurityTest" test
```

**Passed**: 9 tests, 0 failures/errors/skips. The fixed-clock lifecycle tests cover confirmation/expiry boundaries, restoration, repeated and late confirmation, placement-time stock reuse, and a concurrent confirmation/expiry race. History tests cover empty/newest-first results, page-size bounds, immutable snapshots, and cross-member 404.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,ModuleBoundaryTest" test
```

**Passed**: 20 tests, 0 failures/errors/skips, covering checkout/placement, contract validity, and module boundaries.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrdersMigrationTest,ProblemFactoryTest,ContractValidityTest,ModuleBoundaryTest" test
```

**Passed**: 56 tests, 0 failures/errors/skips. Fresh-schema and V5-upgrade migration paths, Hibernate schema validation, contract validity, module boundaries, and shared Problem Details were verified.

## Verified US3 Buy Again validation

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest" test
```

**Passed**: 3 tests, 0 failures/errors/skips. Coverage includes confirmed-order ownership and status, current terms and existing basket quantities, matching-key replay, unavailable/removed formats, all affected-format error fields, and all-or-nothing state preservation.

The combined F-005 regression selector also passed:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest,OrderLifecycleIntegrationTest,OrderHistorySecurityTest,OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,OrdersMigrationTest,ModuleBoundaryTest,ProblemFactoryTest,ProblemFormatTest,UnexpectedErrorLoggingTest" test
```

**Passed**: 97 tests, 0 failures/errors/skips. This covers Buy Again, checkout/placement, order lifecycle/history, contract, migration, module boundary, and error mapping.

The F-004 member/catalogue/cart regression selector was rerun and matched its pre-feature baseline:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**Passed**: 26 tests, 0 failures/errors/skips (baseline: 26 tests, 0 failures/errors/skips).

Full backend verification:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Passed**: 469 tests, 0 failures/errors/skips; `BUILD SUCCESS`.

## Required acceptance journeys

1. **Review and place**: sign in as a member with a nonempty basket, one owned address for physical formats, a coupon, points, and seeded stock. Review the INR 460 example. Assert review leaves order count, stock, coupon usage, points, and cart unchanged. Place with a fresh `Idempotency-Key`; assert a single pending order, immutable amount/address/line snapshots, exact stock and benefit effects, and only the reviewed cart selections cleared.
2. **Stale review and idempotency**: change price, basket, selected address, coupon eligibility, or points between review and placement and assert a conflict with no side effects. Replay the original successful request after cart clearing and assert the same order/result. Reuse its key with a different address/review fingerprint and assert 422.
3. **Concurrency**: issue two independent transactions for the last shared copy across formats. Assert exactly one order succeeds and the other member retains the entire basket and benefits. Concurrent same-key requests must produce at most one order and one reservation.
4. **History and authorization**: verify empty/newest-first list, immutable snapshots after catalogue/address edits, and that another member cannot read detail or invoke Buy Again. Missing and inaccessible order references must not reveal private data.
5. **Confirmation and expiry**: with the injected fixed `Clock`, confirm before `expires_at`; verify a duplicate trusted confirmation has no additional effects. For a separate order, assert pending at `14:59:59.999`, then run due processing at exactly `15:00:00`; assert expired history, restored stock/points, reversed linked coupon use, and no effect from repeated expiry or late confirmation. Include a parallel confirmation/expiry race.
6. **Buy Again**: merge the full confirmed order into an existing basket using current offers. Verify current prices are only previewed, no order/stock/benefit changes occur, and retrying the same key does not double-add. Make one format unavailable and assert every affected format is reported and the basket remains byte-for-byte unchanged.
7. **Contract and schema**: validate the merged OpenAPI contract and generated MVC interfaces; verify error responses and cookie/CSRF behavior. Test fresh V1–V6 migration, upgrade from V5, and rollback/retry of a deliberately failing migration in an isolated database.

## Evidence and limits

The verification table in [tasks.md](./tasks.md) links SC-001–SC-005 to the integration assertions, exact commands, and results. The fixed-clock integration test verifies the exact business cutoff; the scheduled worker's production lag is not asserted as a hard real-time SLA. The manual end-to-end journeys above were not separately run; no UI is part of F-005.
