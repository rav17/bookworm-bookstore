# Bug Fix: Guest Cart CSRF Test Expects the Wrong Status

- **Slug**: cart-csrf-status
- **Fixed**: 2026-12-05
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

Aligned the anonymous guest CSRF integration test with the existing security policy: anonymous denied requests return 401 `AUTHENTICATION_REQUIRED`. The test still verifies the rejected write left the guest cart empty.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `backend/src/test/java/com/bookworm/cart/CartControllerIntegrationTest.java` | modified | Expected `AUTHENTICATION_REQUIRED` instead of `ACCESS_DENIED` for the anonymous request with a missing CSRF header. |

## Tests Added or Updated

- `CartControllerIntegrationTest.mutationsRequireCsrf` — confirms the anonymous mutation is denied and the cart remains unchanged.

## Local Verification

- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartControllerIntegrationTest#mutationsRequireCsrf,CartSessionMergeIntegrationTest#failedAuthenticationDoesNotTransferGuestSelections,ContractConformanceTest#everyContractedOperationConforms" test` → passed; 3 tests, 0 failures, 0 errors, 0 skipped.
- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` → passed; 103 tests, 0 failures, 0 errors, 0 skipped.

## Deviations from Assessment

None.

## Follow-ups

- Run the full `clean verify` regression task after the focused feature selector is green.
