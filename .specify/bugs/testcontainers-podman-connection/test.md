# Bug Verification: Testcontainers Cannot Reach Podman on Windows

- **Slug**: testcontainers-podman-connection
- **Tested**: 2026-12-05
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: partial

## Summary

The original Testcontainers connection failure no longer reproduces after the approved Podman machine restart. The cart migration tests pass, but the broader F-004 selector exposes two assertion failures and one contract-conformance error, so the complete verification is partial.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `podman info --format '{{.Version.Version}}'`; inspect Podman machine state and API socket path | pass | Podman reports `6.1.4`, machine is running, and the API socket endpoint exists. |
| Migration verification | `.\mvnw.cmd -B -ntp -o '-Dtest=CartMigrationTest' test` | pass | 2 tests, 0 failures, 0 errors, 0 skipped; clean install and V4 upgrade scenarios ran. |
| Focused F-004 regression suite | `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` | fail | PostgreSQL tests ran; 103 tests, 2 failures, 1 error, 0 skipped. The failures are not runtime initialization errors. |
| Lint / type-check | Not run | not-run | No application source or build configuration was changed. |

## Output Excerpts

```text
API forwarding listening on: npipe:////./pipe/docker_engine
Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
Tests run: 103, Failures: 2, Errors: 1, Skipped: 0
BUILD FAILURE
```

The newly unblocked selector reports:

- `CartControllerIntegrationTest.mutationsRequireCsrf`: expected 403, got 401.
- `CartSessionMergeIntegrationTest.failedAuthenticationDoesNotTransferGuestSelections`: expected 401, got 400 because the submitted password fails request validation.
- `ContractConformanceTest.everyContractedOperationConforms`: PUT `/api/v1/cart/coupon` lacked the required JSON content type and request body.

## Residual Risks

- The user-approved restart restored the API forwarding endpoint; the underlying reason it had disappeared was not established.
- F-004 acceptance and regression verification is incomplete until the three surfaced test issues are assessed and resolved.
- No migration failure was observed; both migration scenarios passed.

## Recommendation

Close the Podman/Testcontainers connectivity symptom as repaired, but keep the overall bug result partial. Assess the three newly exposed F-004 test issues separately before changing application behavior, and rerun the focused selector afterward.
