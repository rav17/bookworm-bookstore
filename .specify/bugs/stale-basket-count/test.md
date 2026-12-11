# Bug Verification: Stale Basket Count After Order Completion

- **Slug**: stale-basket-count
- **Tested**: 2026-12-11
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

The reported UPI checkout path was exercised after the fix. On confirmation, the header showed `Basket (0)` without opening the basket; focused placement tests, typecheck, and lint also passed.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `Set-Location 'frontend'; npm run e2e -- --grep "shows an empty basket count after a successful UPI checkout"` | pass | Completed a paperback checkout using approved simulated UPI; confirmation showed `Basket (0)` without navigating to the basket. |
| New / updated tests | `Set-Location 'frontend'; npm test -- --run src/features/cart/checkout-placement.test.tsx` | pass | 5 tests passed, including the shared basket query refresh assertion. |
| Regression suite | Full frontend and full Playwright suites not run | skipped | The focused component test and exact checkout E2E path passed; broader suites were outside this bug-test scope. |
| Lint / type-check | `Set-Location 'frontend'; npm run typecheck`; `Set-Location 'frontend'; npx eslint src/features/cart/PlaceOrderAction.tsx src/features/cart/checkout-placement.test.tsx e2e/checkout-payment.spec.ts` | pass | Both commands completed successfully. |

## Output Excerpts

```text
Test Files  1 passed (1)
Tests  5 passed (5)
```

```text
[INFO] Tests are skipped.
[INFO] BUILD SUCCESS
ok 1 [chromium] › e2e\checkout-payment.spec.ts:213:3 › checkout placement and simulated payment › shows an empty basket count after a successful UPI checkout (8.1s)
1 passed (2.5m)
```

The E2E harness cleaned up its run-owned backend and PostgreSQL container. Afterward, no E2E run-state file or port 8080 listener remained. Maven Surefire tests were skipped by the E2E harness.

## Residual Risks

- The original report did not record the duration or precise timing conditions of the stale count. This verification confirms the header is empty on confirmation, but does not quantify the earlier transient display.
- Full frontend and Playwright suites were not run.

## Recommendation

Close the bug as verified. The reported checkout path now reaches confirmation with an empty basket count without requiring the user to open the basket.
