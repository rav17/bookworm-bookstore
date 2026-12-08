# Bug Verification: Coupon Contract Conformance Request Is Incomplete

- **Slug**: coupon-contract-request
- **Tested**: 2026-12-05
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

The contract conformance helper now supplies valid JSON bodies for coupon preview, cart-item quantity, and points selection. The complete operation conformance test and full F-004 selector pass.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `ContractConformanceTest.everyContractedOperationConforms` in the affected-test Maven selector | pass | The test checks all documented operations without missing required request bodies or content types. |
| New / updated test | `.\mvnw.cmd -B -ntp -o "-Dtest=CartControllerIntegrationTest#mutationsRequireCsrf,CartSessionMergeIntegrationTest#failedAuthenticationDoesNotTransferGuestSelections,ContractConformanceTest#everyContractedOperationConforms" test` | pass | 3 tests, 0 failures, 0 errors, 0 skipped. |
| Regression suite | `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` | pass | 103 tests, 0 failures, 0 errors, 0 skipped. |
| Lint / type-check | Not run | not-run | No production source changed. |

## Output Excerpts

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
Tests run: 103, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## Residual Risks

- Full `clean verify` has not been run; the focused F-004 integration and regression selector passed.

## Recommendation

Close this contract-test fixture issue as verified. The OpenAPI contract and production handlers were not relaxed or changed.
