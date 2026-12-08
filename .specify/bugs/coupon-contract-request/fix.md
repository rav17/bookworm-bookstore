# Bug Fix: Coupon Contract Conformance Request Is Incomplete

- **Slug**: coupon-contract-request
- **Fixed**: 2026-12-05
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

Added representative JSON payloads for all contract operations with required request bodies that were missing from the conformance test helper. The coupon operation now reaches response validation, and the complete operation conformance test passes.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` | modified | Added valid sample bodies for coupon preview, cart-item quantity, and points selection. The first rerun exposed the same missing-payload issue for cart items; inspection found points also requires a body. |

## Tests Added or Updated

- `ContractConformanceTest.everyContractedOperationConforms` — validates the request and response for every documented operation, including the three cart operations.

## Local Verification

- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartControllerIntegrationTest#mutationsRequireCsrf,CartSessionMergeIntegrationTest#failedAuthenticationDoesNotTransferGuestSelections,ContractConformanceTest#everyContractedOperationConforms" test` → passed; 3 tests, 0 failures, 0 errors, 0 skipped.
- Commands run: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test` → passed; 103 tests, 0 failures, 0 errors, 0 skipped.

## Deviations from Assessment

- The assessment initially identified the missing coupon body. The next targeted run then exposed missing bodies for cart-item PUT and points PUT in the same helper. Those two directly coupled omissions were corrected in the same test file to make its exhaustive operation check valid.

## Follow-ups

- Run the full `clean verify` regression task after the focused feature selector is green.
