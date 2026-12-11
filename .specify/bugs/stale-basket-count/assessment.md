# Bug Assessment: Stale Basket Count After Order Completion

- **Slug**: stale-basket-count
- **Created**: 2026-12-11
- **Source**: Repository verification report, `specs/010-delivery-evidence/verification-report.md:92-98`
- **Verdict**: valid
- **Severity**: low

## Report (verbatim or summarized)

The F-010 verification report says the simulated UPI checkout reached confirmation and displayed payment success, the selected item, and ₹600.00. It then records: “After confirmation, the header briefly displayed a stale basket count of 1; opening the basket showed it empty and the header count 0.” The report says this was left for separate assessment.

## Symptom

After a successful checkout, the header can continue to show the pre-order basket count even though order placement has cleared the server-side basket. The expected behavior is for the header to reflect the cleared basket without requiring the user to open the basket.

## Reproduction

The following steps are recorded in the verification report; they were not independently rerun during this assessment:

1. Browse an in-stock book, add a paperback, and review the server-calculated ₹600.00 checkout.
2. Choose the approved simulated UPI outcome and reach the order confirmation.
3. Observe that the header briefly shows a basket count of 1; open the basket and observe that it is empty and the header count is 0.

[NEEDS CLARIFICATION: The report does not specify the exact delay, browser, or timing conditions under which the header changes.]

## Suspected Code Paths

- `frontend/src/app/AppShell.tsx:133-136` — the persistent header renders the count from `useCart().data.itemCount`.
- `frontend/src/features/cart/cartApi.ts:16-25` — `useCart` reads `/api/v1/cart` under the shared `cartKeys.cart` query key.
- `frontend/src/shared/api/queryClient.ts:5-10` — queries have a 30-second `staleTime` and do not refetch on window focus.
- `frontend/src/features/cart/PlaceOrderAction.tsx:64-66` — after order submission succeeds, the handler removes the recovery operation and navigates to payment without updating or invalidating the cart query.
- `frontend/src/features/payment/PaymentPage.tsx:137-146` — successful payment updates the order query and navigates to confirmation, without updating or invalidating the cart query.
- `backend/src/test/java/com/bookworm/order/OrderPlacementIntegrationTest.java:205-227` — verifies that placing an order clears the basket, while an idempotent retry preserves later basket edits.

## Root Cause Hypothesis

The frontend retains the cached cart count after the successful order-placement request. The backend clears the basket as part of order placement, but `PlaceOrderAction` does not invalidate `cartKeys.cart`; the later successful-payment path only updates the order cache. Consequently, the header can display the cached pre-order count until the cart query is refreshed. This matches the recorded observation and the code paths, but the timing and precise refresh trigger were not independently reproduced. **Confidence: medium.**

## Proposed Remediation

**Preferred**: After a successful order-placement response, invalidate the existing `cartKeys.cart` query so the active header can read the server's current basket before or as the user proceeds through payment. Keep the server response authoritative rather than optimistically forcing an empty cart; this allows any later basket edits to remain visible.

**Files likely to change**:

- `frontend/src/features/cart/PlaceOrderAction.tsx`
- `frontend/e2e/checkout-payment.spec.ts`

**Tests to add or update**:

- Extend the successful checkout/payment E2E flow to assert that the header shows a zero basket count on confirmation without first navigating to the basket.
- If a focused component test is practical in the existing test setup, verify that successful order placement invalidates the cart query.

## Risks & Considerations

- Preserve the existing idempotent-retry behavior: a retry must not erase basket edits made after the original order placement.
- No backend API or schema change appears necessary; the fix should reuse the existing cart query key and refresh mechanism.

## Open Questions

- [NEEDS CLARIFICATION: How long does the stale count remain, and does it happen consistently or only under particular browser/network timing?]
- [NEEDS CLARIFICATION: Does opening the basket always refresh the count, or did the recorded run include an additional refresh/navigation action?]
