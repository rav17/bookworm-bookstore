# Bug Fix: Stale Basket Count After Order Completion

- **Slug**: stale-basket-count
- **Fixed**: 2026-12-11
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

Invalidated the shared basket query after successful order placement so the persistent header refreshes from the server-cleared basket. Added component and browser regression coverage, including the reported successful UPI checkout path.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `frontend/src/features/cart/PlaceOrderAction.tsx` | modified | Invalidate `cartKeys.cart` after order placement succeeds and before navigating to payment. |
| `frontend/src/features/cart/checkout-placement.test.tsx` | modified | Verify successful placement refreshes the shared query and updates the header to `Basket (0)`. |
| `frontend/e2e/checkout-payment.spec.ts` | modified | Verify a successful UPI checkout reaches confirmation with `Basket (0)` without opening the basket. |

## Diff Highlights

After the order response succeeds, the checkout action now awaits invalidation of the active basket query before navigating:

```ts
const order = await submitPlaceOrder(activeOperation);
removeRecoveryOperation(memberId, activeOperation.key);
await queryClient.invalidateQueries({ queryKey: cartKeys.cart });
navigate(`/orders/${order.id}/payment`);
```

## Tests Added or Updated

- `frontend/src/features/cart/checkout-placement.test.tsx` — “refreshes the shared basket query after successful order placement” verifies the header reflects the server-cleared basket.
- `frontend/e2e/checkout-payment.spec.ts` — “shows an empty basket count after a successful UPI checkout” verifies the count on confirmation without visiting the basket.

## Local Verification

- Baseline: `Set-Location 'frontend'; npm test -- --run src/features/cart/checkout-placement.test.tsx` → passed, 4 tests before the change.
- `Set-Location 'frontend'; npm test -- --run src/features/cart/checkout-placement.test.tsx` → passed, 5 tests after the change.
- `Set-Location 'frontend'; npm run typecheck` → passed.
- `Set-Location 'frontend'; npx eslint src/features/cart/PlaceOrderAction.tsx src/features/cart/checkout-placement.test.tsx e2e/checkout-payment.spec.ts` → passed.
- `Set-Location 'frontend'; npm run e2e -- --grep "shows an empty basket count after a successful UPI checkout"` → passed, 1 Playwright test. The E2E harness built the backend; Maven Surefire tests were skipped by that harness.
- `graphify update .` → completed; local code graph refreshed.
- `git diff --check` → passed.
- E2E cleanup check → no run state file, no listener on port 8080, and no run-owned `bw-e2e-*` container remained.

## Deviations from Assessment

None.

## Follow-ups

- Run `/speckit-bug-test slug=stale-basket-count` to perform the separate bug-test workflow and record verification of the original report.
- The original report did not capture how long the count remained stale; this fix verifies the post-confirmation state, not the previously observed delay.
