# Customer Order Lifecycle UI: Brownfield Research

**Status**: Baseline research recorded on 2026-12-10; implementation and
convergence decisions appended on 2026-12-11. The existing-implementation
and baseline sections below describe the pre-change state, not today's UI.

## Scope and compatibility

The approved roadmap ends with F-010. F-009 explicitly deferred
cancellation/return customer actions and detailed shipment/refund workflows
to follow-up increments. The selected scope is therefore documented as a
bounded F-009 increment, not as a new F-011 roadmap commitment.

The existing F-007 feature already implements the cancellation, return,
shipment-status, and approximate-estimate behavior. This increment is
customer-facing only; the F-007 plan explicitly excludes frontend UI from
its backend scope. No server API or schema addition is currently indicated.

## Existing implementation

- `frontend/src/features/orders/OrderDetailPage.tsx` defines
  `OrderDetailPage()` and `MemberOrderDetail()`. The signed-in member view
  reads the owner-scoped order with `useMemberOrder`, displays the original
  item/address/price snapshots, approximate delivery date with the text
  “this is an estimate, not a guarantee,” and `StatusHistory`. It offers
  pending-payment recovery for `PENDING_PAYMENT` and Buy Again for
  `CONFIRMED`; it contains no cancellation or return action/progress view.
- `frontend/src/features/orders/OrderHistoryPage.tsx` defines
  `OrderHistoryPage()` and `MemberOrderHistory()`. It displays each order's
  raw status, item snapshots, and total; entries link to order details.
- `frontend/src/features/orders/ordersApi.ts` exports `orderKeys`,
  `useMemberOrders`, `memberOrderQueryOptions`, and `useMemberOrder`.
  Queries are keyed by member and order and tagged `private: true`.
- `frontend/src/app/router.tsx` already provides `/orders` and
  `/orders/:orderId`; the feature can extend these journeys without adding a
  route.
- `frontend/src/shared/api/schema.d.ts` is generated from
  `api/openapi.yaml` and already exposes the order cancellation and return
  operations and schemas. The contract defines owner-authenticated
  `GET`/`POST /api/v1/orders/{orderId}/cancellation` and
  `GET`/`POST /api/v1/orders/{orderId}/returns`. Cancellation uses an
  idempotency key and returns a distinct refund state; return submissions
  use a reason and line quantities, and return reads include instructions,
  shipment progress, and refund state.
- `specs/007-cancel-return-shipping/spec.md` assigns cancellation eligibility,
  return eligibility, refund calculations, and shipment decisions to F-007.
  Its UI assumption assigns shopper-facing screens to F-009 and keeps
  operational shipment decisions trusted/admin-only.
- `specs/009-frontend-shopping/spec.md` explicitly defers cancellation/return
  actions and detailed shipment/refund workflows. It also requires reuse of
  the existing signed-in journey and forbids nonfunctional navigation for
  deferred features.

## Baseline checks

Commands were run from `frontend/` before specification-only changes:

| Command | Result |
|---|---|
| `npm run test -- --run src/features/orders/orders.test.tsx` | Passed: 1 test file, 9 tests; 0 failures; 12.62 s. |
| `npm run typecheck` | Passed; exit code 0. |

No backend baseline was rerun because this scope introduces no backend
behavior and the existing F-007 implementation is outside the proposed
change. No browser journey for the new UI exists yet.

## Decisions

### 1. Extend the existing order-history/detail journeys

**Decision**: Add customer lifecycle actions and progress to the existing
`/orders` and `/orders/:orderId` views. Use the existing typed client,
member-scoped query keys, private query metadata, and shared error/session
handling. No new customer route or backend/API contract is planned.

**Rationale**: The order detail already presents the immutable purchase
snapshot and approximate delivery date; the missing capability is lifecycle
action and progress. Existing routes and query conventions keep the feature
discoverable without duplicating order state.

**Alternatives considered**:

- Add a separate return/cancellation portal: rejected because the customer
  already reaches their owned order detail from history.
- Add new service operations: rejected because F-007 already exposes the
  required owner-scoped customer operations and response data.

### 2. Persist only the member-scoped action intent for safe retries

