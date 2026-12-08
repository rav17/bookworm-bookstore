# Bug Verification: Guest Cart CSRF Test Expects the Wrong Status

- **Slug**: cart-csrf-status
- **Tested**: 2026-12-05
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

The test now expects the configured anonymous 401 policy while still checking the guest cart remains unchanged after a CSRF-rejected mutation. The focused test and full F-004 selector pass.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `CartControllerIntegrationTest.mutationsRequireCsrf` in the affected-test Maven selector | pass | Anonymous cart mutation is rejected with the expected problem and leaves the cart empty. |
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

Close this test expectation issue as verified. The security handler was not changed.
