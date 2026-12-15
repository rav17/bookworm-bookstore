# Design Document

## Overview

Give signed-in shoppers a Recommendations link leading to a private, read-only
list. Display the existing member service's ordered result with the catalogue's
book cards. The server alone selects personalized books or a curated fallback;
the browser cannot distinguish the two. No changes to the public home section.

**Branch**: `main` (working branch; no feature branch created) | **Date**:
2026-12-11 | **Input**: [Approved CAT-09 storefront specification](requirements.md)

**Status**: Design and tasks approved. Implementation was authorized, verified,
and accepted. Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1),
merged to `main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer
approval or comments were recorded.

## Technical Context

- **Target**: existing browser storefront, React 19, TypeScript 5.9, Vite 8,
  React Router 8, TanStack Query 5, generated OpenAPI types and openapi-fetch.
  Reuse [pinned packages and scripts](../../../frontend/package.json); no new dependency.
- **Storage and scale**: no persistent client storage, database or schema change.
  Use the endpoint's default limit of 20. No paging, configurable limit,
  order-history fetch, new sorting, or additional performance target.
- **Tests**: Vitest/Testing Library and MSW for state/races; Playwright and
  the existing disposable full stack for shopping journeys. See [validation](#testing-strategy).
- **Compatibility and rollback**: additive navigation/route only. Removing the
  entry and feature route restores the old storefront; no data rollback,
  contract migration or release action is needed for this design.

## Project Structure

### Documentation (this feature)

[Research and source guidance](#research), [state model](#data-models),
[storefront contract](#interfaces), and [verification guide](#testing-strategy).
Task generation and its acceptance-verification table follow design approval.

### Source code and delivery order (proposed)

| Step | Boundary and approach | Acceptance |
|---|---|---|
| 1. Read the current member's list | Add the private read to [catalogApi](../../../frontend/src/features/catalog/catalogApi.ts) with key `["member", memberId, "recommendations"]`, `meta.private`, the supplied signal and the shared response/error helper. No member ID sent. | FR-002/004; SC-001/002 |
| 2. Add the page and navigation | Lazy route `/recommendations` and member-only shell link. Use a session guard outside a member-keyed child, the existing [book grid](../../../frontend/src/features/catalog/BookGrid.tsx), and the existing product detail links. Render neutral copy and distinct accessible states. | FR-001/003/004/005; SC-001/002/003 |
| 3. Prove behavior and preservation | Component tests in the catalogue feature and a focused browser journey in `frontend/e2e`. Compare ordered IDs, late results, back navigation, retry, keyboard interaction, public home, basket and orders per [quickstart](#testing-strategy). Update storefront documentation and record actual results. | FR-001 to FR-006; SC-001 to SC-004 |

**Main risk**: a successful old response after sign-out or a new identity
must never restore titles. Test with distinct controlled lists, not just
two new accounts that might legitimately receive the same curated books.
No unresolved design dependencies or constitution exceptions.

## Constitution Check

Reviewed before design and again against the [UI contract](#interfaces)
and [state model](#data-models). **Pass at design level**, not a runtime or
security certification. Applied [engineering standards section 10](../../../docs/engineering-standards.md)
as follows:

| Area | Application to F-012 |
|---|---|
| Contract and structure | Approved FRs below; consume generated response types and keep the new read inside the catalogue feature. No new controller, injected service, or entity boundary. |
| Persistence | No persistence, migrations, monetary arithmetic, associations, stock updates or database invariants change. Display existing formatted prices only. |
| Security | The authenticated GET derives ownership from the server session. No caller-supplied identity, credentials in code, private list persistence, or private-data logging. Preserve Problem Details and session expiry. Existing password policy, CORS, operational endpoints, order/payment state machines, locks and idempotency are unaffected. |
| Dependencies | Reuse installed pinned dependencies. No additions or version changes; no new dependency scan claimed. |
| Quality and evidence | Keyboard and session-isolation assertions, guest/401, error/retry, and home regression are required. No new server logic requiring slice/database tests; existing backend tests are evidence of design intent only. No new clock, suppressions or money model. Record actual runs and unrun checks separately. |
| Scope and approval | Brownfield baseline and alternatives in [research](#research). Specification, design, tasks, and analysis were approved before implementation; implementation was separately authorized and accepted. Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1), merged to `main` by @rav17 on 2026-12-11 (`9530e4f`); no reviewer approval or comments were recorded. |

## Research

### Member Recommendations: Pre-specification Baseline

On 2026-12-11, from `frontend`, `npm run test -- --run src/features/catalog/catalog.test.tsx`
passed: **1 file, 8 tests**. This checks existing catalogue behavior, including
the curated home section; it does not verify a member recommendations screen.

The [public home page](../../../frontend/src/features/catalog/HomePage.tsx)
describes its curated section as common to every shopper. The
[existing contract](../../../api/openapi.yaml) returns an ordered list of book
summaries, without a field identifying whether the list came from order
history or curated fallback. The [existing backend tests](../../../backend/src/test/java/com/bookworm/engagement/EngagementRecommendationIntegrationTest.java)
cover member-specific ranking, fallback, and unchanged public home content;
they were inspected, not rerun. No product code was changed.

#### Planning baseline and decisions (2026-12-11)

The user selected "Approve specification and draft the plan." These technical
decisions are proposals for the next gate, not recorded design approval.
From `frontend`, `npm run test -- --run src/app/providers.test.tsx src/features/catalog/catalog.test.tsx`
passed: **2 files, 11 tests** (includes the earlier 8). No backend, browser,
production build, or dependency scan was run for this plan.

| Decision | Evidence and rationale | Alternative rejected |
|---|---|---|
| Put a separate `/recommendations` route in member navigation. Keep its page and read hook in the catalogue feature. | The [router](../../../frontend/src/app/router.tsx) lazy-loads features; the [app shell](../../../frontend/src/app/AppShell.tsx) already separates member navigation. [React Router navigation](https://reactrouter.com/start/declarative/navigating) distinguishes `NavLink` for active navigation from ordinary detail links. | Modifying the home section changes a public promise; a new engagement subsystem is unnecessary for one read. |
| Mount a member-keyed child only for a confirmed identity. Tag the query private and forward its abort signal. | The [order history](../../../frontend/src/features/orders/OrderHistoryPage.tsx) has the guard; [session provider](../../../frontend/src/app/providers.tsx) and [cleanup](../../../frontend/src/shared/api/queryClient.ts) already cancel and remove private queries. [TanStack Query cancellation](https://tanstack.com/query/v5/docs/framework/react/guides/query-cancellation) explains why unmounting alone does not discard an outstanding result. [OWASP authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html#validate-the-permissions-on-every-request) puts permission checks on every request: the member key is for isolation, never for server authorization. | An unscoped key, keeping previous data, or storing suggestions in the browser could redisplay private titles. |
| Use the existing typed GET and show the received books directly. | [openapi-fetch](https://openapi-ts.dev/openapi-fetch/) infers request and response types; [React guidance](https://react.dev/learn/you-might-not-need-an-effect) supports deriving the view directly instead of synchronizing a second list. | Do not duplicate DTOs, query order history, infer provenance by comparing titles, or sort/filter again. |
| Use shared status and error presentation with a page-specific manual retry if needed. | [Shared states](../../../frontend/src/shared/ui/AsyncState.tsx) provide a loading status and error alert, but only display a supplied retry action for errors classified as retryable. [WCAG status messages](https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html) covers announcing loading and empty results. | Do not change global retry policy or silently substitute curated books on failure. |

## Data Models

### F-012: Read Model and State Transitions

| Value | Source and invariants |
|---|---|
| Current identity | The [session provider](../../../frontend/src/app/providers.tsx) reports loading, error, guest, or member. Use a confirmed member ID only to scope the view and cache; do not send it as input. |
| Recommendation list | `RecommendationList.items` is required, ordered, may be empty, and has at most 100 entries. Omitting `limit` selects the service default of 20. No history, explanation, score, or fallback flag. |
| Suggested book | Reuse `BookSummary`: `id`, `title`, `authors`, `publisherName`, `startingPrice`, `available`. Each ID links to its existing detail route; availability is displayed, not used to filter or rank. |

There are no new persistence entities or writes. The [OpenAPI document](../../../api/openapi.yaml)
remains authoritative. Do not copy private titles into navigation state, local
storage, telemetry or another display cache.

| Event | Visible result |
|---|---|
| Session pending / identity check failed | Existing shell loading/error state; do not mount the member query. |
| Guest, including confirmed expiry | Offer sign-in, preserving the safe internal destination. No list or member request. |
| Member enters, no result yet | Loading status; never show an empty message while waiting. |
| Success with items / success with zero items | Supplied cards in order / empty status with Browse books. |
| Request fails | Error before any cached list; explicit manual retry for a failed read other than loss of session. No substitute home data. |
| Retry succeeds | Only the current member's successful result replaces the error. |
| Confirmed identity changes, sign-out completes, or protected read returns 401 | Existing session machinery cancels/removes private data. Unmount old member child; a late response or back navigation must not restore it. Re-enter loading/success only under the confirmed new identity. |

## Interfaces

### specs/012-member-recommendations-ui/contracts/storefront.md

#### F-012: Storefront Contract

**Navigation**: `/recommendations` is a lazy storefront route. Show its entry
to signed-in members only. On direct guest visits, offer a sign-in link with
the existing safe return destination. Keep the public home page's curated
section separate and retain normal `/books/:bookId` detail behavior.

**Read**: Use `GET /api/v1/members/me/recommendations` through the existing
credentialed client. Omit `limit`; no body, owner, filters or paging. Never
read order details, request the public home list as a substitute, or write
to basket, orders, or profile for this action.

| Response | User-visible behavior |
|---|---|
| 200, nonempty `items` | Use titles as accessible detail links in service order. Neutral heading such as "Book recommendations"; do not label particular books as order-derived or curated. |
| 200, `items: []` | Announce no suggestions; offer Browse books. |
| 401 | Existing session-expired handling; remove member content and offer sign-in rather than retrying as a guest. |
| 400, 500, or network failure | Show the existing safe error description and one manual retry while still signed in. For a 400, the shared error display suppresses its default retry; compose a page-local action, not an automatic retry or a global policy change. |

Use the [generated client contract](../../../api/openapi.yaml) without
changing it. Forward the query's cancellation signal; select errors before
rendering previously loaded titles. Use semantic links/buttons and announce
loading, empty and error states without moving focus unnecessarily.

## Testing Strategy

### F-012: Validation Guide

**Status:** F-012 implementation verification and acceptance recorded.
Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1),
merged to `main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer
approval or comments were recorded.

