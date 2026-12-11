# Tasks: Customer Order Lifecycle UI

**Input**: Design documents from
`specs/011-customer-order-lifecycle-ui/`

**Prerequisites**: Approved `spec.md` and `plan.md`; `research.md`,
`data-model.md`, `contracts/customer-ui.md`, and `quickstart.md`.

**Tests**: Included because the specification defines independent and
acceptance scenarios for cancellation, returns, shipment progress, and
uncertain outcomes.

**Organization**: Tasks are grouped by user story. Implementation was approved
and all tasks are complete; see the
[implementation record](#implementation-record-2026-12-11) for the evidence.

## Phase 1: Setup

**Purpose**: Project initialization.

No setup tasks are needed. The existing frontend, test runners, generated
OpenAPI types, and isolated Playwright environment are already configured.
Do not add dependencies or initialize another project.

---

## Phase 2: Foundational

**Purpose**: Shared recovery and API integration required by the user stories.

- [X] T001 [P] Add focused tests for cancellation and return recovery variants in `frontend/src/shared/api/recovery.test.ts`; verify supported enums, UUIDs, integer quantity `minimum: 1`, `maximum: 2147483647`, same-key unchanged payloads, member isolation, unknown-field rejection, cleanup, and surfaced storage failures.
- [X] T002 Extend the existing validated, member-scoped `RecoveryOperation` union in `frontend/src/shared/api/recovery.ts` with cancellation `{ kind, key, orderId }` and return `{ kind, key, orderId, reason, lines }`; validate UUIDs, supported reason values, `1`–`100` lines, and integer quantities from `1` to `2147483647`, preserve existing operation behavior, and reject changed payloads or unsupported fields.
- [X] T003 [P] Add typed-query/mutation tests in `frontend/src/features/orders/orderLifecycleApi.test.ts` for the existing F-007 paths, member/order private query keys, cancellation absence after owner-order success, return-list empty state, idempotency header propagation, and order-query invalidation.
- [X] T004 Implement typed cancellation/return reads and writes in `frontend/src/features/orders/orderLifecycleApi.ts` using the shared API client and generated OpenAPI types; mark lifecycle queries private, keep automatic mutation retries disabled, preserve existing structured idempotency-header serialization, and invalidate the affected member order-query prefix after success.

**Checkpoint**: Recovery parsing and API integration are independently tested;
all user-story work can use the shared typed operations.

---

## Phase 3: User Story 1 - Cancel an eligible order (Priority: P1) 🎯 MVP

**Goal**: Let the owner explicitly confirm cancellation, see separate order
and refund outcomes, and recover safely from a rejected or uncertain result.

**Independent Test**: Use an owner-visible confirmed order; verify confirmed
cancellation and refund progress, server rejection without false success, and
response-loss/reload reconciliation using one unchanged idempotency intent.

### Tests for User Story 1

- [X] T005 [P] [US1] Add cancellation panel tests in `frontend/src/features/orders/order-lifecycle.test.tsx` for explicit confirmation, duplicate-submit blocking, all refund statuses `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, and `SUCCEEDED`, rejected outcomes, preserved uncertain intent, and unchanged order/address/item/price snapshots after acceptance.
- [X] T006 [P] [US1] Add integrated cancellation and privacy journeys in `frontend/e2e/order-lifecycle.spec.ts` plus run-owned operations-account setup in `frontend/e2e/fixtures.ts`; assert guests are redirected to `/sign-in` without private details and non-owner reads disclose no order/cancellation/return/address/refund data, create separate confirmed orders for immediate success and response-loss recovery plus a shipped order for rejection, and compare the order snapshot before/after accepted cancellation. Before any role grant or operations call, fail closed unless `frontend/e2e/.state/run.json` has the active `RunId` and exact `ContainerName` `bw-e2e-<RunId>` and `podman inspect` confirms that container is running. Then use `route.fetch()` followed by a dropped response to verify reload reconciliation creates no duplicate or false success.

### Implementation for User Story 1

- [X] T007 [US1] Implement owner-visible cancellation confirmation and progress in `frontend/src/features/orders/OrderLifecyclePanel.tsx` and mount it from `frontend/src/features/orders/OrderDetailPage.tsx`; offer the action only for a confirmed order, leave the 48-hour decision to F-007, persist before POST, reconcile before same-key retry, and refresh authoritative order/cancellation data.
- [X] T008 [US1] Run the focused cancellation component, recovery, and integrated browser scenarios from `frontend/package.json`; preserve existing pending-payment recovery and Buy Again behavior in `frontend/src/features/orders/OrderDetailPage.tsx`, and record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.

**Checkpoint**: US1 is independently usable and verified before return work
begins.

---

## Phase 4: User Story 2 - Request and follow an eligible return (Priority: P2)

**Goal**: Allow an owner to review supported physical-item return selections
and follow the service-provided return shipment and refund progress.

**Independent Test**: Use a delivered order with physical and digital lines;
submit a supported partial physical return, then verify its returned
instructions/status and later progress. Also verify server rejection and
uncertain-result reconciliation.

### Tests for User Story 2

- [X] T009 [P] [US2] Add return form/progress tests in `frontend/src/features/orders/order-lifecycle.test.tsx`; parameterize all supported reasons `DAMAGED`, `DEFECTIVE`, and `INCORRECT`, require `1`–`2147483647` whole-number quantities no greater than the original physical line quantity, submit `1`–`100` selected lines, exclude digital lines, cover return statuses `REQUESTED`, `IN_TRANSIT`, `RECEIVED`, `ACCEPTED`, `REJECTED`, `REFUND_PENDING`, `REFUNDED`, shipment statuses `INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, `CLOSED`, and refund statuses `NOT_STARTED`, `NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`; render nullable `cashRefundAmount`/`pointsRecredited` as unavailable rather than zero and assert original snapshots remain unchanged after acceptance.
- [X] T010 [P] [US2] Add integrated partial-return, rejection, and uncertain-reload scenarios in `frontend/e2e/order-lifecycle.spec.ts`; establish delivered state through existing F-007 operations routes using the dedicated test identity in the run-owned E2E database only. Before any role grant or operations call, fail closed unless `frontend/e2e/.state/run.json` has the active `RunId` and exact `ContainerName` `bw-e2e-<RunId>` and `podman inspect` confirms that container is running. Verify guest/non-owner return reads disclose no private details and the customer UI exposes no operational shipment/return-decision controls; use `route.fetch()` followed by a dropped response to test reconciliation without adding production role provisioning or customer-facing staff controls.

### Implementation for User Story 2

- [X] T011 [US2] Implement return selection, review, same-key submission/reconciliation, and per-return shipment/refund progress in `frontend/src/features/orders/OrderLifecyclePanel.tsx`; send only supported reason and physical `{ bookFormatId, quantity }` lines, and display only service-supplied instructions, statuses, amounts, and points.
- [X] T012 [US2] Run focused return/recovery tests and the partial-return browser scenarios from `frontend/package.json`; verify service rejection and uncertain responses never appear as accepted, and record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.

**Checkpoint**: US2 is independently testable for partial physical returns,
rejections, retries, and separate shipment/refund progress.

---

## Phase 5: User Story 3 - Understand shipment progress (Priority: P2)

**Goal**: Present customer-readable confirmed, shipped, delivered, and
cancelled states while preserving status history and estimate disclaimers.

**Independent Test**: Review confirmed, shipped, delivered, and digital-only
orders; verify readable order status, unchanged timeline, approximate estimate
wording, and no fabricated shipment details or dates.

### Tests for User Story 3

- [X] T013 [P] [US3] Add status, timeline, estimate, and digital-only presentation tests in `frontend/src/features/orders/order-lifecycle.test.tsx`; assert the customer labels in `specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md` match each service state and no delivery estimate is fabricated when the service omits it.
- [X] T014 [P] [US3] Add browser scenarios for confirmed, shipped, delivered, and digital-only order presentation in `frontend/e2e/order-lifecycle.spec.ts`; use only run-owned fixture data and assert no carrier, tracking, or operational shipment/return-decision control is shown.

### Implementation for User Story 3

- [X] T015 [US3] Update customer-facing status labels and preserve the existing timeline/estimate disclosure in `frontend/src/features/orders/OrderHistoryPage.tsx`, `frontend/src/features/orders/OrderDetailPage.tsx`, and `frontend/src/features/orders/StatusHistory.tsx`; keep original order, address, price, payment, and line snapshots unchanged.
- [X] T016 [US3] Run the focused status/accessibility tests and browser scenarios from `frontend/package.json`; verify keyboard operation and the configured axe checks, then record actual results in `specs/011-customer-order-lifecycle-ui/tasks.md`.

**Checkpoint**: US3 is independently testable without relying on fabricated
carrier events or delivery promises.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Verify the full increment and preserve auditable acceptance
evidence.

- [X] T017 Update `specs/011-customer-order-lifecycle-ui/quickstart.md` with the final focused test selectors and exact validation commands used for this implementation; keep unrun checks explicitly marked as not run.
- [X] T018 Run the complete feature-focused tests plus `npm run typecheck`, `npm run lint`, `npm run build`, and the customer lifecycle Playwright scenarios from `frontend/package.json`; record exact commands/results and map every FR/SC row below to test or browser evidence in `specs/011-customer-order-lifecycle-ui/tasks.md`.
- [X] T019 Review the final changes against `specs/011-customer-order-lifecycle-ui/spec.md`, `specs/011-customer-order-lifecycle-ui/plan.md`, and `specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md`; confirm no backend/API, production staff, carrier, deployment, or unrelated F-009 scope was introduced, run `graphify update .` locally after source changes (AST-only; no external extraction or publishing), and record remaining gaps in this file.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: No work is required; the project/test infrastructure
  already exists.
- **Foundational (Phase 2)**: Required before the user stories. T001 and T003
  can run in parallel; T002 follows T001 and T004 follows T003. T002 and T004
  can proceed in parallel once their respective tests exist.
- **US1 (Phase 3)**: Depends on the foundational recovery/API work.
- **US2 (Phase 4)**: Follows US1 because both stories extend the same order
  detail lifecycle panel and browser journey file.
- **US3 (Phase 5)**: Follows US2 because it updates the same order detail and
  status-history presentation used by the lifecycle panels.
- **Polish (Phase 6)**: Depends on all three user stories.

### Parallel opportunities

- Foundational test tasks T001 and T003 operate on separate test files.
- Within US1, T005 component tests and T006 browser tests use separate files.
- Within US2, T009 component tests and T010 browser tests/fixtures use
  separate files; inspect and preserve any existing E2E harness edits.
- Within US3, T013 component tests and T014 browser tests use separate files.
- No source tasks that edit `OrderDetailPage.tsx`,
  `OrderLifecyclePanel.tsx`, or `order-lifecycle.test.tsx` should run in
  parallel across stories.

### Dependency graph

```text
T001 → T002 ─┐
             ├→ US1 (T005/T006 → T007 → T008)
T003 → T004 ─┘                         ↓
                    US2 (T009/T010 → T011 → T012)
                                         ↓
                    US3 (T013/T014 → T015 → T016)
                                         ↓
                    Polish (T017 → T018 → T019)
```

## Parallel Example: Foundational Work

```text
Task: "Add recovery tests in frontend/src/shared/api/recovery.test.ts"
Task: "Add API integration tests in frontend/src/features/orders/orderLifecycleApi.test.ts"
```

After both test tasks are written, the two implementation tasks can proceed
in parallel because they modify distinct source files:

```text
Task: "Extend frontend/src/shared/api/recovery.ts"
Task: "Implement frontend/src/features/orders/orderLifecycleApi.ts"
```

## Parallel Example: User Story 1

```text
Task: "Add cancellation component tests in frontend/src/features/orders/order-lifecycle.test.tsx"
Task: "Add cancellation browser scenarios in frontend/e2e/order-lifecycle.spec.ts"
```

## Parallel Example: User Story 2

```text
Task: "Add return form/progress tests in frontend/src/features/orders/order-lifecycle.test.tsx"
Task: "Add integrated return scenarios in frontend/e2e/order-lifecycle.spec.ts"
```

## Parallel Example: User Story 3

```text
Task: "Add status/estimate component tests in frontend/src/features/orders/order-lifecycle.test.tsx"
Task: "Add shipment presentation browser scenarios in frontend/e2e/order-lifecycle.spec.ts"
```

## Implementation Strategy

### MVP First: User Story 1

1. Complete the recovery and API foundation.
2. Implement and independently verify cancellation confirmation, authoritative
   cancellation/refund status, and uncertain-response recovery.
3. Verify US1 independently, then continue with the remaining approved stories.

### Incremental delivery

1. Add US1 cancellation and verify it independently.
2. Add US2 partial returns and separate return-shipment/refund progress.
3. Add US3 customer-readable shipment/order status presentation.
4. Run cross-cutting regressions and complete the verification table.

## Acceptance Verification Table

The results below include the 2026-12-11 convergence corrections. The exact
commands and outputs are in the convergence implementation record below, the
[implementation record](#implementation-record-2026-12-11) and in
[quickstart.md](./quickstart.md).

Evidence keys used in the table:

- **Unit**: `frontend/src/features/orders/orderLifecycle.test.tsx`.
- **API**: `orderLifecycleApi.test.tsx`.
- **Labels**: `statusLabels.test.ts`.
- **Recovery**: `frontend/src/shared/api/recovery.test.ts`.
- **E2E**: `frontend/e2e/order-lifecycle.spec.ts`.

| Requirement / criterion | Task(s) | Test assertion or procedure | Result |
|---|---|---|---|
| FR-001, SC-006 | T006, T010, T021 | E2E `keeps guest and non-owner lifecycle reads private`: a guest sees the sign-in prompt without a title; a non-owner sees "Order not found", no address/title, and zero lifecycle reads. API absence checks remain owner-scoped. Three delayed-mutation API cases cover sign-out, expiry, and member change; two component cases cover expiry during return success/network failure, with no restored private query, follow-up read, or recovery data. | Passed: focused 82/82, lifecycle E2E 9/9 within full E2E 37/37 |
| FR-002 | T005–T007 | Unit `requires explicit cancellation confirmation and shows the server's separate refund outcome`: no POST before "Confirm cancellation", and the outcome comes from the response. Unit keyboard-focus test: "Keep this order" sends no POST. E2E `cancels a confirmed order only after explicit confirmation and preserves its snapshots`. | Passed |
| FR-003 | T005, T007–T008 | Unit `renders cancellation refund state %s separately` covers all six refund states (`NOT_REQUIRED`, `PENDING`, `PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`), each shown separately from the "Cancelled" order label (`renders order state CANCELLED in the detail view`). | Passed |
| FR-004, SC-001 | T005–T008 | Unit: `clears a definitively rejected cancellation without showing success`; `reconciles an uncertain cancellation and retries only with the saved key`; `blocks duplicate cancellation submissions while the first request is pending` (no uncertain notice while in flight). E2E: `shows the refreshed shipped state and a non-success error after cancellation rejection`; `reconciles an accepted cancellation after a dropped response and reload without a duplicate POST`. | Passed |
| FR-005, SC-003 | T009–T012, T022 | Unit reason cases cover DAMAGED, DEFECTIVE, and INCORRECT; invalid quantities cannot open review or POST. The delivered mixed-order case selects physical lines only. E2E now asserts 1 requested unit is less than 2 purchased units, rather than relying on the test name. The keyboard journey rejects 3 and 1.5 through native Chromium constraints with no return POST, and covers the zero-quantity alert. Service rejection remains explicit. | Passed |
| FR-006 | T009–T012, T022 | The quantity maximum is the original purchased quantity, with no frontend cumulative calculation. `leaves cumulative eligibility to the service for a delivered mixed order with prior returns` verifies prior requests do not reduce that input bound, only physical lines are sent, the service's rejection is visible, and snapshots stay unchanged. Null cash/points are omitted rather than zero. | Passed |
| FR-007, SC-004 | T009–T012, T023 | Unit state coverage: 7 return, 4 shipment, 7 refund states; label dimensions remain distinct. Refresh tests update later refund/order state without a POST, preserve the review/snapshots, and expose errors. The partial-return E2E advances trusted operations and reads the new progress through the refresh control rather than reload. | Passed |
| FR-008, SC-002 | T001–T002, T005–T012 | Recovery: `persists bounded cancellation and return intents…` (a changed payload under the same key is rejected) and `rejects malformed lifecycle recovery data` (6 cases: reason, 0, 1.5, 2147483648, non-UUID, unknown field). Unit uncertain-cancellation and uncertain-return tests: the retry reuses the saved key. E2E dropped-response cancellation and return journeys: no duplicate POST. The keyboard journey records exactly two lifecycle POSTs. | Passed |
| FR-009 | T013–T016 | Unit `renders order state %s in the detail view` (6 states, plus the status-history heading). Labels: `maps every order state to customer-readable text`. E2E: `presents confirmed, shipped, delivered, and digital-only states without invented tracking`. The updated label assertions in `orders-buy-again.spec.ts` passed in the full E2E run. | Passed |
| FR-010, SC-005 | T013–T016 | The unit order-state tests assert "estimate, not a guarantee". Unit `does not invent delivery dates…`: no estimate and no carrier or tracking text for a digital order. The E2E presentation journey shows no digital-only estimate and no carrier or tracking text. | Passed |
| FR-011 | T005–T006, T009–T010, T015, T019 | The E2E cancellation and partial-return journeys compare the API's `items`, `totals` (the payment amounts snapshot), and `deliveryAddress` before and after with `toEqual`. Unit tests keep the address recipient and title visible after acceptance, and recovery storage excludes address and refund data. | Passed |
| FR-012 | T006, T010, T014, T018–T019 | E2E asserts no `record shipment`/`accept return`/`reject return` controls and no carrier or tracking text. Before any ADMIN grant, the fixture requires `run.json` `RunId`/`ContainerName` to match and `podman inspect` to report the container running (`frontend/e2e/fixtures.ts:85`). The T019 scope review found no backend source, OpenAPI, API-collection, or deployment change. | Passed |
| Keyboard and accessibility (`contracts/customer-ui.md` accessibility rules; plan verification strategy) | T016 | Two unit focus tests: `keeps keyboard focus on each cancellation/return step that replaces the activated control`, mutation-checked. The E2E keyboard journey logs `[F-011 axe] … 0 serious/critical, 0 total` for seven states, and the full run's existing `[T041 axe] order-detail` also reports 0. | Passed |
| Preserved behavior (plan regression strategy) | T008, T018, T024 | Final full unit 149/149. Full E2E 37/37, including payment recovery, Buy Again, privacy/session, and accessibility. Typecheck, lint, and build pass. | Passed |

## Implementation record (2026-12-11)

This initial record predates the convergence corrections. Retain its results
as historical evidence; the final results are recorded under Phase 7 below.

All commands ran from `frontend\`. Before each Playwright run, no
`e2e\.state\run.json` existed and ports 8080 and 5173 had no listener.

| Command | Result |
|---|---|
| `npm run test -- --run src/features/orders/orderLifecycle.test.tsx src/features/orders/orderLifecycleApi.test.tsx src/features/orders/orders.test.tsx src/features/orders/statusLabels.test.ts src/shared/api/recovery.test.ts` | Passed: Test Files 5 passed (5); Tests 74 passed (74). |
| `npm run test -- --run` | Passed: Test Files 18 passed (18); Tests 141 passed (141). |
| `npm run typecheck` | Passed; exit code 0. |
| `npm run lint` | Passed; exit code 0. |
| `npm run build` | Passed; `✓ built in 426ms`. |
| `npm run e2e -- --grep "customer order lifecycle"` | Passed: 9 passed (2.1m); seven `[F-011 axe]` states had 0 violations. |
| `npm run e2e` | Passed: 37 passed (3.8m). Teardown: `Stopped backend PID 29700 and removed the isolated PostgreSQL container.` |
| `graphify update .` (repository root; local AST-only) | Passed: 6288 nodes, 18473 edges, 320 communities. A pre-existing warning says 11 `.sql` files were skipped because `tree_sitter_sql` is not installed; these files are outside this scope, so nothing was installed. |

### Test-driven fixes made during implementation

- **Focus loss after step changes.** The new focus tests failed before the
  fix. A mutation check that removed the prompt focus call failed at the
  `toHaveFocus` assertion; after the call was restored, the tests passed.
- **Over-quantity and fractional return input.** A mutation that removed
  `max`, `step`, and the `invalidLine` guard failed the over-quantity case.
  A mutation that set `step="any"` and removed the guard failed the
  fractional case. Both sources were restored, and their file hashes were
  verified.
- **Regression in two existing tests.** T015 replaced raw enums with customer
  labels, so assertions on raw enums in `buy-again.test.tsx` and
  `e2e/orders-buy-again.spec.ts` failed. They now use the contract labels in
  `contracts/customer-ui.md`; for example, `PENDING_PAYMENT` is shown as
  "Payment pending".

Decisions and deviations are recorded in
[research.md](./research.md#implementation-decisions-and-deviations-2026-12-11).

### T019 scope review

- **No backend, API, or deployment change.** No file under `backend/src`,
  `api/`, `docs/`, or any OpenAPI contract changed after F-011 began. The
  pending `backend/pom.xml` JaCoCo change (written at 10:02, before the F-011
  spec at 16:26) belongs to F-010 delivery evidence. The only
  backend-adjacent change is the test-only
  `BOOKWORM_SHIPPING_RETURNINSTRUCTIONS` value in `frontend/e2e/environment.ps1`
  for the run-owned backend.
- **No staff control, carrier integration, or payment integration.** The
  customer UI calls only the F-007 customer cancellation and return routes.
  Operations routes are called only from run-owned E2E fixtures.
- **Frontend files touched by F-011:**
  - `features/orders/`: `OrderLifecyclePanel.tsx`, `orderLifecycleApi.ts`,
    `statusLabels.ts`, `OrderDetailPage.tsx`, `OrderHistoryPage.tsx`,
    `StatusHistory.tsx`, `ordersApi.ts`, and their tests.
  - `shared/api/recovery.ts` and its tests.
  - `test/server.ts`, which adds default lifecycle handlers.
  - `styles/global.css`, which adds the `.order-lifecycle*` rules.
  - In `e2e/`: `environment.ps1`, `fixtures.ts`, `order-lifecycle.spec.ts`,
    and `orders-buy-again.spec.ts` (labels and a scoped status assertion).
- **No unrelated F-009 scope.** The orders files and `global.css` are still
  uncommitted F-009 files. F-011 changed only its lifecycle mounting, labels,
  and styles in them, and no other uncommitted work was modified.

### Remaining gaps and unrun checks

- **Browsers other than Chromium were not run.** The Playwright
  configuration defines only Chromium.
- **No manual screen-reader walkthrough was done.** The automated axe checks
  and keyboard checks do not replace one.
- **Native quantity validation is now verified in Chromium.** The final
  convergence run exercised excessive and fractional inputs, no review, and
  no POST; this closes the initial component-only verification limitation.
- **The specification owner and required reviewers are not recorded in
  `spec.md`.** Do not treat this implementation as reviewer-approved.
- **Nothing was committed or published.** The worktree still holds unrelated
  uncommitted F-009 and F-010 work.

## Notes

- `[P]` marks tasks that can safely proceed in parallel because their files
  and prerequisites are separate.
- User story labels map directly to the specification's three stories.
- Tests precede implementation within each story; task completion markers
  must be updated only after the corresponding work and verification pass.
- Do not modify unrelated uncommitted F-009 work or overwrite existing E2E
  setup changes.

## Phase 7: Convergence

Assessment on 2026-12-11: **tasks_appended; not converged**. The original
T001-T019 completion and test evidence above are retained as historical
results, not proof that these newly identified cases pass. The focused
command below was rerun during this assessment and passed: 5 files,
74 tests, 26.00 s.

```powershell
Set-Location frontend
npm run test -- --run src\features\orders\orderLifecycle.test.tsx src\features\orders\orderLifecycleApi.test.tsx src\features\orders\orders.test.tsx src\features\orders\statusLabels.test.ts src\shared\api\recovery.test.ts
```

The assessment checked 12 functional requirements, 6 success criteria,
13 acceptance scenarios, 7 edge cases, the plan's 6 numbered integration
decisions, and the constitution's 6 principles. The five findings comprise
3 contradictions and 2 partial gaps: 2 HIGH, 2 MEDIUM, and 1 LOW. They are
source-review findings; the new regression cases have not yet been run.
No application code, specification, plan, or diagram was changed by this
convergence pass. Architecture assessment is skipped until convergence.

- [X] T020 Withdrawn after tracing F-007 fingerprint replay; no application change. The original concern was that equal reason/quantities could suppress a new intent, but the service intentionally defines those payloads as one request even across keys. Preserve that behavior per FR-008 and the existing-service boundary; see the correction below.
- [X] T021 HIGH: Prevent late lifecycle mutation callbacks in `frontend/src/features/orders/orderLifecycleApi.ts` from restoring private data after session cleanup; add delayed-response tests in `orderLifecycleApi.test.tsx` or the existing provider tests. Both `onSuccess` callbacks unconditionally call `setQueryData`, while `clearPrivateQueries` only cancels/removes queries and does not stop these mutations. A late success can recreate a removed query without its `private` metadata. Use the existing session boundary to suppress stale-session cache writes and follow-up reads, keep any surviving lifecycle cache entries private, and verify cancellation/return responses arriving after sign-out, session expiry, and a different-member sign-in do not repopulate the previous member's cache or recovery state per FR-001, FR-012, SC-006, the session-expiry edge case, and plan decisions 2 and 4 (partial).
- [X] T022 MEDIUM: Remove the browser-owned cumulative return-availability decision in `frontend/src/features/orders/OrderLifecyclePanel.tsx` and reconcile affected tests/evidence. `remainingQuantity` subtracts non-rejected requested quantities, supplies the input maximum, disables lines, and hides the form as though the client had authoritative remaining eligibility. Preserve physical-line, supported-reason, whole-number, and original-purchased-quantity input bounds, but leave cumulative eligibility and acceptance to F-007 as approved; display explicit server rejection without changing snapshots. Cover an order with prior returns and a delivered mixed physical/digital order per FR-005, FR-006, US2/AC2, and plan Constitution Check "Money and business rules" / "No client eligibility calculations" (contradicts).
- [X] T023 MEDIUM: Provide the planned explicit, keyboard-accessible read-only refresh path for successful order/cancellation/return progress in the existing order-detail journey. The lifecycle refresh buttons currently appear only on query errors, and `createQueryClient` sets `refetchOnWindowFocus: false`, so an open successful view does not acquire later shipment/refund progress through the planned mechanisms. Keep refresh scoped to the owning member/order, surface loading/errors, preserve draft/recovery state and snapshots, and introduce neither polling nor a mutation. Verify a later service status appears after refresh with zero lifecycle POSTs per FR-007, FR-009, US2/AC4, US3/AC2, and plan decision 5 (partial).
- [X] T024 LOW: Reconcile `spec.md`, `plan.md`, `research.md`, `quickstart.md`, and this task verification table after the convergence fixes and their actual checks. The spec still says implementation is unapproved, the plan gate still awaits task generation, and planned test names differ from implemented files despite the completed implementation record. Preserve dated baseline and prior evidence, record only approvals established from the conversation/artifacts (leave reviewer acceptance pending when not established), document any explicitly approved recovery-design adjustment, and distinguish new verification from the existing 141-unit/37-browser results. Rerun directly affected checks, refresh the local AST graph after code changes, and run convergence again per T017-T019 and Constitution I/III/V artifact continuity and evidence requirements (contradicts).

### Assessment correction before implementation

The F-007 source/contract trace withdraws the proposed T020 behavior change.
`OrderReturnService.request` first replays by key and then by canonical
fingerprint (`backend/src/main/java/com/bookworm/order/service/OrderReturnService.java:80`).
The fingerprint includes member, order, reason, and sorted line quantities
(`:182`); identical payloads intentionally replay even across different keys.
This is explicit in `specs/007-cancel-return-shipping/plan.md:140` and
`tasks.md:T025`. The frontend's matching logic is therefore consistent with
the service boundary, including an older rejected request. Do not create a
second request or change recovery semantics to satisfy the withdrawn finding.
Close T020 as withdrawn during implementation, retaining this correction and
the original finding for auditability.

The corrected active findings are T021-T024: **1 HIGH, 2 MEDIUM, 1 LOW**;
**2 partial and 2 contradicts**. The convergence outcome remains
`tasks_appended`. No recovery-model or extra-POST design approval is needed.

### Convergence implementation record (2026-12-11)

T020 is withdrawn, not implemented. T021-T024 restore the approved frontend
scope. There is no backend/API, deployment, or diagram change. README scope
and usage links were also corrected; unrelated F-009/F-010 edits remain
untouched. The existing approvals are confirmed by the retained
"Planning Approved Lifecycle UI" handoff; no finished-code reviewer
acceptance is inferred.

The eight new cases failed before their fixes: five component cases and
three API cases. Both successful and failed late responses restored private
queries before the fix. The original full-unit/Playwright evidence did not
cover those races. After the changes:

| Command (from `frontend\` unless noted) | Actual result |
|---|---|
| `npm run test -- --run src\features\orders\orderLifecycle.test.tsx src\features\orders\orderLifecycleApi.test.tsx -t 'does not restore private\|does not reconcile or restore\|leaves cumulative\|refreshes return progress\|refreshes order and cancellation'` | Before fixes: 8 failed, 47 skipped; 16.63 s. The filter contains literal regex alternation characters; Markdown escapes them here. |
| `npm run test -- --run src\features\orders\orderLifecycle.test.tsx src\features\orders\orderLifecycleApi.test.tsx src\features\orders\orders.test.tsx src\features\orders\statusLabels.test.ts src\shared\api\recovery.test.ts` | Passed: 5 files, 82 tests; 32.08 s. |
| `npm run test -- --run` | Passed: 18 files, 149 tests; 137.45 s. |
| `npm run typecheck` | Passed, exit 0, after final browser-test changes. |
| `npm run lint` | Passed, exit 0, after final browser-test changes. |
| `npm run build` | Passed, exit 0; `✓ built in 780ms`. |
| `npm run e2e` (first convergence regression) | 33 passed, 2 failed, 2 not run (4.5m). The added refresh status made the old unqualified status locator ambiguous. A later privacy fixture also failed after the worker restart. All nine lifecycle journeys passed. |
| `npm run e2e` (final rerun) | Passed: 37 passed (4.2m), including all nine lifecycle journeys and the corrected partial-return/native-quantity scenarios. Seven F-011 axe states and 35 existing T041 states: 0 serious/critical, 0 total. |
| `graphify update .` (repository root) | Passed, local AST-only: 6304 nodes, 18515 edges, 343 communities. Eleven SQL files remain unparsed because the existing `tree_sitter_sql` dependency is absent. Community labels were hub-renamed after the set changed; no external semantic relabeling was enabled. |
| `git diff --check` (repository root) | Passed. |

The final E2E teardown printed `Stopped backend PID 29072 and removed the
isolated PostgreSQL container.` A post-run check confirmed no E2E state file
and zero listeners on ports 8080/5173.

The browser failure was resolved by scoping the existing payment-expiry
assertion to "Current status:". No privacy fixture or production behavior
was changed to make that regression pass. Browsers other than Chromium,
manual screen-reader review, deployed environments, and a new full backend
verification remain unrun; this frontend increment does not change backend
code. Diagram reconciliation remains a separate approval gate.
