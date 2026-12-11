# Member Recommendations: Pre-specification Baseline

On 2026-12-11, from `frontend`, `npm run test -- --run src/features/catalog/catalog.test.tsx`
passed: **1 file, 8 tests**. This checks existing catalogue behavior, including
the curated home section; it does not verify a member recommendations screen.

The [public home page](../../frontend/src/features/catalog/HomePage.tsx)
describes its curated section as common to every shopper. The
[existing contract](../../api/openapi.yaml) returns an ordered list of book
summaries, without a field identifying whether the list came from order
history or curated fallback. The [existing backend tests](../../backend/src/test/java/com/bookworm/engagement/EngagementRecommendationIntegrationTest.java)
cover member-specific ranking, fallback, and unchanged public home content;
they were inspected, not rerun. No product code was changed.

## Planning baseline and decisions (2026-12-11)

The user selected "Approve specification and draft the plan." These technical
decisions are proposals for the next gate, not recorded design approval.
From `frontend`, `npm run test -- --run src/app/providers.test.tsx src/features/catalog/catalog.test.tsx`
passed: **2 files, 11 tests** (includes the earlier 8). No backend, browser,
production build, or dependency scan was run for this plan.

| Decision | Evidence and rationale | Alternative rejected |
|---|---|---|
| Put a separate `/recommendations` route in member navigation. Keep its page and read hook in the catalogue feature. | The [router](../../frontend/src/app/router.tsx) lazy-loads features; the [app shell](../../frontend/src/app/AppShell.tsx) already separates member navigation. [React Router navigation](https://reactrouter.com/start/declarative/navigating) distinguishes `NavLink` for active navigation from ordinary detail links. | Modifying the home section changes a public promise; a new engagement subsystem is unnecessary for one read. |
| Mount a member-keyed child only for a confirmed identity. Tag the query private and forward its abort signal. | The [order history](../../frontend/src/features/orders/OrderHistoryPage.tsx) has the guard; [session provider](../../frontend/src/app/providers.tsx) and [cleanup](../../frontend/src/shared/api/queryClient.ts) already cancel and remove private queries. [TanStack Query cancellation](https://tanstack.com/query/v5/docs/framework/react/guides/query-cancellation) explains why unmounting alone does not discard an outstanding result. [OWASP authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html#validate-the-permissions-on-every-request) puts permission checks on every request: the member key is for isolation, never for server authorization. | An unscoped key, keeping previous data, or storing suggestions in the browser could redisplay private titles. |
| Use the existing typed GET and show the received books directly. | [openapi-fetch](https://openapi-ts.dev/openapi-fetch/) infers request and response types; [React guidance](https://react.dev/learn/you-might-not-need-an-effect) supports deriving the view directly instead of synchronizing a second list. | Do not duplicate DTOs, query order history, infer provenance by comparing titles, or sort/filter again. |
| Use shared status and error presentation with a page-specific manual retry if needed. | [Shared states](../../frontend/src/shared/ui/AsyncState.tsx) provide a loading status and error alert, but only display a supplied retry action for errors classified as retryable. [WCAG status messages](https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html) covers announcing loading and empty results. | Do not change global retry policy or silently substitute curated books on failure. |
