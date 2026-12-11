# Tasks: Member Book Recommendations (F-012)

**Input**: Approved [specification](spec.md), [plan](plan.md), [research](research.md),
[read model](data-model.md), [storefront contract](contracts/storefront.md),
and [validation guide](quickstart.md).

**Tests**: Included because user-visible acceptance criteria require behavior,
keyboard, error/retry, and cross-member privacy verification.

**Organization**: Tasks are grouped by independently testable user story.
All implementation tasks target the existing React storefront. No backend
change, database work, or dependency addition is in scope.

## Phase 1: Setup

**Purpose**: Reuse the existing frontend, generated API types, session
provider, test runner, and disposable E2E harness. No project initialization
or dependency changes are needed.

No setup tasks.

---

## Phase 2: Foundational

**Purpose**: No new shared infrastructure is needed. The existing session
provider, private-query cleanup, typed API client, book grid, and test fixtures
provide the foundation.

No blocking foundational tasks.

---

## Phase 3: User Story 1 - Find my next book (Priority: P1) 🎯 MVP

**Goal**: Signed-in shoppers can access their ordered, member-scoped book
suggestions; guests cannot see them; an old identity's result cannot reappear.

**Independent Test**: Sign in as a member with two distinct known results.
Verify title order and detail navigation. Verify direct guest behavior and
switch from member A to member B while A's request is pending.

### Tests

- [X] T001 [P] [US1] Add component coverage for ordered result links, keyboard detail navigation, guest direct access, protected 401, account change, and a delayed prior-member response after sign-out and Back in `frontend/src/features/catalog/recommendations.test.tsx`. Verified: focused component suite passed, 1 file / 11 tests.
- [X] T002 [P] [US1] Add a disposable browser journey for signed-in recommendations, detail navigation, guest visibility, and a delayed member-A response after member B is confirmed in `frontend/e2e/member-recommendations.spec.ts`. Verified in the 5-test filtered Playwright run.

### Implementation

- [X] T003 [US1] Add the generated-type `useMemberRecommendations` read and member-scoped private query key with abort-signal forwarding in `frontend/src/features/catalog/catalogApi.ts`.
- [X] T004 [US1] Implement the member-only recommendations page with current-session guard, member-keyed child, ordered existing book cards, neutral source copy, and loading/success/error presentation in `frontend/src/features/catalog/RecommendationsPage.tsx`.
- [X] T005 [US1] Export the page from `frontend/src/features/catalog/index.ts`, add the lazy `/recommendations` route in `frontend/src/app/router.tsx`, and add its signed-in-only active link in `frontend/src/app/AppShell.tsx`.

**Checkpoint**: US1 is independently demonstrable and satisfies SC-001 (history result), SC-002 privacy, and the navigation portion of SC-003.

---

## Phase 4: User Story 2 - Discover books without a matching order (Priority: P2)

**Goal**: A successful curated fallback remains useful without an invented
purchase explanation; empty results and request failures are distinct and
recoverable.

**Independent Test**: Exercise both backend fallback journeys. Exercise an
empty success, a failed read followed by a successful manual retry, and
unchanged public-home content with controlled responses.

### Tests

- [X] T006 [P] [US2] Add component assertions for fallback-neutral copy, empty success with catalogue browsing, loading versus empty, retryable failures, and retry success in `frontend/src/features/catalog/recommendations.test.tsx`. Verified: focused component suite passed, 1 file / 11 tests, including HTTP and network retry.
- [X] T007 [P] [US2] Add browser coverage for real curated fallback service order and unchanged public home, basket, and orders in `frontend/e2e/member-recommendations.spec.ts`; verify history-without-matches fallback order in the existing backend integration test. Verified: 5 browser tests and 3 backend integration tests passed.

### Implementation and integration

- [X] T008 [US2] Complete accessible empty-result browsing and an explicit manual retry for failed reads, including 400 responses, without treating errors as fallback in `frontend/src/features/catalog/RecommendationsPage.tsx`.
**Checkpoint**: Both stories work without altering the public home, basket, or orders; SC-001, SC-003, and SC-004 are testable.

---

## Phase 5: Polish & Cross-Cutting Concerns

**Purpose**: Run acceptance regressions, update the roadmap, and retain actual
verification evidence. Implementation has since been accepted. The delivery
PR was merged after acceptance; publication status is recorded below.

