# Implementation Plan

## Phase 1: Setup

## Phase 2: Foundational

- [x] T001 [P] Add focused tests for cancellation and return recovery variants in `frontend/src/shared/api/recovery.test.ts`; verify supported enums, UUIDs, integer quantity `minimum: 1`, `maximum: 2147483647`, same-key unchanged payloads, member isolation, unknown-field rejection, cleanup, and surfaced storage failures.
- [x] T002 Extend the existing validated, member-scoped `RecoveryOperation` union in `frontend/src/shared/api/recovery.ts` with cancellation `{ kind, key, orderId }` and return `{ kind, key, orderId, reason, lines }`; validate UUIDs, supported reason values, `1`–`100` lines, and integer quantities from `1` to `2147483647`, preserve existing operation behavior, and reject changed payloads or unsupported fields.
- [x] T003 [P] Add typed-query/mutation tests in `frontend/src/features/orders/orderLifecycleApi.test.ts` for the existing F-007 paths, member/order private query keys, cancellation absence after owner-order success, return-list empty state, idempotency header propagation, and order-query invalidation.
- [x] T004 Implement typed cancellation/return reads and writes in `frontend/src/features/orders/orderLifecycleApi.ts` using the shared API client and generated OpenAPI types; mark lifecycle queries private, keep automatic mutation retries disabled, preserve existing structured idempotency-header serialization, and invalidate the affected member order-query prefix after success.

**Checkpoint**: Recovery parsing and API integration are independently tested;
all user-story work can use the shared typed operations.

## Phase 3: User Story 1 - Cancel an eligible order (Priority: P1) 🎯 MVP

**Goal**: Let the owner explicitly confirm cancellation, see separate order
and refund outcomes, and recover safely from a rejected or uncertain result.

**Independent Test**: Use an owner-visible confirmed order; verify confirmed
cancellation and refund progress, server rejection without false success, and
response-loss/reload reconciliation using one unchanged idempotency intent.

### Tests for User Story 1

