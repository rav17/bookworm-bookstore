# Implementation Plan

## Phase 1: Setup

## Phase 2: Foundational

## Phase 3: User Story 1 - Find my next book (Priority: P1) 🎯 MVP

**Goal**: Signed-in shoppers can access their ordered, member-scoped book
suggestions; guests cannot see them; an old identity's result cannot reappear.

**Independent Test**: Sign in as a member with two distinct known results.
Verify title order and detail navigation. Verify direct guest behavior and
switch from member A to member B while A's request is pending.

### Tests

- [x] T001 [P] [US1] Add component coverage for ordered result links, keyboard detail navigation, guest direct access, protected 401, account change, and a delayed prior-member response after sign-out and Back in `frontend/src/features/catalog/recommendations.test.tsx`. Verified: focused component suite passed, 1 file / 11 tests.
  _Requirements: 1_
- [x] T002 [P] [US1] Add a disposable browser journey for signed-in recommendations, detail navigation, guest visibility, and a delayed member-A response after member B is confirmed in `frontend/e2e/member-recommendations.spec.ts`. Verified in the 5-test filtered Playwright run.
  _Requirements: 1_

### Implementation

- [x] T003 [US1] Add the generated-type `useMemberRecommendations` read and member-scoped private query key with abort-signal forwarding in `frontend/src/features/catalog/catalogApi.ts`.
  _Requirements: 1_
- [x] T004 [US1] Implement the member-only recommendations page with current-session guard, member-keyed child, ordered existing book cards, neutral source copy, and loading/success/error presentation in `frontend/src/features/catalog/RecommendationsPage.tsx`.
  _Requirements: 1_
- [x] T005 [US1] Export the page from `frontend/src/features/catalog/index.ts`, add the lazy `/recommendations` route in `frontend/src/app/router.tsx`, and add its signed-in-only active link in `frontend/src/app/AppShell.tsx`.
  _Requirements: 1_

**Checkpoint**: US1 is independently demonstrable and satisfies SC-001 (history result), SC-002 privacy, and the navigation portion of SC-003.

## Phase 4: User Story 2 - Discover books without a matching order (Priority: P2)

**Goal**: A successful curated fallback remains useful without an invented
purchase explanation; empty results and request failures are distinct and
recoverable.

**Independent Test**: Exercise both backend fallback journeys. Exercise an
empty success, a failed read followed by a successful manual retry, and
unchanged public-home content with controlled responses.

### Tests

- [x] T006 [P] [US2] Add component assertions for fallback-neutral copy, empty success with catalogue browsing, loading versus empty, retryable failures, and retry success in `frontend/src/features/catalog/recommendations.test.tsx`. Verified: focused component suite passed, 1 file / 11 tests, including HTTP and network retry.
  _Requirements: 2_
- [x] T007 [P] [US2] Add browser coverage for real curated fallback service order and unchanged public home, basket, and orders in `frontend/e2e/member-recommendations.spec.ts`; verify history-without-matches fallback order in the existing backend integration test. Verified: 5 browser tests and 3 backend integration tests passed.
  _Requirements: 2_

### Implementation and integration

- [x] T008 [US2] Complete accessible empty-result browsing and an explicit manual retry for failed reads, including 400 responses, without treating errors as fallback in `frontend/src/features/catalog/RecommendationsPage.tsx`.
  _Requirements: 2_

**Checkpoint**: Both stories work without altering the public home, basket, or orders; SC-001, SC-003, and SC-004 are testable.

## Phase 5: Polish & Cross-Cutting Concerns

- [x] T009 Run focused component tests, typecheck, lint, production build, member-recommendations Playwright, and recommendation integration tests; record exact commands, outcomes, and unrun checks in `specs/012-member-recommendations-ui/quickstart.md`.
- [x] T010 Complete the acceptance verification table below with actual assertions/results and compare preserved behavior against baseline before marking any criterion verified in `specs/012-member-recommendations-ui/tasks.md`.
- [x] T011 Update the CAT-09 delivery status and links in `docs/solution-plan.md` after implementation and verification are recorded.

## Phase 6: Convergence

- [x] T012 Record the user's F-012 implementation acceptance and subsequent publication/merge outcome in `spec.md`, `plan.md`, `quickstart.md`, this task file, and `docs/solution-plan.md`; verify the delivery state against GitHub PR #1.
