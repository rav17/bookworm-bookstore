# Implementation Plan: Customer Shopping UI (F-009 MVP)

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-08 | **Spec**: [spec.md](./spec.md)

**Input**: Approved feature specification from `specs/009-frontend-shopping/spec.md`.

**Approval boundary**: Plan approved for task generation on 2026-12-08. This authorized `/speckit-tasks` only; implementation required review and explicit approval of the generated tasks and cross-artifact analysis.

**Approved dependency adjustment (2026-12-08)**: After registry metadata confirmed `openapi-typescript@7.13.0` requires TypeScript `^5.x`, the user approved TypeScript 5.9.3 instead of the incompatible TypeScript 6.0.3 candidate. Keep `openapi-typescript` + `openapi-fetch`; no other architecture or scope changes are approved by this adjustment.

**Initial MVP implementation authorization (2026-12-08)**: In response to the implementation-scope gate, the user delegated scope selection with “do what you feel is good for the project.” The bounded scope selected at that gate was Setup, Foundation and US1; US2–US5, polish and publication/deployment were unauthorized at that time.

**Subsequent implementation authorizations (2026-12-09)**: US2 tasks T020–T023 and US3 tasks T024–T030 were separately approved and implemented. Following review of the US4 requirements, task coverage, API contracts and current frontend baseline, the user approved US4 tasks T031–T035 only on 2026-12-09. US5, T041–T043, publication and deployment remain unauthorized.

**Additional US5 authorization**: After review of the order-flow requirements and T036–T040 coverage, the user approved implementation of T036–T040 only. T041–T043, publication and deployment remain unauthorized.

**Additional cross-cutting authorization**: The user directed execution of the next planned requirement set; this authorizes T041–T043 only. Publication, deployment and work beyond these tasks remain unauthorized.

**Additional convergence authorization**: After reviewing the Phase 10 and Phase 11 findings, the user approved T051–T054. This authorizes the listed browser regressions, deterministic low-stock fixture, related E2E account/basket isolation, and specification-status reconciliation; publication, deployment and other work remain unauthorized.

**Approved US4 design adjustment (2026-12-09)**: The user approved a minimal zero-payable recovery variant in the existing member-scoped payment record: `{ kind: "payment", key, orderId, notRequired: true }`. It persists the same idempotency intent before the bodyless payment call without inventing a method, mock outcome or token. Positive-payable payment recovery retains its existing required method/outcome fields. This reconciles the zero-payable API requirement with FR-011 and the existing recovery-before-write invariant; no backend contract or endpoint changes.

## Summary

Deliver the first F-009 customer shopping slice as a React 19, TypeScript and Vite single-page application in `frontend/`, backed by the existing Spring Boot customer API. Generate the TypeScript API types from `api/openapi.yaml`, use TanStack Query for server state and React Router Data Mode for navigation, and preserve the backend as the authority for identity, visibility, basket contents, prices, benefits, delivery, orders and payment status.

The only planned backend/contract change is the approved compatible catalogue-read addition: return each purchasable format's existing UUID from book detail and preserve all current visibility, price and availability behavior. No schema migration, new business endpoint, deployment, or deferred F-007/F-008 UI is in scope. Submission retries reuse each member/operation-scoped idempotency key and the same intent; minimal, non-secret recovery metadata is stored per member and removed when that session ends.

## Technical Context

**Language/Version**: TypeScript 5.9.3; Node.js 22.23.5 LTS minimum project runtime. Planning-time baseline (2026-12-08): Node.js 24.14.1 was installed; the frontend application had not yet been installed or exercised.

**Primary Dependencies**: React/React DOM 19.3.1; Vite 8.4.2 with `@vitejs/plugin-react` 6.3.1; React Router 8.5.3 (Data Mode); TanStack Query 5.108.7; TypeScript 5.9.3 with `openapi-typescript` 7.13.0 and `openapi-fetch` 0.17.0. Test candidates: Vitest 5.1.2, Testing Library React 16.3.3 and user-event 14.6.14, MSW 3.0.10, Playwright Test 1.65.2 and `@axe-core/playwright` 4.14.1. These are registry versions observed on 2026-12-08, not installed or lockfile-pinned; validate the complete peer/dependency set before pinning in the implementation phase. TypeScript 6.0.3 was not selected because the chosen OpenAPI generator's declared peer range excludes it; defer TypeScript 7 until its documented ecosystem/configuration gotchas are verified.