#### Verification commands and outcomes

Commands were run from `frontend` unless otherwise noted. The browser test
used the existing disposable full-stack harness and its run-owned database.
The harness removed its state file and container; ports 8080 and 5173 were
free after teardown.

| Command | Result |
|---|---|
| `npm run test -- --run src/features/catalog/recommendations.test.tsx` | Passed: 1 file, 11 tests. Covers ordered detail navigation, guest access, member changes, sign-out/Back, 401 expiry, neutral fallback copy, loading/empty, HTTP failures, and network retry. |
| `npm run test -- --run` | Passed: 19 files, 160 tests. |
| `npm run typecheck` | Passed. |
| `npm run lint` | Passed. |
| `npm run build` | Passed: TypeScript build and Vite production build. |
| `npm run e2e -- --grep 'member recommendations'` | Passed: 5 browser tests. Covers ordered results and keyboard detail navigation, guest access, sign-out/Back, delayed A-to-B response, and real no-history fallback with home/basket/order snapshots. |
| `.\mvnw.cmd -Dtest=EngagementRecommendationIntegrationTest test` (from `backend`) | Passed: 3 tests, 0 failures/errors. Includes history ranking and the no-history/no-match fallback branches. |

Not run: the complete Playwright suite, the complete backend suite, a separate
axe scan, and the optional dependency/security scan. Keyboard interactions and
accessible names/statuses were verified by automated feature tests; no
separate manual assistive-technology review is claimed.

