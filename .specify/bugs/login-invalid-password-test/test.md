# Bug Verification: Failed Sign-In Test Password Is Invalid

- **Slug**: login-invalid-password-test
- **Tested**: 2026-12-05
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

The failed-authentication scenario now submits a wrong password that passes request-length validation, so it reaches authentication and exercises guest-cart preservation. The focused test and full F-004 selector pass.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `CartSessionMergeIntegrationTest.failedAuthenticationDoesNotTransferGuestSelections` in the affected-test Maven selector | pass | The request reaches authentication, returns invalid credentials, and retains the guest cart without creating a transfer. |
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

Close this test fixture issue as verified. Password validation and authentication behavior were not weakened or changed.