**Storage**: Existing PostgreSQL 18 backend remains the sole business-data store. The browser may retain only the minimal, versioned, member-scoped submission recovery envelope described in [data-model.md](./data-model.md); never persist credentials, payment tokens, private response bodies, or address contents.

**Testing**: Vitest + Testing Library + MSW for component/interaction tests; Playwright for isolated browser journeys and axe scans; generated-client/type checks; existing Maven/JUnit and PostgreSQL Testcontainers regression suites for the API addition. Focused pre-implementation backend baseline: 40 tests passed, recorded in [research.md](./research.md). There is no frontend baseline.

**Target Platform**: Current evergreen desktop/mobile browsers; WCAG 2.2 AA-oriented responsive browser UI, including reflow at 320 CSS px. Local development uses Node.js 22.23.5 or compatible and backend HTTP port 8080. Deployment/production hosting is explicitly out of scope.

**Project Type**: Existing Java/Spring modular monolith plus a separate Vite SPA.

**Performance Goals**: No new latency SLA. Keep search/filter state navigable and avoid stale request results; use existing API pagination. Do not fetch unbounded catalogue or order lists.

**Constraints**:
- Do not weaken session, CSRF, ownership, visibility, validation, pricing, stock, order, payment or idempotency behavior.
- Bootstrap the server session and CSRF cookie using existing endpoints. Unsafe requests send the CSRF cookie/header pair; session cookies remain server-issued and HttpOnly.
- In local development, proxy `/api` from Vite to `http://localhost:8080`; do not open permissive CORS or Vite hosts. Production origin/routing decisions are deferred.
- Use only generated contract types for API payloads; do not duplicate API schemas manually.
- Store no real payment data. The visible mock payment flow selects an approved simulated outcome and maps it to the existing mock token only in transient request memory.
- Keep user-provided catalogue URLs restricted to safe HTTP(S) schemes; render text as text, never raw HTML.
- No shared/personal database may be mutated by browser tests; use isolated disposable PostgreSQL 18 test data.

**Scale/Scope**: Five approved user stories, US1–US4 P1 and US5 P2; 19 functional requirements and 6 measurable success criteria. This is the shopping MVP, not completion of all F-009 roadmap screens.

## Constitution Check

### Pre-research gate

| Principle/check | Result | Evidence / application |
|---|---|---|
| I. Intent before implementation | PASS | Approved [spec.md](./spec.md) defines US1–US5, FR-001–FR-019 and SC-001–SC-006. No application edits are authorized at this gate. |
| II. Evidence-based brownfield change | PASS | Existing API, session/CSRF flow, idempotency records, format-ID gap, engineering standards and 40-test backend baseline are recorded in [research.md](./research.md). |
| III. Verifiable outcomes | PASS | Design links stories/requirements to focused UI, browser, accessibility and backend regression checks in [quickstart.md](./quickstart.md); only actual baseline results are reported as run. |
| IV. Bounded exploration | PASS | This is a bounded implementation plan, not an exploratory prototype. Hosting, live payment and deferred UI remain out of scope. |
| V. Explicit review/scope control | PASS | Plan approval precedes `/speckit-tasks`; task analysis plus separate approval precede implementation. |
| VI. Stack and AI-codegen checklist | PASS | Uses the approved React + TypeScript + Vite stack, OpenAPI-first types, and the applicable checklist below. Server-only checklist items are explicitly N/A for frontend work and remain backend invariants. |
| Security / money / ownership MUSTs | PASS | Backend remains authoritative; no card PAN/CVV, real credentials, secret, price, owner, or status is accepted from the UI as authority. |

### Phase 1 design re-check (pre-implementation)

