# Bug Fix: Testcontainers Cannot Reach Podman on Windows

- **Slug**: testcontainers-podman-connection
- **Fixed**: 2026-12-05
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

Restarted the user-approved `podman-machine-default` to restore Windows Docker-compatible API forwarding. Native Podman and Testcontainers now reach the runtime, and both cart migration scenarios pass.

## Changes

| File | Change | Notes |
|------|--------|-------|
| Podman machine `podman-machine-default` | restarted | User approved the stop/start. API forwarding now announces `npipe:////./pipe/docker_engine`; the inspected API socket endpoint exists. |
| Application source/configuration | unchanged | No code, migration, guard, Testcontainers configuration, or shared socket changes were made. |

## Tests Added or Updated

- None. This was an environment/API-forwarding repair, not an application code change.

## Local Verification

- Commands run: `podman machine stop podman-machine-default` → passed; machine stopped successfully.
- Commands run: `podman machine start podman-machine-default` → passed; reported `API forwarding listening on: npipe:////./pipe/docker_engine`.
- Manual checks: `podman info --format '{{.Version.Version}}'` → `6.1.4`; `podman machine inspect` → `State: running`, `API socket endpoint exists: True`.
- Commands run: `.\mvnw.cmd -B -ntp -o '-Dtest=CartMigrationTest' test` → passed; 2 tests, 0 failures, 0 errors, 0 skipped.
- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` → failed; 103 tests, 2 failures, 1 error, 0 skipped. The runtime connected; the failures are recorded below and are not container startup errors.

## Deviations from Assessment

- The assessed missing API-forwarding endpoint was restored by an approved machine stop/start. No socket was removed and no global configuration was changed.
- The complete F-004 selector exposed separate behavioral/contract test failures after PostgreSQL became available. They are outside this runtime repair and need their own assessment before any application changes.

## Follow-ups

- Investigate the two assertion failures and one contract-conformance error from the now-unblocked F-004 selector.
- Keep F-004 T039 pending until those failures are resolved and the full selector passes.
