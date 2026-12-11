# F-012: Validation Guide

**Status:** F-012 implementation verification and acceptance recorded.
Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1),
merged to `main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer
approval or comments were recorded.

## Verification commands and outcomes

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

## Acceptance walkthrough

| Check | Setup and observable result |
|---|---|
| Ordered list and details (SC-001/003) | Verified: component and browser tests confirmed supplied order, matching detail destinations, and keyboard activation. The existing restricted-detail behavior was not changed. |
| Fallback (SC-001) | Verified: browser test compared the real no-history result with the rendered list; the targeted backend integration test verified both no-history and history-without-matches fallback order. Neutral copy is covered by component and browser tests. |
| Identity boundary (SC-002) | Verified: component/browser checks covered direct guest access, sign-out plus Back, 401 expiry, delayed A response after B signs in, and zero A titles after the late response. |
| Empty and retry (SC-003) | Verified: component tests distinguished loading from empty, keyboard-browsed from empty, and retried 400/500/503 plus network failure. Accessible alert/status and action names were asserted. |
| Preserved storefront (SC-004) | Verified in the real browser journey: home response, basket, and order snapshots were equal before/after recommendations and detail navigation; no write was issued by the view. Backend fallback integration also compared public home before/after. |