| AI-codegen checklist item (engineering standards §10) | Result | Planned control |
|---|---|---|
| Trace to requirement and acceptance criterion | PASS | Every UI flow maps to FR/US/SC in [contracts/customer-journey.md](./contracts/customer-journey.md). |
| OpenAPI updated before server/controller work | PASS | Only the `BookFormat` read projection/schema addition is proposed; generated UI types follow the contract. No controller code is authorized yet. |
| Package-by-feature; no cross-module repository/entity access | N/A | Frontend feature modules are used; there is no frontend persistence or backend module access. |
| DTOs at HTTP boundary; no JPA entities exposed | PASS | Typed public OpenAPI responses only; existing backend DTO boundary is preserved. |
| Migration, `ddl-auto`, `open-in-view` | N/A | No database/schema change is planned. |
| Money/currency, lazy associations, FK indexing | PASS | UI displays server-returned INR values only; database practices remain unchanged. |
| DB constraints | N/A | No persistence change. |
| Deny-by-default, method security, ownership checks | PASS | Server authorization remains unchanged; client route guards are UX only. |
| Password handling and authentication throttling | PASS | Reuse existing auth endpoints and generic failures; no password policy or backend security change. |
| Client-supplied price, owner, status, role or total | PASS | Not sent; totals and eligibility are rendered from server responses. |
| State machines and idempotency | PASS | Reuse existing order/payment/Buy Again state and keys; persist minimal recovery metadata before each protected write. |
| Stock atomicity and balance locking | N/A | Existing backend invariant; no client-side stock mutation. |
| PAN/CVV/password/token/secret storage or logging; gateway port | PASS | No PAN/CVV fields, no persistent mock tokens, no payload logging; backend mock gateway is untouched. |
| Problem Details, CORS, actuator/docs exposure | PASS | Render typed API errors safely; local dev proxy avoids broader CORS; no server exposure change. |
| Secrets/dependency provenance | PASS | No secret in Vite environment or repository; verify package names, peer compatibility, lockfile and `npm audit` before implementation. |
| Focused/UI/browser/PostgreSQL/security tests | PASS | Test plan includes UI states, identity changes, retries, disposable PostgreSQL journeys and API regression; tests are not yet run. |
| Clock, money types, comments/suppressions | N/A | No frontend clock authority or server money implementation is introduced. |
| Actual commands/results recorded | PASS | Existing 40-test baseline is distinguished from all frontend and full-suite checks not yet run. |

**Gate result**: PASS for planning and design. This does not claim implementation or UI behavior is verified.

## Architecture and Design

### Browser/API boundary

The browser is a presentation client only. `api/openapi.yaml` remains the contract source; `openapi-typescript` generates schema types and `openapi-fetch` provides typed requests. A small shared API layer applies the same-origin base path, credentials, CSRF header for unsafe calls, cancellation signal, and typed error conversion. It does not duplicate business rules or return success-shaped fallbacks.

For local development, configure Vite's `server.proxy` for `/api` to the backend at `http://localhost:8080`. Use an explicit local host and strict port; never set `allowedHosts: true` or `host: true` for convenience. The production deployment topology is not decided by this feature; same-origin proxying is preferred, and any cross-origin deployment must use the backend's explicit credentialed CORS allowlist.

### Application structure and state

- React feature modules follow the approved `src/app`, `src/features/{catalog,product,cart,payment,orders,auth}`, and `src/shared/{ui,lib,api}` structure. Cross-feature imports use public `index.ts` exports.
- React Router Data Mode owns route hierarchy, URLs, nested layouts and navigation. Query fetching/cache and server synchronization belong to TanStack Query; do not implement a second competing server cache in route loaders.
- Query keys include the current member identity where data is private. On logout, confirmed session expiry or identity change, cancel in-flight requests and clear the query cache before rendering a different identity. Propagate `AbortSignal` through the typed fetch layer and guard late responses.
- Store only search/filter/sort/page state in the URL. Never put passwords, session/CSRF tokens, mock tokens, address data or private order contents in URLs.
- UI values derived from basket/order responses are computed during render; do not maintain a second client price/total/eligibility source. Loading, empty, validation, authorization, unavailable-service, pending, success and failure states are explicit.
- Component errors use an error boundary; API failures remain typed, user-actionable states and are not swallowed.

### Authentication, CSRF and recovery

1. Establish the current session from the existing member/session endpoint; unauthenticated visitors remain guests. Fetch the CSRF bootstrap endpoint before the first unsafe operation and read the CSRF cookie only to echo its value in the required header.
2. Registration does not imply sign-in. On sign-in, rely on the server's one guest-basket transfer; then invalidate/refetch session and basket queries. Never perform a second transfer.
3. Before order placement, payment, or Buy Again, create a quoted UUID key and save a versioned recovery record under the authenticated member's namespace. Retain only the operation kind, key, required resource UUIDs and the minimum same-intent fields: checkout review fingerprint/address UUID; payment method and mock-outcome enum; or source-order UUID. These are not session credentials, and the OpenAPI contract defines the review token as a fingerprint, not an authorization credential. Do not persist payment token, password, cookie, CSRF token, address contents, order response, or full checkout response.
4. On reload/reopen while the owning session remains active, replay the identical operation with its original key and intent. A retry is never a new key. Payment recovery recreates a mock token from the stored outcome enum; the backend contract says an existing same-key payment ignores a replacement token. If the result is still processing/unknown, retain the key and offer a deliberate same-operation status/recovery action. A declined result is final for that attempt; a new attempt requires a distinct explicit user action and key.
5. On explicit logout, detected expiry or member mismatch, remove that member's recovery record and all private query state. A later sign-in starts with authoritative order/cart reads; never replay another member's metadata. A malformed record is not submitted; expose a recovery error and remove it safely.

