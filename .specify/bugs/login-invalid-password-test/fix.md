# Bug Fix: Failed Sign-In Test Password Is Invalid

- **Slug**: login-invalid-password-test
- **Fixed**: 2026-12-05
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

Changed the failed-authentication fixture to use a deliberately incorrect password that satisfies the API's 15-character minimum. The test now reaches authentication and verifies the guest cart is not transferred or cleared.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `backend/src/test/java/com/bookworm/cart/CartSessionMergeIntegrationTest.java` | modified | Replaced the 14-character `"wrong-password"` with `"wrong-password-123"`. |

## Tests Added or Updated

- `CartSessionMergeIntegrationTest.failedAuthenticationDoesNotTransferGuestSelections` — confirms a valid-shaped incorrect password returns the generic invalid-credentials response and preserves guest selections.

## Local Verification

- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartControllerIntegrationTest#mutationsRequireCsrf,CartSessionMergeIntegrationTest#failedAuthenticationDoesNotTransferGuestSelections,ContractConformanceTest#everyContractedOperationConforms" test` → passed; 3 tests, 0 failures, 0 errors, 0 skipped.
- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` → passed; 103 tests, 0 failures, 0 errors, 0 skipped.

## Deviations from Assessment

None.

## Follow-ups

- Run the full `clean verify` regression task after the focused feature selector is green.