- [X] T009 Run focused component tests, typecheck, lint, production build, member-recommendations Playwright, and recommendation integration tests; record exact commands, outcomes, and unrun checks in `specs/012-member-recommendations-ui/quickstart.md`.
- [X] T010 Complete the acceptance verification table below with actual assertions/results and compare preserved behavior against baseline before marking any criterion verified in `specs/012-member-recommendations-ui/tasks.md`.
- [X] T011 Update the CAT-09 delivery status and links in `docs/solution-plan.md` after implementation and verification are recorded.

## Acceptance Verification Table

| Criterion | Tasks | Planned assertion or procedure | Result |
|---|---|---|---|
| FR-001 / SC-001, SC-003 | T001-T005, T006-T009 | Member navigation is discoverable; exact ordered IDs link to the matching detail; keyboard-only navigation succeeds. | Verified: ordered links, keyboard detail navigation, and discoverable signed-in navigation passed in component/browser tests. |
| FR-002 / SC-001 | T001, T003-T004, T006-T009 | History and both fallback response books are rendered without re-ranking, additions, or private-order reads. | Verified: ordered history response and real no-history fallback passed browser/component checks; backend integration verified the history-without-matches fallback order. |
| FR-003 / SC-001 | T001, T004, T006, T008 | No per-list provenance or unsupported purchase claim is displayed for fallback. | Verified: neutral-copy assertions passed for the real fallback and controlled component response. |
| FR-004 / SC-002 | T001-T005, T009 | Guest, sign-out, expiry/401, A-to-B switch, late response, and Back expose zero A titles under B/guest. | Verified: component and browser checks passed for guest, sign-out/Back, 401, and delayed A response after B sign-in; no A titles returned. |
| FR-005 / SC-003 | T001, T004, T006, T008-T010 | Loading, empty, and error are distinct; empty has catalogue link; failed read has manual retry; keyboard and status semantics work. | Verified: 11 focused tests passed for loading, empty, keyboard browse, HTTP/network errors, manual retry, and accessible status/alert. |
| FR-006 / SC-004 | T002, T007, T009-T011 | Compare home titles/order/description and basket/order snapshots before/after; recommendation view creates no write. | Verified: E2E home, basket, and order response snapshots were equal before/after the journey; backend integration also confirmed home equality across fallback reads. |

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup**: No changes required.
- **Foundational**: No changes required.
- **US1**: No code dependencies beyond the existing shared session, API,
  catalogue, and E2E infrastructure. Complete before claiming the MVP.
- **US2**: Depends on the page and query created in US1.
- **Polish**: Depends on all accepted stories.

### User Story Dependencies

- **US1 (P1)**: First; its ordered member list and identity boundary are the MVP.
- **US2 (P2)**: Depends on US1's page/query; adds explicit fallback, empty, and retry behavior.

### Parallel Opportunities

- T001 and T002 use separate test files and may be authored independently before implementation.
- T006 and T007 use separate test files and may be authored independently after US1.
- Avoid parallel edits to `RecommendationsPage.tsx`, `recommendations.test.tsx`,
  or `member-recommendations.spec.ts` within the listed phases.

## Implementation Strategy

### MVP First (User Story 1)

1. Add focused component and isolated browser tests.
2. Implement the member-scoped abortable read, guarded view, route, and navigation.
3. Validate ordered links, guest access, and delayed cross-identity responses.
4. Stop for US1 review before proceeding to fallback/retry polish.

### Incremental Delivery

1. Complete US1 and its independent privacy/detail journey.
2. Add US2 empty/fallback/error/retry behavior and home-preservation checks.
3. Run focused, type, lint, build, and disposable browser verification.
4. Record the actual criterion-to-evidence results; request implementation acceptance separately.

## Phase 6: Convergence

- [X] T012 Record the user's F-012 implementation acceptance and subsequent publication/merge outcome in `spec.md`, `plan.md`, `quickstart.md`, this task file, and `docs/solution-plan.md`; verify the delivery state against GitHub PR #1.

T012 reconciled on 2026-12-11: [F-012 delivery PR #1](https://github.com/rav17/bookworm-bookstore/pull/1) was merged to `main` by @rav17 as `9530e4f`. No reviewer approval or comments were recorded.