#### Acceptance walkthrough

| Check | Setup and observable result |
|---|---|
| Ordered list and details (SC-001/003) | Verified: component and browser tests confirmed supplied order, matching detail destinations, and keyboard activation. The existing restricted-detail behavior was not changed. |
| Fallback (SC-001) | Verified: browser test compared the real no-history result with the rendered list; the targeted backend integration test verified both no-history and history-without-matches fallback order. Neutral copy is covered by component and browser tests. |
| Identity boundary (SC-002) | Verified: component/browser checks covered direct guest access, sign-out plus Back, 401 expiry, delayed A response after B signs in, and zero A titles after the late response. |
| Empty and retry (SC-003) | Verified: component tests distinguished loading from empty, keyboard-browsed from empty, and retried 400/500/503 plus network failure. Accessible alert/status and action names were asserted. |
| Preserved storefront (SC-004) | Verified in the real browser journey: home response, basket, and order snapshots were equal before/after recommendations and detail navigation; no write was issued by the view. Backend fallback integration also compared public home before/after. |

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Member Book Recommendations

**Purpose**: Review the requirements before planning.
**Created**: 2026-12-11
**Feature**: [Member Book Recommendations](requirements.md)

##### Content Quality

- [x] Requirements describe behavior rather than implementation.
- [x] The two stories identify the shopper's goal and value.
- [x] Member suggestions and public curated books are distinguished in plain language.
- [x] Scenarios, requirements, outcomes, and assumptions are present.

##### Requirement Completeness

- [x] No clarification markers remain.
- [x] Requirements identify observable results and failure behavior.
- [x] Success criteria specify comparisons and expected outcomes.
- [x] Outcomes can be verified without a particular implementation.
- [x] Each story has independent acceptance scenarios.
- [x] Empty results, failures, unavailable titles, and account transitions are covered.
- [x] The feature excludes other engagement screens and new ranking logic.
- [x] Existing selection, fallback, sign-in, and book-detail behavior are dependencies.

##### Feature Readiness

- [x] FR-001 through FR-006 have corresponding checks in SC-001 through SC-004.
- [x] The stories cover discovery with and without matching history.
- [x] Each outcome has a concrete verification scenario.
- [x] No implementation design is prescribed.

##### Notes

Reviewed against [F-008 story 1](../../../specs/008-personalisation-engagement/spec.md)
and the [existing recommendation response](../../../api/openapi.yaml):
the ordered titles can be verified, but a personalization/fallback label
cannot be inferred. Checklist completion is a document review, not runtime
verification or approval of this feature.