**Decision**: Extend the existing versioned, member-scoped recovery store with
typed cancellation and return operations. Persist the operation key and the
minimum request fields needed to repeat the identical user intent. On an
uncertain response, re-read the cancellation or return state first; if it is
not yet present, retry only with the saved key and unchanged request. Remove
the recovery item after the service outcome is reconciled.

**Rationale**: The service uses idempotency keys, and the existing
`BuyAgainButton` already persists a key before a protected write and reuses it
after an error. Cancellation has no request body; return retries must retain
the same reason and selected quantities. The recovery store already clears
member-owned operations at sign-out/session expiry and rejects unknown fields.
No private response, address, credential, CSRF value, or payment data needs to
be persisted.

**Alternatives considered**:

- Generate a new key after each timeout: rejected because a response may
  have been lost after the server accepted the operation.
- Persist a complete order/return response: rejected because it duplicates
  private server data and risks stale presentation.
- Keep the key only in component memory: rejected because it does not survive
  a page reload after an uncertain result.

### 3. Keep eligibility and financial calculations on the service

**Decision**: The interface may constrain input presentation (whole-number
quantities, original line quantity, physical items, supported reasons) but
will not calculate the 48-hour cancellation window, seven-day return window,
cumulative returned quantity, delivery date, refund, or points re-credit.
Render server status/value data and explicit unavailable/pending states.

**Rationale**: F-007 owns those business rules, the browser clock may differ
from the service clock, and some values remain unknown until trusted
operations accept a return or a refund is reconciled.

**Alternatives considered**:

- Duplicate the time and refund rules in TypeScript: rejected because they
  could drift from the authoritative backend and cannot decide concurrent
  state changes.
- Show unavailable fields as zero: rejected because null/unknown is not a
  confirmed zero-value result.

### 4. Use a run-owned operations identity only for browser test setup

**Decision**: The integrated browser journey will create confirmed and
delivered orders using the run-owned PostgreSQL/backend environment. Where
shipment progress must be advanced, use a test-only run-owned identity with
the existing `ADMIN` authority to call the F-007 operations routes from test
setup. Do not add a staff UI or alter production role provisioning.

**Rationale**: F-007 integration tests already establish the test pattern:
register a member, grant the seeded `ADMIN` role only in test data, sign in,
and record shipped/delivered progress through the operations route. The
Playwright environment is disposable and already seeds test-only fixtures.

**Alternatives considered**:

- Directly rewrite order/return status rows: rejected because it bypasses
  lifecycle transitions and tests less of the actual integration.
- Add a production fixture endpoint or staff account flow: rejected because
  it changes product surface and exceeds this UI increment.

### 5. Use reviewed UI confirmation and server-backed query state

**Decision**: Use a clear review/confirmation step before cancellation and
return submission, semantic labels and error/status regions, and the existing
TanStack Query mutation lifecycle. Invalidate the member's order-history and
detail query prefix after writes; do not optimistically change order, return,
or refund state. The browser sends the existing CSRF and idempotency headers
through the shared API client.

**Rationale**: Cancellation and return change financial/order state. A review
step lets the shopper check the action before submission, while the
service-authoritative response remains the only source of lifecycle state.
Awaited query invalidation keeps the mutation pending until the affected
private views have been refreshed.

**Alternatives considered**:

- A client-side eligibility/refund calculation or optimistic status update:
  rejected because it can contradict the service after a race or rejection.
- An automatic new-key retry: rejected because it could create another
  customer intent after a lost response.
- A new confirmation-dialog dependency: rejected because a review step can
  use existing controls and semantic HTML without adding a package.

**Reference guidance consulted**:

- W3C WCAG 2.2 Understanding SC 3.3.4, Error Prevention (Legal, Financial,
  Data): https://www.w3.org/WAI/WCAG22/Understanding/error-prevention-legal-financial-data.html
- W3C ARIA Authoring Practices, Alert Dialog Pattern (relevant if a modal
  confirmation is later selected):
  https://www.w3.org/WAI/ARIA/apg/patterns/alertdialog/
- TanStack Query mutation guide and invalidation guide:
  https://github.com/TanStack/query/blob/main/docs/framework/react/guides/mutations.md
  and
  https://github.com/TanStack/query/blob/main/docs/framework/react/guides/invalidations-from-mutations.md
- IETF HTTPAPI Idempotency-Key draft:
  https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/
  (a draft, not an RFC; the existing OpenAPI contract governs this app).
