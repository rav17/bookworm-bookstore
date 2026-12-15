# Design Document

## Overview

Extend the existing signed-in order history and detail journey with customer
cancellation, return-request, shipment, and refund progress. Reuse the
existing typed OpenAPI client, owner-scoped order queries, member-scoped
recovery store, shared error/session handling, and F-007 customer endpoints.
The service remains authoritative for eligibility and all lifecycle/financial
outcomes; no backend, OpenAPI, schema, production staff, or carrier changes
are planned.

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-10 | **Spec**: [spec.md](requirements.md)

**Input**: Approved-for-planning specification from
`specs/011-customer-order-lifecycle-ui/spec.md`.

## Technical Context

**Language/Version**: TypeScript 5.9.3, React 19.3.1
**Primary Dependencies**: Vite 8.4.2, TanStack Query 5.108.7,
`openapi-fetch` 0.17.0, React Router 8.5.3; use existing dependencies only.
**Storage**: Existing PostgreSQL-backed F-007 service is the source of truth.
Persist only member-scoped request-recovery intent in the existing validated
browser recovery store; no database or schema change.
**Testing**: Vitest, Testing Library, MSW, Playwright, axe-core, existing
isolated PostgreSQL 18 E2E harness.
**Target Platform**: Existing responsive web storefront in supported modern
browsers.
**Project Type**: Brownfield full-stack application; this increment changes
the React/TypeScript frontend and its test fixtures only.
**Performance Goals**: No new numeric target; preserve existing order-page
loading behavior and do not add background polling.
**Constraints**: Reuse `/orders` and `/orders/:orderId`; use only existing
owner-authenticated F-007 APIs; preserve session/CSRF protections and
immutable purchase snapshots; no new production routes, dependencies, staff
screens, carrier integration, or deployment work. Do not calculate service
eligibility, refund values, points, or delivery estimates in the browser.

## Project Structure

### Documentation (this feature)

```text
specs/011-customer-order-lifecycle-ui/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── customer-ui.md
├── checklists/
│   └── requirements.md
└── tasks.md                 # Approved tasks and actual verification evidence
```

### Source Code (repository root)

```text
frontend/
├── src/
│   ├── features/orders/
│   │   ├── OrderDetailPage.tsx           # Existing page; mount lifecycle panels
│   │   ├── OrderLifecyclePanel.tsx        # Customer actions and progress
│   │   ├── orderLifecycleApi.ts           # Typed F-007 query/mutation integration
│   │   ├── orderLifecycle.test.tsx        # Focused customer UI behavior tests
│   │   ├── orderLifecycleApi.test.tsx     # Typed-query/mutation tests
│   │   ├── statusLabels.ts                # Shared customer state labels
│   │   └── statusLabels.test.ts           # Label coverage
│   └── shared/api/
│       ├── recovery.ts                    # Add minimal typed action intents
│       └── recovery.test.ts               # Validate/persist/remove action intents
└── e2e/
    ├── order-lifecycle.spec.ts            # Integrated customer journeys
    ├── fixtures.ts                        # Dedicated run-owned operations identity
    └── environment.ps1                    # Only if safe fixture setup needs extension
```

**Structure Decision**: Keep this as a frontend feature under the existing
orders package and share existing session, API, recovery, and test harness
infrastructure. The source tree reflects the implemented frontend files.
Backend structure and OpenAPI contracts remain unchanged.

## Constitution Check

*Gate before Phase 0: PASS. Re-check after Phase 1 below.*

Constitution Principle V is met: the bounded specification was approved
before planning. The user subsequently approved this plan, revised
tasks/analysis, and implementation in sequence. Finished-code acceptance and
publication are not implied by those authorizations.

The Constitution's required AI-codegen checklist in
`docs/engineering-standards.md` section 10 is applied:

| Checklist area | Plan result |
|---|---|
| Requirement traceability | PASS: customer behaviors map to FR-001–FR-012 and SC-001–SC-006 in the approved spec. |
| Contract-first/API structure | N/A for contract changes: F-007 already defines the required operations and generated TypeScript types. No contract or controller changes are planned. |
| Package/module boundaries | PASS: keep UI and query logic under `frontend/src/features/orders`; use shared API and recovery helpers, with no backend entity/repository access. |
| Persistence/migrations | N/A: no server persistence or schema changes. |
| Security/authorization | PASS: use authenticated owner-scoped APIs, existing CSRF/session handling, member-scoped private query keys, and no operational controls. Never infer ownership or eligibility from client input. |
| Money and business rules | PASS: render service-supplied values only; no client-supplied totals, role, owner, or status, and no client eligibility/refund calculations. |
| Idempotency and state transitions | PASS: persist a bounded intent before POST, use the same key and payload on retry, reconcile with owner reads, and keep the service state machine authoritative. |
| Secrets and sensitive data | PASS with browser-storage limitation recorded: persist no credentials, response body, address, payment data, or CSRF value; clear member operations on session end. |
| Error handling | PASS: preserve shared Problem Details/error presentation; rejected and uncertain outcomes must not produce success-shaped fallbacks. |
| Verification | PASS for plan: baseline focused order tests and typecheck passed before specification drafting; implementation tests are specified below and in `quickstart.md`. |
| Backend-only quality checks | N/A: no backend code changes; retain F-007 backend contract/security tests as existing coverage rather than changing them. |

No constitution deviation or new dependency is required.

## Constitution Check (post-design)

**PASS.** Phase 1 preserves the pre-design results. All server-side rules,
authorization, contract and migration checklist items are correctly retained
or marked N/A for a frontend-only increment. The design adds no external
dependency, staff product surface, optimistic state, or unapproved
specification scope. The known E2E-fixture isolation boundary and the
asynchronous nature of refund progress are explicitly included in the design
and verification criteria.

**Plan gate**: Completed before task generation. The user approved revised
tasks/analysis and implementation before source work began. Convergence
corrections restore this approved scope; they do not authorize backend
changes, deployment, publication, or diagram updates.

## Complexity Tracking

No constitution violations; no additional abstraction or dependency proposed.

## Research

### Customer Order Lifecycle UI: Brownfield Research

**Status**: Baseline research recorded on 2026-12-10; implementation and
convergence decisions appended on 2026-12-11. The existing-implementation
and baseline sections below describe the pre-change state, not today's UI.

#### Scope and compatibility

The approved roadmap ends with F-010. F-009 explicitly deferred
cancellation/return customer actions and detailed shipment/refund workflows
to follow-up increments. The selected scope is therefore documented as a
bounded F-009 increment, not as a new F-011 roadmap commitment.

The existing F-007 feature already implements the cancellation, return,
shipment-status, and approximate-estimate behavior. This increment is
customer-facing only; the F-007 plan explicitly excludes frontend UI from
its backend scope. No server API or schema addition is currently indicated.

#### Existing implementation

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

#### Baseline checks

Commands were run from `frontend/` before specification-only changes:

| Command | Result |
|---|---|
| `npm run test -- --run src/features/orders/orders.test.tsx` | Passed: 1 test file, 9 tests; 0 failures; 12.62 s. |
| `npm run typecheck` | Passed; exit code 0. |

No backend baseline was rerun because this scope introduces no backend
behavior and the existing F-007 implementation is outside the proposed
change. No browser journey for the new UI exists yet.

#### Decisions

##### 1. Extend the existing order-history/detail journeys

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

##### 2. Persist only the member-scoped action intent for safe retries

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

##### 3. Keep eligibility and financial calculations on the service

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

##### 4. Use a run-owned operations identity only for browser test setup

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

##### 5. Use reviewed UI confirmation and server-backed query state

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

#### Design constraints for planning