No recovery endpoint is proposed: the existing order placement, payment and Buy Again operations persist/replay same-key submissions, and existing owner-authorized order/cart reads provide the authoritative current view. The UI does not invent a payment status or claim a result when the API is unresolved.

### Format identifier and compatibility

Add the existing book-format UUID to the public `BookDetail.formats[]` schema and read projection only. Keep the existing format label, price, currency, visibility, ordering and stock privacy unchanged. The front end passes this server-supplied UUID to the existing basket operation; it never infers an ID.

This is response-only and needs no schema/data migration. Update contract/conformance and book-detail tests to prove the ID matches the selected purchasable format and that prior fields/visibility are unchanged. Deploy the backend contract/provider change before enabling the UI. Rollback is to remove the added response property and generated UI usage; no stored data needs reversal. Since strict contract consumers may validate `additionalProperties: false`, verify existing generated consumers and contract conformance before release; do not silently broaden unrelated schemas.

### Accessibility, content and privacy

Use semantic elements, associated labels and field errors, visible keyboard focus, announced cart/payment changes, safe HTTP(S) catalogue image links, and responsive layouts that preserve controls at 320 CSS px. Follow the approved dark-theme guidance: measure at least 4.5:1 normal-text and 3:1 large-text/UI-component contrast, and 24×24 CSS-pixel minimum targets. Apply appropriate autocomplete attributes to address fields; the mock-payment UI has no credential fields. Implement payment-method tabs using the WAI-ARIA APG keyboard interaction pattern. Run axe on every in-scope journey page and its relevant interactive states, then complete manual keyboard/focus review; automated scans are not certification.

The mock payment page clearly identifies each action as simulated, offers only the existing methods and explicit simulation outcomes, and contains no card/bank/wallet credential inputs. Never log request bodies, passwords, session/CSRF values, idempotency keys, mock tokens or private API responses.

## Project Structure

### Documentation (this feature)

```text
specs/009-frontend-shopping/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/
    └── customer-journey.md
```

`tasks.md` is intentionally not created by this planning stage; it is produced by `/speckit-tasks` only after this plan is approved.

### Source Code (repository root)

```text
api/
└── openapi.yaml                         # contract source; approved format-id addition only
backend/
├── src/main/java/com/bookworm/catalog/book/
│   ├── BookDetailRepository.java        # planned format UUID projection
│   ├── BookDetailData.java              # planned format UUID field
│   └── BookDetailService.java           # planned response mapping
└── src/test/java/com/bookworm/catalog/
    └── CatalogueBookDetailIntegrationTest.java  # existing detail integration coverage; extend as needed
frontend/
├── package.json
├── package-lock.json
├── vite.config.ts
├── tsconfig.json
├── playwright.config.ts
├── src/
│   ├── app/                             # router, providers, app shell
│   ├── features/
│   │   ├── auth/
│   │   ├── catalog/
│   │   ├── product/
│   │   ├── cart/
│   │   ├── payment/
│   │   └── orders/
│   └── shared/
│       ├── api/                         # generated types + typed client
│       ├── lib/
│       └── ui/
├── tests/                               # Vitest, Testing Library, MSW
└── e2e/                                 # isolated Playwright user journeys
```

**Structure Decision**: Separate `frontend/` SPA because the backend is already an independent Spring application and the approved frontend standards prescribe a separate Vite app. Keep business domains in feature folders, shared primitives in `shared/`, generated contract types in `shared/api/`, and browser journeys under `e2e/`. Do not add a component framework, global state framework, backend endpoint or deployment package without new evidence and approval.

## Verification Strategy and Traceability

The five user stories and all measurable criteria are linked to concrete journeys and assertions in [contracts/customer-journey.md](./contracts/customer-journey.md) and [quickstart.md](./quickstart.md). The critical preservation checks are: exact format identity, one guest basket transfer, server-owned prices/benefits, owner-only data, no stale/foreign cache, same-key retry of each protected write, no false payment success, no private recovery data beyond the allowed envelope, and no loss of existing API response behavior.

## Complexity Tracking

No constitution violations or exceptions. The new frontend is explicitly required by the approved capstone stack; no additional backend project or abstraction layer is proposed.