- MDN Web Storage API guidance:
  https://developer.mozilla.org/en-US/docs/Web/API/Web_Storage_API/Using_the_Web_Storage_API

The project pins `@tanstack/react-query` 5.108.7; the cited upstream guides
track `main`, so verify exact callback signatures against the installed
version during implementation. Storage remains the existing member-scoped,
validated recovery store; only the request key, bounded reason, and selected
line quantities are added, with no server response or secret. Same-origin
script access remains a browser-storage risk, so this is not a source of
truth and must be cleared on session end and reconciled from the service on
revisit.

## Design constraints for planning

- Treat server responses as authoritative; do not calculate cancellation or
  return eligibility, refunds, points, or shipping estimates in the browser.
- Preserve owner-scoped query keys, private cache/session handling, CSRF, and
  the shared user-facing error path.
- Reuse the order history/detail routes and immutable order snapshots.
- Distinguish cancellation/return/refund/shipment states rather than
  collapsing them into one status.
- Do not expose the F-007 operations-only shipment or return-decision actions.
- Do not modify the F-010 basket-count observation as part of this scope.

## Known limitations and verification dependencies

- The existing F-007 contract supplies customer-readable shipment and refund
  data but does not promise a carrier reference or live tracking link. The
  specification therefore limits the UI to returned instructions and status.
- Final browser verification will require the run-owned PostgreSQL-backed
  E2E environment and deterministic fixtures for confirmed, delivered, and
  ineligible orders. The isolated `ADMIN` fixture must never target a
  developer/shared database or be present in production configuration.
- Long-running refund states are asynchronous. Browser assertions must accept
  the documented pending/processing/unknown/failure states and prove that the
  UI does not claim success prematurely, rather than assuming a specific
  background-job timing.

## Implementation decisions and deviations (2026-12-11)