- [x] T005 [P] [US1] Add cancellation panel tests in `frontend/src/features/orders/order-lifecycle.test.tsx` for explicit confirmation, duplicate-submit blocking, all refund statuses `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, and `SUCCEEDED`, rejected outcomes, preserved uncertain intent, and unchanged order/address/item/price snapshots after acceptance.
  _Requirements: 1_
- [x] T006 [P] [US1] Add integrated cancellation and privacy journeys in `frontend/e2e/order-lifecycle.spec.ts` plus run-owned operations-account setup in `frontend/e2e/fixtures.ts`; assert guests are redirected to `/sign-in` without private details and non-owner reads disclose no order/cancellation/return/address/refund data, create separate confirmed orders for immediate success and response-loss recovery plus a shipped order for rejection, and compare the order snapshot before/after accepted cancellation. Before any role grant or operations call, fail closed unless `frontend/e2e/.state/run.json` has the active `RunId` and exact `ContainerName` `bw-e2e-<RunId>` and `podman inspect` confirms that container is running. Then use `route.fetch()` followed by a dropped response to verify reload reconciliation creates no duplicate or false success.
  _Requirements: 1_

### Implementation for User Story 1

- [x] T007 [US1] Implement owner-visible cancellation confirmation and progress in `frontend/src/features/orders/OrderLifecyclePanel.tsx` and mount it from `frontend/src/features/orders/OrderDetailPage.tsx`; offer the action only for a confirmed order, leave the 48-hour decision to F-007, persist before POST, reconcile before same-key retry, and refresh authoritative order/cancellation data.
  _Requirements: 1_
- [x] T008 [US1] Run the focused cancellation component, recovery, and integrated browser scenarios from `frontend/package.json`; preserve existing pending-payment recovery and Buy Again behavior in `frontend/src/features/orders/OrderDetailPage.tsx`, and record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.
  _Requirements: 1_

**Checkpoint**: US1 is independently usable and verified before return work
begins.

## Phase 4: User Story 2 - Request and follow an eligible return (Priority: P2)

**Goal**: Allow an owner to review supported physical-item return selections
and follow the service-provided return shipment and refund progress.

**Independent Test**: Use a delivered order with physical and digital lines;
submit a supported partial physical return, then verify its returned
instructions/status and later progress. Also verify server rejection and
uncertain-result reconciliation.

### Tests for User Story 2

- [x] T009 [P] [US2] Add return form/progress tests in `frontend/src/features/orders/order-lifecycle.test.tsx`; parameterize all supported reasons `DAMAGED`, `DEFECTIVE`, and `INCORRECT`, require `1`–`2147483647` whole-number quantities no greater than the original physical line quantity, submit `1`–`100` selected lines, exclude digital lines, cover return statuses `REQUESTED`, `IN_TRANSIT`, `RECEIVED`, `ACCEPTED`, `REJECTED`, `REFUND_PENDING`, `REFUNDED`, shipment statuses `INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, `CLOSED`, and refund statuses `NOT_STARTED`, `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; render nullable `cashRefundAmount`/`pointsRecredited` as unavailable rather than zero and assert original snapshots remain unchanged after acceptance.
  _Requirements: 2_
- [x] T010 [P] [US2] Add integrated partial-return, rejection, and uncertain-reload scenarios in `frontend/e2e/order-lifecycle.spec.ts`; establish delivered state through existing F-007 operations routes using the dedicated test identity in the run-owned E2E database only. Before any role grant or operations call, fail closed unless `frontend/e2e/.state/run.json` has the active `RunId` and exact `ContainerName` `bw-e2e-<RunId>` and `podman inspect` confirms that container is running. Verify guest/non-owner return reads disclose no private details and the customer UI exposes no operational shipment/return-decision controls; use `route.fetch()` followed by a dropped response to test reconciliation without adding production role provisioning or customer-facing staff controls.
  _Requirements: 2_

### Implementation for User Story 2

- [x] T011 [US2] Implement return selection, review, same-key submission/reconciliation, and per-return shipment/refund progress in `frontend/src/features/orders/OrderLifecyclePanel.tsx`; send only supported reason and physical `{ bookFormatId, quantity }` lines, and display only service-supplied instructions, statuses, amounts, and points.
  _Requirements: 2_
- [x] T012 [US2] Run focused return/recovery tests and the partial-return browser scenarios from `frontend/package.json`; verify service rejection and uncertain responses never appear as accepted, and record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.
  _Requirements: 2_

**Checkpoint**: US2 is independently testable for partial physical returns,
rejections, retries, and separate shipment/refund progress.

## Phase 5: User Story 3 - Understand shipment progress (Priority: P2)

**Goal**: Present customer-readable confirmed, shipped, delivered, and
cancelled states while preserving status history and estimate disclaimers.

**Independent Test**: Review confirmed, shipped, delivered, and digital-only
orders; verify readable order status, unchanged timeline, approximate estimate
wording, and no fabricated shipment details or dates.

### Tests for User Story 3

- [x] T013 [P] [US3] Add status, timeline, estimate, and digital-only presentation tests in `frontend/src/features/orders/order-lifecycle.test.tsx`; assert the customer labels in `specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md` match each service state and no delivery estimate is fabricated when the service omits it.
  _Requirements: 3_
- [x] T014 [P] [US3] Add browser scenarios for confirmed, shipped, delivered, and digital-only order presentation in `frontend/e2e/order-lifecycle.spec.ts`; use only run-owned fixture data and assert no carrier, tracking, or operational shipment/return-decision control is shown.
  _Requirements: 3_

### Implementation for User Story 3

- [x] T015 [US3] Update customer-facing status labels and preserve the existing timeline/estimate disclosure in `frontend/src/features/orders/OrderHistoryPage.tsx`, `frontend/src/features/orders/OrderDetailPage.tsx`, and `frontend/src/features/orders/StatusHistory.tsx`; keep original order, address, price, payment, and line snapshots unchanged.
  _Requirements: 3_
- [x] T016 [US3] Run the focused status/accessibility tests and browser scenarios from `frontend/package.json`; verify keyboard operation and the configured axe checks, then record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.
  _Requirements: 3_

**Checkpoint**: US3 is independently testable without relying on fabricated
carrier events or delivery promises.

## Phase 6: Polish & Cross-Cutting Concerns

- [x] T017 Update `specs/011-customer-order-lifecycle-ui/quickstart.md` with the final focused test selectors and exact validation commands used for this implementation; keep unrun checks explicitly marked as not run.
- [x] T018 Run the complete feature-focused tests plus `npm run typecheck`, `npm run lint`, `npm run build`, and the customer lifecycle Playwright scenarios from `frontend/package.json`; record exact commands/results and map every FR/SC row below to test or browser evidence in `specs/011-customer-order-lifecycle-ui/tasks.md`.
- [x] T019 Review the final changes against `specs/011-customer-order-lifecycle-ui/spec.md`, `specs/011-customer-order-lifecycle-ui/plan.md`, and `specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md`; confirm no backend/API, production staff, carrier, deployment, or unrelated F-009 scope was introduced, run `graphify update .` locally after source changes (AST-only; no external extraction or publishing), and record remaining gaps in this file.

## Phase 7: Convergence

- [x] T020 Withdrawn after tracing F-007 fingerprint replay; no application change. The original concern was that equal reason/quantities could suppress a new intent, but the service intentionally defines those payloads as one request even across keys. Preserve that behavior per FR-008 and the existing-service boundary; see the correction below.
- [x] T021 HIGH: Prevent late lifecycle mutation callbacks in `frontend/src/features/orders/orderLifecycleApi.ts` from restoring private data after session cleanup; add delayed-response tests in `orderLifecycleApi.test.tsx` or the existing provider tests. Both `onSuccess` callbacks unconditionally call `setQueryData`, while `clearPrivateQueries` only cancels/removes queries and does not stop these mutations. A late success can recreate a removed query without its `private` metadata. Use the existing session boundary to suppress stale-session cache writes and follow-up reads, keep any surviving lifecycle cache entries private, and verify cancellation/return responses arriving after sign-out, session expiry, and a different-member sign-in do not repopulate the previous member's cache or recovery state per FR-001, FR-012, SC-006, the session-expiry edge case, and plan decisions 2 and 4 (partial).
- [x] T022 MEDIUM: Remove the browser-owned cumulative return-availability decision in `frontend/src/features/orders/OrderLifecyclePanel.tsx` and reconcile affected tests/evidence. `remainingQuantity` subtracts non-rejected requested quantities, supplies the input maximum, disables lines, and hides the form as though the client had authoritative remaining eligibility. Preserve physical-line, supported-reason, whole-number, and original-purchased-quantity input bounds, but leave cumulative eligibility and acceptance to F-007 as approved; display explicit server rejection without changing snapshots. Cover an order with prior returns and a delivered mixed physical/digital order per FR-005, FR-006, US2/AC2, and plan Constitution Check "Money and business rules" / "No client eligibility calculations" (contradicts).
- [x] T023 MEDIUM: Provide the planned explicit, keyboard-accessible read-only refresh path for successful order/cancellation/return progress in the existing order-detail journey. The lifecycle refresh buttons currently appear only on query errors, and `createQueryClient` sets `refetchOnWindowFocus: false`, so an open successful view does not acquire later shipment/refund progress through the planned mechanisms. Keep refresh scoped to the owning member/order, surface loading/errors, preserve draft/recovery state and snapshots, and introduce neither polling nor a mutation. Verify a later service status appears after refresh with zero lifecycle POSTs per FR-007, FR-009, US2/AC4, US3/AC2, and plan decision 5 (partial).
- [x] T024 LOW: Reconcile `spec.md`, `plan.md`, `research.md`, `quickstart.md`, and this task verification table after the convergence fixes and their actual checks. The spec still says implementation is unapproved, the plan gate still awaits task generation, and planned test names differ from implemented files despite the completed implementation record. Preserve dated baseline and prior evidence, record only approvals established from the conversation/artifacts (leave reviewer acceptance pending when not established), document any explicitly approved recovery-design adjustment, and distinguish new verification from the existing 141-unit/37-browser results. Rerun directly affected checks, refresh the local AST graph after code changes, and run convergence again per T017-T019 and Constitution I/III/V artifact continuity and evidence requirements (contradicts).

### Assessment correction before implementation

### Convergence implementation record (2026-12-11)