- Treat server responses as authoritative; do not calculate cancellation or
  return eligibility, refunds, points, or shipping estimates in the browser.
- Preserve owner-scoped query keys, private cache/session handling, CSRF, and
  the shared user-facing error path.
- Reuse the order history/detail routes and immutable order snapshots.
- Distinguish cancellation/return/refund/shipment states rather than
  collapsing them into one status.
- Do not expose the F-007 operations-only shipment or return-decision actions.
- Do not modify the F-010 basket-count observation as part of this scope.

#### Known limitations and verification dependencies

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

#### Implementation decisions and deviations (2026-12-11)

These choices were made within the approved frontend implementation scope.
They are recorded for finished-code review, which is not implied by scope
approval. Evidence is in [tasks.md](tasks.md#implementation-record-2026-12-11)
and its convergence implementation record.

##### I1. Use a dedicated run-owned book for lifecycle E2E orders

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

##### I2. Set return instructions only in the E2E backend

- **Decision:** Set `BOOKWORM_SHIPPING_RETURNINSTRUCTIONS`, which maps to
  `bookworm.shipping.return-instructions`, only in the run-owned backend
  environment.
- **Rationale:** Without this value, F-007 correctly fails closed and returns
  409 for return requests.
- **Rejected alternatives:**
  - A default in application configuration. That is a backend or production
    configuration change, which is outside this frontend scope.
  - Route-mocked returns. They would not test the real integration.

##### I3. Distinguish a pending result from an uncertain one

- **Decision:** The "not yet confirmed" notice appears only after an
  outcome is actually uncertain, not during the first in-flight submission.
- **Rationale:** The contract distinguishes pending from uncertain. The
  recovery record is written before the POST, so keying the notice on that
  record falsely warned during a normal submission.
- **Rejected alternative:** Showing the notice whenever a recovery record
  exists.

##### I4. Move focus explicitly when a lifecycle step replaces its control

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

##### I5. Keep customer labels in a separate mapping module

- **Decision:** Add `statusLabels.ts` and `statusLabels.test.ts`, which were
  not in the plan's file tree, for the T015 labels.
- **Consequence:** Existing raw-enum test assertions were updated to the
  contract labels: `buy-again.test.tsx` and `e2e/orders-buy-again.spec.ts`.
- **Rationale:** Order history, order detail, and the lifecycle panel share
  one label table, so they cannot drift apart.

##### I6. Omit null refund amounts and points

- **Decision:** A null `cashRefundAmount` or `pointsRecredited` is omitted
  rather than labelled "unavailable". The refund status is always shown.
- **Rationale:** This follows the contract ("only supplied amounts/points";
  never zero) and spec US2 scenario 5. T009's "unavailable" wording is met by
  showing no value at all, rather than an invented one.

##### I7. Prompt guests to sign in instead of redirecting

- **Decision:** A guest on an order route sees the existing F-009 prompt,
  "Sign in to view your order", with a `/sign-in` link carrying `returnTo`.
  There is no automatic redirect.
- **Rationale:** This satisfies FR-001 ("directed to sign in") and keeps the
  existing convention unchanged.

##### I8. Test file names

- **Decision:** The tests live in `orderLifecycle.test.tsx` and
  `orderLifecycleApi.test.tsx`, not the planned `order-lifecycle.test.tsx`
  and `orderLifecycleApi.test.ts`.
- **Rationale:** The camelCase names match the module names, and the API test
  needs JSX for its query-client wrapper.

##### I9. Keep late lifecycle responses outside a cleared session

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

##### I10. Restore the approved service-owned cumulative quantity decision

- **Decision:** Physical inputs remain bounded by their original purchased
  quantities; do not subtract previous requests or hide the form based on
  a browser-calculated remainder. The server decides cumulative eligibility.
- **Rationale:** The original implementation drifted from the plan's explicit
  no-client-eligibility rule. Prior-return and delivered mixed-line tests now
  prove that only physical quantities are sent and server rejection is shown.
- **Rejected alternative:** Duplicating the active/accepted-return rules in
  the UI. A stale response cannot establish current eligibility.

##### I11. Refresh current progress explicitly without polling

- **Decision:** A keyboard-operable "Refresh order progress" control
  invalidates only the member/order prefix, covering order, cancellation,
  and returns. Errors and loading remain visible; a recoverable order-read
  failure preserves the snapshot and mounted draft. A not-found order still
  uses the non-disclosing error view.
- **Rationale:** Existing global `refetchOnWindowFocus: false` is preserved
  rather than changing unrelated queries. Component tests cover later
  refunds, no write on refresh, draft preservation, and an error; the real
  partial-return journey now refreshes without reloading.

##### I12. Preserve F-007 payload deduplication

- **Decision:** Withdraw the initial T020 proposal to distinguish identical
  payloads as different returns; retain the existing matching semantics.
- **Rationale:** The service intentionally replays the same canonical
  member/order/reason/sorted-lines fingerprint across keys, including an
  existing rejected request. See `OrderReturnService.request` and F-007
  plan's idempotency decision. No recovery-model or API change is warranted.

##### Verification correction: genuinely partial return and native bounds

The initial browser fixture purchased one physical unit and requested one,
so it did not establish a partial return despite the scenario's name.
Physical lifecycle fixtures now purchase two units; the scenario asserts
that one requested unit is strictly less than the purchased quantity.
The keyboard journey also checks native Chromium rejection of `3` and `1.5`
with no review and no return POST. These replace the earlier component-only
limitation; they do not change the eligibility contract.

## Data Models

### Customer Order Lifecycle UI: Client Data Model

This design reuses the service-owned F-007 models. It introduces no database
entity, migration, or public API schema.

#### Existing service models

| Model | Source | Client use |
|---|---|---|
| `Order` | OpenAPI `components/schemas/Order` | Existing immutable purchase snapshot, owner-visible order status/history, physical/digital line classification, optional approximate delivery date. |
| `OrderCancellation` | OpenAPI `components/schemas/OrderCancellation` | Accepted cancellation state and separate refund status, amount, and currency. |
| `OrderReturnPage` | OpenAPI `components/schemas/OrderReturnPage` | List of the owner's return requests; an empty `items` list means there is no return request to display. |
| `OrderReturn` | OpenAPI `components/schemas/OrderReturn` | Reason, requested/accepted quantities, return status, optional shipment progress, instructions, nullable refund amount/points, and refund status. |

The OpenAPI-generated TypeScript schema remains the source of client types.
Do not duplicate these service response structures in feature-local types.

#### Client-only view state

##### Return draft

- `reason`: one of `DAMAGED`, `DEFECTIVE`, or `INCORRECT`.
- `lines`: selected order line IDs (`bookFormatId`) and requested whole-number
  quantities.
- Draft validity requires at least one selected physical line and a quantity
  from 1 through that line's original purchased quantity.
- Draft values are not an eligibility decision. The service validates
  delivery date, cumulative prior returns, and current returnability.

##### Recovery intent

Add discriminated variants to the existing `RecoveryOperation` union:

- Cancellation: `kind`, UUID `key`, UUID `orderId`.
- Return: `kind`, UUID `key`, UUID `orderId`, supported `reason`, and
  `{ bookFormatId, quantity }[]`.

Keep the existing versioned store and member identity boundary. Validate
allowed fields and value ranges; do not store API responses, full order data,
address/contact data, credentials, CSRF values, free-text notes, or payment
details. The same key cannot be associated with changed instructions. Remove
the operation after a definitive server outcome or existing session cleanup.

#### State and validation rules

1. The authenticated member's existing order query must succeed before
   lifecycle data is displayed or action recovery is attempted.
2. Cancellation submission has no request body; it uses the stored key. A
   cancellation read returning 404 after a successful owner order read is
   treated as no cancellation yet. Other read failures are visible and keep
   any recovery operation intact.
3. Return submission requires a supported reason and one or more valid
   physical lines. Digital lines are excluded from selectable quantities.
4. `Order.status`, cancellation/return status, shipment status, and refund
   status remain separate dimensions. No status is inferred from another.
5. Null or missing amounts/points/estimates remain unavailable or pending;
   they are not rendered as zero.
6. The server owns cancellation/return eligibility, cumulative quantities,
   acceptance, delivery estimate, refund math, and points re-credit.

#### Lifecycle transitions

For either write:

`idle → review → intent persisted → POST → authoritative response → refresh`

If the POST result is uncertain:

`POST uncertain → preserve exact intent → owner-scoped GET →`

- existing server operation found: render it and remove the saved intent;
- no operation found: offer retry with the exact same key and payload;
- read failed: keep intent and show an explicit reconciliation error.

A definitive service rejection is not success; refresh the order and present
the service error without fabricating a cancellation, return, refund, or
shipment result.

## Interfaces

### specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md

#### Customer Order Lifecycle UI Contract

##### Routes and access

- `/orders`: retain the signed-in member's paginated order history and add
  customer-friendly order-status labels without changing the existing
  snapshot or route behavior.
- `/orders/:orderId`: retain the current order detail and immutable purchase
  snapshot; add lifecycle action/progress panels for the authenticated owner.
- Guests are directed to sign in before private order data is fetched or
  displayed. Missing and non-owned orders use the existing non-disclosing
  not-found behavior.
- Guest and non-owner attempts must reveal no order, address, cancellation,
  return, shipment, or refund details.

No new route, backend endpoint, or staff-facing UI is introduced.

##### Customer-facing status labels

Keep the service enum as the source of truth and render these concise labels:

| Service state | Customer label |
|---|---|
| `PENDING_PAYMENT` | Payment pending |
| `CONFIRMED` | Confirmed |
| `SHIPPED` | Shipped |
| `DELIVERED` | Delivered |
| `CANCELLED` | Cancelled |
| `EXPIRED` | Payment window expired |
| Return `REQUESTED` | Return requested |
| Return `IN_TRANSIT` | Return in transit |
| Return `RECEIVED` | Return received |
| Return `ACCEPTED` | Return accepted |
| Return `REJECTED` | Return not accepted |
| Return `REFUND_PENDING` | Refund pending |
| Return `REFUNDED` | Refund completed |
| Refund `NOT_STARTED` | Refund not started |
| Refund `NOT_REQUIRED` | No refund required |
| Refund `PENDING` | Refund pending |
| Refund `PROCESSING` | Refund processing |
| Refund `UNKNOWN` | Refund outcome not confirmed |
| Refund `FAILED` | Refund failed |
| Refund `SUCCEEDED` | Refund completed |

For return-shipment status, use “Instructions issued”, “Return in transit”,
“Return received”, and “Return shipment closed” for
`INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, and `CLOSED`, respectively.
Do not collapse the return status, return-shipment status, and refund status
into one label.

##### Existing service boundary

Use the shared authenticated API client and existing generated types:

| Purpose | Existing operation |
|---|---|
| Read owner order | `GET /api/v1/orders/{orderId}` |
| Read cancellation/refund | `GET /api/v1/orders/{orderId}/cancellation` |
| Request cancellation | `POST /api/v1/orders/{orderId}/cancellation` with the existing `Idempotency-Key`; no body |
| Read returns/shipment/refund | `GET /api/v1/orders/{orderId}/returns` |
| Request return | `POST /api/v1/orders/{orderId}/returns` with the existing `Idempotency-Key` and `reason` plus line quantities |

Operations endpoints for outbound shipment, return shipment, and return
decisions are test setup only and must never be exposed as customer controls.

##### User interaction contract

###### Cancellation

- Offer the action for a confirmed order without calculating the 48-hour
  eligibility window. The server remains authoritative and may reject it.
- Require a separate, clearly labelled confirmation before POST.
- Disable duplicate submission while the request is pending.
- Show the accepted order cancellation separately from refund state and
  service-supplied refund amount.
- On rejection, refresh order state and show an explicit non-success error.
- On uncertain outcome, retain the exact idempotency key, reconcile through
  the owner cancellation read, and retry only with the same key if no result
  is found.

###### Returns

- Present a return request only for a delivered order with physical lines;
  the service still decides the 7-day window and cumulative eligibility.
- Allow only the service's supported reasons and whole-number physical line
  quantities within the original quantity.
- Present a review of reason and selected quantities before submission.
- Show each returned request's status, available shipment status and
  instructions, refund status, and only supplied amounts/points.
- Keep order, return-shipment, and refund progress distinct. Do not show
  null/missing amounts as zero.
- Reconcile uncertain submission through the return list before offering a
  same-key retry.

###### Shipment and preserved detail

- Retain the current estimate disclaimer (“this is an estimate, not a
  guarantee”) and status history.
- Show no fabricated carrier, tracking reference, date, shipment event, or
  delivery promise. Digital-only orders have no physical shipment estimate.
- Keep purchased titles, formats, quantities, original prices, totals,
  address snapshot, payment history, and prior behavior unchanged.

##### Loading and accessibility behavior

- Use the current order loading, error, and non-disclosing not-found
  conventions.
- Use semantic headings, labelled controls/fieldsets, associated field
  errors, keyboard-operable confirmation/review controls, and announced
  result/error status regions.
- Do not use a modal `aria-modal` pattern unless the implementation genuinely
  makes the background inert and provides correct focus management.
- The service response is the only success state; no optimistic state
  mutation or success toast before reconciliation.

## Testing Strategy

### Verification Strategy

- **Unit/component (Vitest + Testing Library + MSW)**: confirmation and
  review steps; supported reasons and physical whole-number quantity limits;
  no action for non-applicable status/digital-only line; accessible validation
  and error/status announcements; separate order, shipment, return, and refund
  states; missing values shown as unavailable rather than zero.
- **Recovery tests**: accepted shape/version, same key and identical payload
  only, member isolation, malformed/unknown field rejection, removal on
  session end, and storage failure surfaced to the user.
- **API/query tests**: owner-scoped member/order keys, private query metadata,
  expected cancellation absence versus real API errors, successful writes
  invalidating the relevant order prefix, no optimistic or automatic
  duplicate write.
- **Integrated browser tests**: confirmed, shipped, delivered, digital-only,
  and ineligible order scenarios in the disposable PostgreSQL harness;
  successful and rejected actions; lost-response/reload reconciliation;
  partial physical return; distinct shipment/refund states; unauthenticated
  and non-owner privacy; accessible keyboard flows and axe checks.
- **Regression**: existing order-history/detail, payment recovery, Buy Again,
  session privacy, frontend typecheck, lint, and production build must remain
  green. Do not alter unrelated F-009 work or the separately tracked basket
  count observation.

### Customer Order Lifecycle UI: Validation Guide

This guide lists the commands used to validate the implementation. The
results recorded on 2026-12-11 are actual runs against the final F-011 code.
The acceptance mapping is in the verification table of
[tasks.md](tasks.md#acceptance-verification-table).

#### Prerequisites

- Windows PowerShell, Node.js version allowed by `frontend/package.json`, npm,
  Java/Maven Wrapper, and Podman with its supported machine running.
- Do not use a shared or production database. The Playwright global setup
  creates a run-owned PostgreSQL 18 container and a run-owned backend on
  loopback; global teardown removes those resources.
- Before granting test-only ADMIN authority or calling operations routes, the
  fixture must verify `frontend/e2e/.state/run.json` matches the active run ID
  and exact `bw-e2e-<RunId>` container name, then confirm that container is
  running. Fail closed on any mismatch.
- Run all Node commands from `frontend\`.
- Before a Playwright run, confirm that `frontend\e2e\.state\run.json` does not
  exist and that ports 8080 and 5173 have no listener. A stale state file
  means an earlier run did not tear down cleanly.
- The run-owned backend receives `BOOKWORM_SHIPPING_RETURNINSTRUCTIONS` from
  `frontend/e2e/environment.ps1`. Without it, F-007 rejects return requests
  with 409 (fail closed). The value is test-only text, not production
  configuration.

#### Focused unit and component checks

```powershell
Set-Location frontend
npm run test -- --run src/features/orders/orderLifecycle.test.tsx src/features/orders/orderLifecycleApi.test.tsx src/features/orders/orders.test.tsx src/features/orders/statusLabels.test.ts src/shared/api/recovery.test.ts
```

Covers cancellation confirmation, duplicate-submit blocking, every refund,
return, and return-shipment state, all three return reasons, invalid
(over-quantity and fractional) return quantities, uncertain-outcome
reconciliation with the saved key, keyboard focus after each step change,
owner-scoped API reads and writes, recovery-record validation, status labels,
and the absence of invented delivery dates.

Result after convergence corrections (2026-12-11): **passed**. Test Files
5 passed (5); Tests 82 passed (82). This includes delayed lifecycle responses
after session cleanup, mixed physical/digital lines with prior returns, and
read-only progress refresh with preserved review state and visible errors.

#### Full unit regression

```powershell
Set-Location frontend
npm run test -- --run
```

Result after convergence corrections (2026-12-11): **passed**. Test Files
18 passed (18); Tests 149 passed (149).

#### Static and production checks

```powershell
Set-Location frontend
npm run typecheck
npm run lint
npm run build
```

Result (2026-12-11): all three **passed** with exit code 0. Vite printed
`✓ built in 780ms`.

#### Integrated browser scenarios

```powershell
Set-Location frontend
npm run e2e -- --grep "customer order lifecycle"
```

These nine journeys in `frontend/e2e/order-lifecycle.spec.ts` run in the
run-owned environment:

- Confirmed, shipped, delivered, and digital-only presentation, with no
  invented tracking.
- Explicit-confirmation cancellation with snapshot comparison.
- Dropped-response reconciliation for cancellation and for returns.
- Service-rejected cancellation and return.
- Partial physical return (one of two purchased units) with separate
  shipment and refund progress, updated using "Refresh order progress".
- Guest and non-owner privacy.
- A keyboard-only cancellation-and-return journey with axe checks and native
  Chromium rejection of excessive (`3`) and fractional (`1.5`) quantities.

The operations identity used to advance shipments exists only in that
isolated run.

Original focused result (2026-12-11, before convergence corrections):
**passed**, 9 passed (2.1m). All nine updated journeys also passed in the final
full browser regression below. The keyboard/axe journey
logged `[F-011 axe] <state>: 0 serious/critical, 0 total` for seven states:
cancellation-available, cancellation-confirmation, cancellation-accepted,
return-form, return-validation-error, return-review, and return-progress.

#### Full browser regression

```powershell
Set-Location frontend
npm run e2e
```

This command verifies that the F-011 status labels and shared fixtures do not
regress the other Playwright specs.

Final result (2026-12-11): **passed**, 37 passed (4.2m), across eight spec files.
The same run logged `0 serious/critical, 0 total` for all seven `[F-011 axe]`
states and all 35 existing `[T041 axe]` states, including `order-detail`,
which now contains the lifecycle panel. Teardown printed `Stopped backend
PID 29072 and removed the isolated PostgreSQL container.`

The first convergence regression attempt had 33 passes, two failures and
two not run: the new refresh announcement made an existing broad status
locator ambiguous, and subsequent fixture setup failed after the worker
restart. Narrowing the assertion to "Current status:" fixed the introduced
selector conflict; the full isolated rerun passed without changing privacy
fixtures. After teardown, no E2E state file or port 8080/5173 listener remained.

#### Using lifecycle progress

Open **Orders**, choose an owned order, and use the separate confirmation
or return review before submitting. Return quantities apply only to
physical lines; the backend decides timing and cumulative eligibility.
Choose **Refresh order progress** to read later shipment or refund state
without resubmitting the action. An uncertain submission keeps the saved
intent for server reconciliation rather than inventing a success.

#### Not run

- Browsers other than Chromium. The Playwright configuration defines only a
  Chromium project.
- Manual screen-reader review. The keyboard flow and automated axe checks
  do not replace an assistive-technology walkthrough.
- Production-like or deployed environments. Deployment is out of scope.

#### Acceptance evidence

Each FR/SC row in the feature task verification table links to the
assertions or browser scenarios above. A successful build alone does not
verify service authorization, idempotent reconciliation, privacy, or
accessible interaction.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Customer Order Lifecycle UI

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-10
**Feature**: [spec.md](requirements.md)

##### Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

##### Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

##### Notes

- This is a self-review of specification quality, not approval to implement.
- The user approved this specification for planning only; implementation requires a later approval gate.

## Unmapped Content

### Design and Integration

1. **Order detail remains the entry point.** Keep the existing guest sign-in prompt and return link,
   owner-scoped `useMemberOrder`, the immutable order/address/price snapshot,
   `StatusHistory`, approximate estimate disclaimer, pending-payment recovery,
   and Buy Again behavior. Add customer lifecycle panels only where the
   service-returned order state and lines make those panels relevant.
2. **Use typed owner-scoped reads.** Add query options for cancellation and
   return progress under member/order query keys and `meta: { private: true }`.
   Cancellation `404` is interpreted as no cancellation only after the
   existing owner-scoped order read succeeds; other failures use the shared
   error path. Returns use the existing page response, including an empty
   `items` array.
3. **Use a deliberate review step.** Cancellation requires a separate
   confirmation action. Return selection is reviewed before submission and
   includes the selected supported reason and physical line quantities.
   Use semantic headings, labels, fieldsets, inline validation, and status or
   alert regions consistent with existing form patterns. Do not add a modal
   library.
4. **Preserve exactly-once user intent across uncertainty.** Extend
   `RecoveryOperation` with bounded cancellation and return variants. Save
   before POST; cancellation retains its key/order ID, and return additionally
   retains its enum reason and selected `{ bookFormatId, quantity }` lines.
   On uncertain outcomes, first re-read lifecycle state. If not found yet,
   allow retry only with the same stored key and unchanged payload. Keep the
   intent when the reconciliation read fails. Remove it only after a
   definitive accepted or rejected outcome has been reconciled. Use the
   existing session-end cleanup and unknown-field validation.
5. **Keep cache and presentation server-backed.** Do not optimistically
   change status or financial data. After successful writes, await invalidation
   of the member's order query prefix so history, order detail, and lifecycle
   panels re-read authoritative state. Do not add automatic polling; page
   entry/refocus and an explicit refresh affordance are sufficient for later
   progress review. The implementation uses an explicit "Refresh order
   progress" control scoped to the member/order query prefix; the shared
   refocus-refresh setting remains disabled. A failed refresh retains
   snapshots and draft state unless the order is no longer accessible.
   Mutation callbacks may update only the original private query while its
   owning session remains current; late results after cleanup are ignored.
6. **Keep staff operations outside the product UI.** The Playwright setup may
   register a dedicated disposable test account, grant it the existing
   `ADMIN` role only in the run-owned E2E database, and call F-007 operations
   APIs to establish shipped/delivered/accepted test states. It must validate
   the generated `bw-e2e-<runId>` container identity and must not add
   production account provisioning or expose staff controls to customers.