These choices were made within the approved frontend implementation scope.
They are recorded for finished-code review, which is not implied by scope
approval. Evidence is in [tasks.md](./tasks.md#implementation-record-2026-12-11)
and its convergence implementation record.

### I1. Use a dedicated run-owned book for lifecycle E2E orders

- **Decision:** `frontend/e2e/environment.ps1` and `fixtures.ts` seed a
  lifecycle-only book with 500 units of stock in the run-owned database.
- **Rationale:** Other specs use up shared fixture stock. Playwright also
  reruns `beforeAll` after a worker restart, so lifecycle orders need stock
  that is independent of the other specs.
- **Rejected alternatives:**
  - Reuse the shared fixture book. Stock exhaustion and coupling between
    specs made runs order-dependent.
  - Reset the database between specs. This is slower and invalidates the
    worker-scoped members.

### I2. Set return instructions only in the E2E backend

- **Decision:** Set `BOOKWORM_SHIPPING_RETURNINSTRUCTIONS`, which maps to
  `bookworm.shipping.return-instructions`, only in the run-owned backend
  environment.
- **Rationale:** Without this value, F-007 correctly fails closed and returns
  409 for return requests.
- **Rejected alternatives:**
  - A default in application configuration. That is a backend or production
    configuration change, which is outside this frontend scope.
  - Route-mocked returns. They would not test the real integration.

### I3. Distinguish a pending result from an uncertain one

- **Decision:** The "not yet confirmed" notice appears only after an
  outcome is actually uncertain, not during the first in-flight submission.
- **Rationale:** The contract distinguishes pending from uncertain. The
  recovery record is written before the POST, so keying the notice on that
  record falsely warned during a normal submission.
- **Rejected alternative:** Showing the notice whenever a recovery record
  exists.

### I4. Move focus explicitly when a lifecycle step replaces its control

- **Decision:** `useFocusAfterRender()` in `OrderLifecyclePanel.tsx` moves
  focus to the right element after each step change:
  - the cancellation prompt, after "Cancel order";
  - the review heading, after "Review return request";
  - the restoring trigger, after "Keep this order" or "Edit return request";
  - the section heading, after a submission finishes.
- **Rationale:** Without this, focus fell to `body` when the activated
  control unmounted. The focus tests found this before the fix. The change
  supports WCAG 2.2 SC 2.4.3 (Focus Order) and the contract's
  keyboard-operable confirmation and review controls.
- **Rejected alternatives:**
  - An `aria-modal` dialog. The contract allows it only with an inert
    background and full focus management, and an inline step needs neither.
  - Leaving focus to the browser.

### I5. Keep customer labels in a separate mapping module

- **Decision:** Add `statusLabels.ts` and `statusLabels.test.ts`, which were
  not in the plan's file tree, for the T015 labels.
- **Consequence:** Existing raw-enum test assertions were updated to the
  contract labels: `buy-again.test.tsx` and `e2e/orders-buy-again.spec.ts`.
- **Rationale:** Order history, order detail, and the lifecycle panel share
  one label table, so they cannot drift apart.

### I6. Omit null refund amounts and points

- **Decision:** A null `cashRefundAmount` or `pointsRecredited` is omitted
  rather than labelled "unavailable". The refund status is always shown.
- **Rationale:** This follows the contract ("only supplied amounts/points";
  never zero) and spec US2 scenario 5. T009's "unavailable" wording is met by
  showing no value at all, rather than an invented one.

### I7. Prompt guests to sign in instead of redirecting

- **Decision:** A guest on an order route sees the existing F-009 prompt,
  "Sign in to view your order", with a `/sign-in` link carrying `returnTo`.
  There is no automatic redirect.
- **Rationale:** This satisfies FR-001 ("directed to sign in") and keeps the
  existing convention unchanged.

### I8. Test file names

- **Decision:** The tests live in `orderLifecycle.test.tsx` and
  `orderLifecycleApi.test.tsx`, not the planned `order-lifecycle.test.tsx`
  and `orderLifecycleApi.test.ts`.
- **Rationale:** The camelCase names match the module names, and the API test
  needs JSX for its query-client wrapper.

### I9. Keep late lifecycle responses outside a cleared session

- **Decision:** Capture the original private lifecycle query at mutation
  start. Cache updates and invalidations require both the same query instance
  and its owning member's current session. Stop component-side reconciliation
  after unmount, including after an awaited preflight read.
- **Rationale:** Cancelling queries does not cancel a pending mutation.
  Delayed success and error responses reproduced private cache restoration
  after cleanup before this fix.
- **Rejected alternative:** Checking only the member ID can accept a response
  from an earlier session after that same member signs in again. Query
  identity also protects the cleanup boundary without introducing a global
  session-generation mechanism.

### I10. Restore the approved service-owned cumulative quantity decision

- **Decision:** Physical inputs remain bounded by their original purchased
  quantities; do not subtract previous requests or hide the form based on
  a browser-calculated remainder. The server decides cumulative eligibility.
- **Rationale:** The original implementation drifted from the plan's explicit
  no-client-eligibility rule. Prior-return and delivered mixed-line tests now
  prove that only physical quantities are sent and server rejection is shown.
- **Rejected alternative:** Duplicating the active/accepted-return rules in
  the UI. A stale response cannot establish current eligibility.

### I11. Refresh current progress explicitly without polling

- **Decision:** A keyboard-operable "Refresh order progress" control
  invalidates only the member/order prefix, covering order, cancellation,
  and returns. Errors and loading remain visible; a recoverable order-read
  failure preserves the snapshot and mounted draft. A not-found order still
  uses the non-disclosing error view.
- **Rationale:** Existing global `refetchOnWindowFocus: false` is preserved
  rather than changing unrelated queries. Component tests cover later
  refunds, no write on refresh, draft preservation, and an error; the real
  partial-return journey now refreshes without reloading.

### I12. Preserve F-007 payload deduplication

- **Decision:** Withdraw the initial T020 proposal to distinguish identical
  payloads as different returns; retain the existing matching semantics.
- **Rationale:** The service intentionally replays the same canonical
  member/order/reason/sorted-lines fingerprint across keys, including an
  existing rejected request. See `OrderReturnService.request` and F-007
  plan's idempotency decision. No recovery-model or API change is warranted.

### Verification correction: genuinely partial return and native bounds

The initial browser fixture purchased one physical unit and requested one,
so it did not establish a partial return despite the scenario's name.
Physical lifecycle fixtures now purchase two units; the scenario asserts
that one requested unit is strictly less than the purchased quantity.
The keyboard journey also checks native Chromium rejection of `3` and `1.5`
with no review and no return POST. These replace the earlier component-only
limitation; they do not change the eligibility contract.
