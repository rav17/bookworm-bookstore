# Design Document

## Overview

Deliver the first F-009 customer shopping slice as a React 19, TypeScript and Vite single-page application in `frontend/`, backed by the existing Spring Boot customer API. Generate the TypeScript API types from `api/openapi.yaml`, use TanStack Query for server state and React Router Data Mode for navigation, and preserve the backend as the authority for identity, visibility, basket contents, prices, benefits, delivery, orders and payment status.

The only planned backend/contract change is the approved compatible catalogue-read addition: return each purchasable format's existing UUID from book detail and preserve all current visibility, price and availability behavior. No schema migration, new business endpoint, deployment, or deferred F-007/F-008 UI is in scope. Submission retries reuse each member/operation-scoped idempotency key and the same intent; minimal, non-secret recovery metadata is stored per member and removed when that session ends.

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-08 | **Spec**: [spec.md](requirements.md)

**Input**: Approved feature specification from `specs/009-frontend-shopping/spec.md`.

**Approval boundary**: Plan approved for task generation on 2026-12-08. This authorized `/speckit-tasks` only; implementation required review and explicit approval of the generated tasks and cross-artifact analysis.

**Approved dependency adjustment (2026-12-08)**: After registry metadata confirmed `openapi-typescript@7.13.0` requires TypeScript `^5.x`, the user approved TypeScript 5.9.3 instead of the incompatible TypeScript 6.0.3 candidate. Keep `openapi-typescript` + `openapi-fetch`; no other architecture or scope changes are approved by this adjustment.

**Initial MVP implementation authorization (2026-12-08)**: In response to the implementation-scope gate, the user delegated scope selection with “do what you feel is good for the project.” The bounded scope selected at that gate was Setup, Foundation and US1; US2–US5, polish and publication/deployment were unauthorized at that time.

**Subsequent implementation authorizations (2026-12-09)**: US2 tasks T020–T023 and US3 tasks T024–T030 were separately approved and implemented. Following review of the US4 requirements, task coverage, API contracts and current frontend baseline, the user approved US4 tasks T031–T035 only on 2026-12-09. US5, T041–T043, publication and deployment remain unauthorized.

**Additional US5 authorization**: After review of the order-flow requirements and T036–T040 coverage, the user approved implementation of T036–T040 only. T041–T043, publication and deployment remain unauthorized.

**Additional cross-cutting authorization**: The user directed execution of the next planned requirement set; this authorizes T041–T043 only. Publication, deployment and work beyond these tasks remain unauthorized.

**Additional convergence authorization**: After reviewing the Phase 10 and Phase 11 findings, the user approved T051–T054. This authorizes the listed browser regressions, deterministic low-stock fixture, related E2E account/basket isolation, and specification-status reconciliation; publication, deployment and other work remain unauthorized.

**Approved US4 design adjustment (2026-12-09)**: The user approved a minimal zero-payable recovery variant in the existing member-scoped payment record: `{ kind: "payment", key, orderId, notRequired: true }`. It persists the same idempotency intent before the bodyless payment call without inventing a method, mock outcome or token. Positive-payable payment recovery retains its existing required method/outcome fields. This reconciles the zero-payable API requirement with FR-011 and the existing recovery-before-write invariant; no backend contract or endpoint changes.

## Technical Context

**Language/Version**: TypeScript 5.9.3; Node.js 22.23.5 LTS minimum project runtime. Planning-time baseline (2026-12-08): Node.js 24.14.1 was installed; the frontend application had not yet been installed or exercised.

**Primary Dependencies**: React/React DOM 19.3.1; Vite 8.4.2 with `@vitejs/plugin-react` 6.3.1; React Router 8.5.3 (Data Mode); TanStack Query 5.108.7; TypeScript 5.9.3 with `openapi-typescript` 7.13.0 and `openapi-fetch` 0.17.0. Test candidates: Vitest 5.1.2, Testing Library React 16.3.3 and user-event 14.6.14, MSW 3.0.10, Playwright Test 1.65.2 and `@axe-core/playwright` 4.14.1. These are registry versions observed on 2026-12-08, not installed or lockfile-pinned; validate the complete peer/dependency set before pinning in the implementation phase. TypeScript 6.0.3 was not selected because the chosen OpenAPI generator's declared peer range excludes it; defer TypeScript 7 until its documented ecosystem/configuration gotchas are verified.

**Storage**: Existing PostgreSQL 18 backend remains the sole business-data store. The browser may retain only the minimal, versioned, member-scoped submission recovery envelope described in [data-model.md](#data-models); never persist credentials, payment tokens, private response bodies, or address contents.

**Testing**: Vitest + Testing Library + MSW for component/interaction tests; Playwright for isolated browser journeys and axe scans; generated-client/type checks; existing Maven/JUnit and PostgreSQL Testcontainers regression suites for the API addition. Focused pre-implementation backend baseline: 40 tests passed, recorded in [research.md](#research). There is no frontend baseline.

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

## Constitution Check

### Pre-research gate

| Principle/check | Result | Evidence / application |
|---|---|---|
| I. Intent before implementation | PASS | Approved [spec.md](requirements.md) defines US1–US5, FR-001–FR-019 and SC-001–SC-006. No application edits are authorized at this gate. |
| II. Evidence-based brownfield change | PASS | Existing API, session/CSRF flow, idempotency records, format-ID gap, engineering standards and 40-test backend baseline are recorded in [research.md](#research). |
| III. Verifiable outcomes | PASS | Design links stories/requirements to focused UI, browser, accessibility and backend regression checks in [quickstart.md](#testing-strategy); only actual baseline results are reported as run. |
| IV. Bounded exploration | PASS | This is a bounded implementation plan, not an exploratory prototype. Hosting, live payment and deferred UI remain out of scope. |
| V. Explicit review/scope control | PASS | Plan approval precedes `/speckit-tasks`; task analysis plus separate approval precede implementation. |
| VI. Stack and AI-codegen checklist | PASS | Uses the approved React + TypeScript + Vite stack, OpenAPI-first types, and the applicable checklist below. Server-only checklist items are explicitly N/A for frontend work and remain backend invariants. |
| Security / money / ownership MUSTs | PASS | Backend remains authoritative; no card PAN/CVV, real credentials, secret, price, owner, or status is accepted from the UI as authority. |

### Phase 1 design re-check (pre-implementation)

| AI-codegen checklist item (engineering standards §10) | Result | Planned control |
|---|---|---|
| Trace to requirement and acceptance criterion | PASS | Every UI flow maps to FR/US/SC in [contracts/customer-journey.md](#interfaces). |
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

## Complexity Tracking

No constitution violations or exceptions. The new frontend is explicitly required by the approved capstone stack; no additional backend project or abstraction layer is proposed.

## Research

### F-009 Shopping MVP - Pre-specification Evidence

#### Stage and scope decision

This is brownfield integration of a new customer UI with the existing
bookstore backend. It is not an approved implementation plan.

On 2026-12-07 the user selected `shopping_mvp` after reviewing the roadmap
and the choice between a bounded shopping journey and all customer screens
through F-008. That choice authorized specification drafting/review only. The
[specification](requirements.md) makes F-007/F-008 UI increments explicit deferrals.

After reviewing the completed artifacts, scope, validation and limitations,
the user selected `approve_spec` on 2026-12-07. The specification, including
the narrow format-identity addition, is approved for planning. No plan,
task generation or implementation approval has been granted.

No application source, backend contract or existing diagram was edited.
The workspace already contained extensive changes from earlier features;
they are preserved. Copilot integration selection preserved customized
infrastructure files and resolved the existing specification template.
No feature branch, commit, push, deployment or dependency installation ran.

#### Evidence reviewed and integration boundaries

| Evidence | Observed boundary / implication |
|---|---|
| [Roadmap, section 7](../../../docs/solution-plan.md#7-delivery-roadmap) | F-009 is required; the first UI slice is the shopping journey over existing backend features. F-010 delivery is separate. |
| [Current architecture registry](../../../docs/architecture/solution/current/index.md#view-registry) | All F-008-affected views are recorded as accepted. Do not regenerate earlier stages or treat a proposed frontend as current architecture. |
| [Frontend standards, section 8](../../../docs/engineering-standards.md#8-frontend-rules-ui-is-in-scope--decision-d-1) | Existing stack, generated-client, session/CSRF, accessibility and testing rules govern planning. Versions and primary-source guidance must be rechecked before code generation. |
| [OpenAPI customer operations](../../../api/openapi.yaml) | Existing discovery, auth, member addresses, cart/benefits, quote/placement, payment, history and Buy Again operations are the integration boundary. No new business workflow is needed for the selected slice. |
| [AuthenticationController](../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) | Sign-in uses session protection, performs the server-side guest basket transfer, then saves the security context. Logout invalidates the session and clears CSRF state. The UI must not implement another transfer. |
| [F-004 data model](../../../specs/004-cart-pricing/data-model.md) | Cart lines use format IDs; same-book formats share stock. Sign-in merges may exceed current stock and remain visible as unavailable, not truncated. |
| [Checkout and payment contract](../../../api/openapi.yaml) | Checkout requires an owned address only for physical formats. Placement rejects stale reviews. Placement, payment and Buy Again take quoted UUID idempotency keys. Payable amount/status are server-owned. |
| [MockPaymentGateway](../../../backend/src/main/java/com/bookworm/payment/adapter/mock/MockPaymentGateway.java) | Payment uses allowlisted simulated tokens and supports successful, declined and unresolved/reconciled outcomes. There is no real credential-entry requirement. |
| [F-008 specification](../../../specs/008-personalisation-engagement/spec.md) | Existing curated ratings remain separate from review aggregates. Review-reading screen integration belongs to a later F-009 increment under the selected scope, not this shopping MVP. |

Graphify was queried first using:

```powershell
graphify query "React frontend UI authentication catalogue cart checkout OpenAPI" --budget 1600
```

It found 508 related nodes, truncated to 41 within the requested budget,
including the planned frontend learning-path entry and existing backend
contract/controller/tests. The result was only a navigation aid; direct
source and contract reads above determine the integration findings.
A repository file search found no `package.json`; there is no existing
frontend test/build baseline to run.

#### Integration gap: selected book format

The public `BookFormat` schema in [the contract](../../../api/openapi.yaml)
currently contains only `format` and `price`. The cart mutation
`PUT /api/v1/cart/items/{bookFormatId}` requires the format UUID.

This is also visible in the implementation:

- [BookDetailRepository](../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java)
  selects `format_code`, `price_amount` and `currency_code`, not `book_format.id`.
- [BookDetailData.FormatData](../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailData.java)
  carries only format, amount and currency.
- [BookDetailService](../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java)
  maps only those values into the public response.
- [The F-004 task record](../../../specs/004-cart-pricing/tasks.md) explicitly preserved
  public catalogue responses while adding internal cart-offer reads.

**Approved specification scope for planning:** permit the minimum
compatible catalogue-read addition that lets the UI identify a selected
format. Do not infer UUIDs from fixture conventions, hardcode mappings,
query the database from the UI or change cart identity semantics.

Planning must define the exact additive contract/projection change, generated
client compatibility, regression assertions and rollback. Existing visibility
checks, format prices and stock privacy must be preserved. No schema/data
migration is expected from exposing an already-existing identifier; that
remains a planning conclusion to verify, not an implemented change.

#### Actual baseline checks

The following focused selector ran successfully during specification
preparation. From the repository root in Windows PowerShell:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
$env:MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'
Set-Location 'backend'
.\mvnw.cmd -B -ntp -o '-Dtest=ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test
```

| Test class | Tests | Failures | Errors | Skipped | What the result establishes |
|---|---:|---:|---:|---:|---|
| ContractValidityTest | 7 | 0 | 0 | 0 | Existing contract/schema validity checks pass. |
| ContractConformanceSliceTest | 9 | 0 | 0 | 0 | Health-controller web-slice response and shared contract checks pass; this is not full business-controller conformance. |
| SecurityDenyByDefaultTest | 24 | 0 | 0 | 0 | Existing public-route/protected-route and CSRF/security web-slice checks pass. |
| **Total** | **40** | **0** | **0** | **0** | **Focused baseline passed; not a full build or purchase journey.** |

Exact summary lines:

```text
[INFO] Tests run: 40, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  55.935 s
```

**Pre-existing failures:** none in this selector.

**Warnings/limits observed:** OpenAPI 3.1 generator support is reported as
beta; existing generator defaults for JSON inclusion/null handling and
`Failed to get the schema name: null` warnings remain. The aggregate SBOM
goal was skipped because this run was offline. Neither that skip nor the
test pass is a dependency-vulnerability or full security review.

**Not run:** full backend `clean verify`, PostgreSQL integration tests,
browser purchase journey, frontend type-check/lint/build/tests, accessibility
checks and dependency scans. There is no frontend implementation yet.
Earlier F-008's 589-test verification is historical evidence in
[its task record](../../../specs/008-personalisation-engagement/tasks.md), not a rerun here.

#### Planning checklist after specification approval

- [x] Rechecked official documentation for the mandated frontend stack,
  generated client, session/CSRF handling, accessibility and test tooling;
  verified candidate package/runtime compatibility without installing packages.
- [x] Designed minimal non-secret, member-scoped recovery metadata and
  same-key retry/reconciliation rules for placement, payment and Buy Again.
- [x] Selected UI navigation/server-state/error patterns and documented an
  isolated disposable-data browser-test setup.
- [x] Defined the exact contract/read projection addition, compatibility
  checks, preserved behavior and rollback for format identity.
- [x] Kept review/wishlist/follow/personalization/cancel/return screens
  deferred and preserved existing F-007/F-008 visibility/status behavior.

#### F-009 plan research (2026-12-08)

This section completes Phase 0 research for the approved shopping MVP. No
application code or dependency manifest was changed, and no dependency was
installed. The registry versions below are observations made during planning,
not an approved lockfile.

##### Decisions and alternatives

| Topic | Decision | Rationale and alternatives considered |
|---|---|---|
| UI architecture | React 19 + TypeScript + Vite SPA, matching the approved capstone stack. Use React Router Data Mode for route structure/navigation and TanStack Query for server-state cache, mutations and invalidation. | No SSR requirement exists. React Router Data Mode is appropriate for a client SPA; letting TanStack Query own server data avoids a second independent cache in route loaders. Redux or a custom global server cache adds no required capability. |
| API client | Generate OpenAPI types with `openapi-typescript` from `api/openapi.yaml`; use `openapi-fetch` for type-checked operations and a small shared request wrapper. | Keeping the contract as the source prevents handwritten request/response drift. Orval is an acceptable alternative, but its generated hooks would overlap with the explicit TanStack Query state design; it is not selected. |
| Session and CSRF | Keep server-issued HttpOnly session cookies and existing CSRF bootstrap/cookie/header behavior. Use the existing member/session endpoint to establish identity. | Do not move session credentials into browser storage or introduce JWT/local authentication state. The development proxy makes local calls same-origin from the browser. |
| Development API origin | Vite proxy `/api` to the backend at `http://localhost:8080`; use explicit local hosts and strict port behavior. Keep the existing backend CORS allowlist for any later cross-origin deployment. | A wildcard CORS origin or Vite `allowedHosts: true` would weaken the existing boundary. Production hosting is outside the approved scope, so a production origin is not invented here. |
| Submission recovery | No new status/recovery API is planned. Persist a minimal, non-secret per-member operation envelope before each protected write and replay the identical request with the same key while that session remains active. Clear it on logout, expiry or identity mismatch. | The order transaction stores the member-scoped order key and resulting order ID; payment submissions store the member/order/key/status; Buy Again stores the member/key/fingerprint. The current OpenAPI contract says same-key placement and payment replays return/reconcile the original operation, and Buy Again replay returns the current cart without applying the merge twice. A new endpoint would duplicate existing business behavior. On an unresolved payment, same-key replay is the status/recovery action; never start a fresh key until the previous outcome is known. |
| Recovery data | Store only operation type, member namespace, quoted UUID key, required order/address UUIDs, checkout review fingerprint, payment method and mock outcome enum. Never store the payment token, private response, address content, session cookie, CSRF token or password. | The contract explicitly describes `reviewToken` as a stale-review fingerprint, not an authorization credential. Store it only as needed to replay the same placement. Payment uses a newly mapped mock token in request memory; the server contract says a same-key replacement token is ignored. |
| Component styling | Use semantic HTML and focused CSS modules/plain CSS; do not add a component system until a concrete UI need is established. | A third-party component framework increases dependency and styling surface without an approved design requirement. |
| US1 add-to-basket quantity (implementation decision, 2026-12-08) | The product page reads the current basket and treats its quantity field as the desired final basket quantity for the selected format: **Add to basket** when the format is absent, **Update basket quantity** when present, with the current basket quantity shown. Submission is disabled until the basket has loaded. An unavailable book (`available: false`) shows an explicit unavailable state and no add action. | `PUT /api/v1/cart/items/{bookFormatId}` sets a replay-safe final quantity, not an increment, and the server rejects stock-exceeding increases. A client-side read-add-write increment was rejected because it is not replay-safe and can race with other tabs; silently overwriting an unseen existing quantity was rejected as misleading. Recorded as an implementation-level deviation within the approved contract; no API change. |
| Same-origin request base and fetch binding (implementation decision, 2026-12-08) | The typed client and CSRF bootstrap resolve requests against `window.location.origin` and resolve `fetch` at call time. | Vitest 5's jsdom environment uses Node's `Request`, which rejects relative URLs, and `openapi-fetch` otherwise captures `globalThis.fetch` at client creation, bypassing MSW. Both changes keep requests same-origin in the browser and through the Vite proxy. |
| Development proxy keeps the browser host (implementation decision, 2026-12-09) | `frontend/vite.config.ts` proxies `/api` with `{ target: "http://localhost:8080", changeOrigin: false }`. | Vite's string shorthand enables `changeOrigin`, so the API saw `Host: localhost:8080` with `Origin: http://127.0.0.1:5173`, classified the unsafe cart `PUT` as cross-origin, and returned 403 `Access denied` (observed in E2E run 2). Adding `http://127.0.0.1:5173` to the backend CORS allowlist was rejected because the approved design keeps local calls same-origin and does not widen CORS. |
| Catalogue language/format filter options (implementation decision, 2026-12-08) | Language and format selects list the known codes (`catalogSearch.ts`, `shared/lib/format.ts`) plus any value already present in the URL. | No listing endpoint exists for languages or formats, and FR-019 limits API changes. A well-formed but unlisted URL value is kept and shown as an option; unsupported keys and malformed values are dropped by `parseCatalogSearch` with a visible notice. |
| Identity-scoped catalogue, product and cart queries (implementation decision, 2026-12-08) | All US1 queries carry `meta: { private: true }`, so the session provider clears them when the signed-in identity changes. The app shell renders routes only after the session query settles, and the root route supplies `HydrateFallback`. | Catalogue visibility can depend on member entitlements (`access_policy`), so a cached public view must not outlive an identity change. React Router 8.5.3 renders nothing for a lazy matched route without a hydrate fallback. |
| Additional focused US1 modules (implementation decision, 2026-12-08) | Besides the files named in T018/T019, US1 adds `BookGrid.tsx`, `CatalogFilters.tsx`, `RelatedBooks.tsx`, `features/catalog/index.ts`, `AddToBasketForm.tsx`, `features/product/index.ts` and `features/cart/quantity.ts`. | Keeps page components small and lets routes lazy-load feature entry points. `parseQuantity` lives outside the component module because React Fast Refresh lint requires component files to export only components. No new dependency or API. |
| E2E harness data and process control (implementation decision, 2026-12-09) | `environment.ps1` inserts one `ENTITLEMENT_ONLY` book (IDs in `e2e/fixtures.ts`) into the run-owned database only, then confirms the row exists; sets `BOOKWORM_SESSION_COOKIE_SECURE=false` for the loopback-HTTP run; checks that a PID is the run's backend JAR before stopping it; and waits on the process object's exit state. | Restricted and missing books both return 404, so the parity test is meaningful only if the restricted row is proven present. A `Secure` session cookie is not returned over plain HTTP. E2E run 2 showed that `[Nullable[int]]` parameters are unwrapped (`.HasValue` was never true, leaving the JVM running), and run 3 showed `Get-Process -Id` still listing a killed process while handles were open. |
| Deterministic stock and authentication fixtures (T054) | The E2E bootstrap now creates a public low-stock book/format in the run-owned database with stock 12; the merge journey uses this fixture instead of mutable catalogue inventory. Member journeys reuse the existing run-scoped worker identities and clean shared basket state between tests. | The first full run exposed both mutable stock and registration-throttle exhaustion from per-test account creation. Keep production authentication limits unchanged; isolate stock in the disposable database, reuse worker accounts, and clean test-owned basket state. The final full browser regression passed 28 tests with no HTTP 429. |
| Tests | Vitest + Testing Library + MSW for focused component/state tests; Playwright + axe for isolated browser journeys and accessibility evidence; existing Maven/PostgreSQL tests remain authoritative for backend behavior. | Unit-only tests cannot prove session, CSRF, contract, reload or purchase integration. Automated axe is paired with manual keyboard/focus review because it cannot find every accessibility issue. |
| Runtime/tool versions | Candidate Node 22.23.5 LTS, React/DOM 19.3.1, TypeScript 5.9.3, Vite 8.4.2, React Router 8.5.3, TanStack Query 5.108.7, openapi-typescript 7.13.0, openapi-fetch 0.17.0, Vitest 5.1.2, Testing Library React 16.3.3, user-event 14.6.14, MSW 3.0.10, Playwright Test 1.65.2, and axe Playwright 4.14.1. | Node 22.23.5 satisfies the observed Vite (`^20.19.0 || >=22.12.0`), Vitest (`^22.12.0 || ^24.0.0 || >=26.0.0`) and React Router (`>=22.22.0`) runtime ranges. Registry metadata shows `openapi-typescript@7.13.0` declares TypeScript `^5.x`; TypeScript 6.0.3 is therefore incompatible by its declared peer range. On 2026-12-08 the user approved TypeScript 5.9.3 to preserve the selected OpenAPI generator/client strategy; TypeScript 7 remains deferred pending its documented ecosystem/configuration gotchas. Recheck all package peers, exact patch versions, and advisories before lockfile creation. |

##### Existing behavior and idempotent recovery evidence

- `POST /api/v1/orders` requires a quoted UUID `Idempotency-Key`. Its operation
  record is scoped by member and key and points to the created order. Repeating
  the same key/instructions replays the original order; changing instructions
  with that key is rejected. The placement transaction writes the order and
  submission record atomically.
- `POST /api/v1/orders/{orderId}/payments` requires a member-scoped key. The
  contract states that same-key replay returns or reconciles the original
  operation and ignores a replacement mock token. Payment submissions record
  member, order, key, fingerprint and status; unresolved attempts are
  reconciled asynchronously.
- `POST /api/v1/orders/{orderId}/buy-again` requires a member-scoped key.
  The service checks the submission before merging and returns the current
  cart on a same-fingerprint replay; it does not add the original quantities
  a second time.
- These semantics support the bounded browser recovery envelope described
  above; the frontend must never generate a replacement key for an uncertain
  retry. A new payment attempt after a definitive decline is an explicit new
  user action.
- If logout or detected session expiry ends the owner session, FR-018 requires
  clearing its recovery envelope. The next authenticated view must be rebuilt
  from owner-authorized order/cart reads; it must not replay retained metadata
  from another identity.

The evidence was checked in `api/openapi.yaml`,
`OrderPlacementTransactionService`, `OrderSubmission`,
`PaymentSubmission`, `PaymentApplicationService`,
`PaymentReconciliationService`, `OrderBuyAgainService`, and
`CartBuyAgainService`. It confirms the planned reuse boundary; it is not a
new backend test or a claim that reload recovery has been implemented.

##### Format identifier compatibility

The current detail response's `BookFormat` requires only `format` and
`price`; the basket write requires the format UUID. The minimum implementation
is to add that existing UUID to the detail read projection, DTO and OpenAPI
response schema. It requires no database migration. Keep the response change
isolated to detail formats, verify existing consumers and strict schema
validation (`additionalProperties: false`), preserve all existing fields and
visibility checks, and deploy the provider before the UI. Rollback removes
the field and generated UI usage; it does not require data restoration.

##### Official technology/security/accessibility guidance checked

| Source | Finding applied to this plan |
|---|---|
| [React: Thinking in React](https://react.dev/learn/thinking-in-react), [You Might Not Need an Effect](https://react.dev/learn/you-might-not-need-an-effect), [React versions](https://react.dev/versions) | Derive values from props/query data during render; reserve Effects for synchronization with external systems; use a clear component hierarchy. |
| [TanStack Query overview](https://tanstack.com/query/latest/docs/framework/react/overview) | Use it for fetching, caching, synchronization and mutations of server state, not for a duplicate client authority. |
| [React Router modes](https://reactrouter.com/start/modes) | Data Mode provides route/data capabilities without requiring a framework/SSR; this plan uses it primarily for routing while TanStack Query owns the server cache. |
| [openapi-typescript](https://openapi-ts.dev/introduction), [openapi-fetch](https://openapi-ts.dev/openapi-fetch/) | Generate types from the OpenAPI contract and call operations with inferred request/response types. |
| [Vite server options](https://vite.dev/config/server-options#server-proxy), [Vite env and modes](https://vite.dev/guide/env-and-mode) | Use `server.proxy` for local API forwarding; only non-secret build-time values may use `VITE_*`; restrict allowed hosts rather than setting `true`. |
| [Vitest guide](https://vitest.dev/guide/), [Testing Library principles](https://testing-library.com/docs/guiding-principles/), [MSW](https://mswjs.io/docs/) | Test user-observable behavior; fail on unhandled mocked requests; keep mocks at the network boundary. |
| [Playwright best practices](https://playwright.dev/docs/best-practices), [Playwright accessibility testing](https://playwright.dev/docs/accessibility-testing), [Playwright API testing](https://playwright.dev/docs/api-testing), [`@axe-core/playwright`](https://www.npmjs.com/package/@axe-core/playwright) | Prefer user-visible locators and isolated tests; use API setup/assertions where useful; automated accessibility checks supplement, not replace, manual assessment. |
| [WCAG 2.2 Understanding Reflow](https://www.w3.org/WAI/WCAG22/Understanding/reflow.html) and approved engineering standards §8 | Preserve content/function at 320 CSS px; meet the project contrast and target-size rules; test keyboard/focus manually. |
| [OWASP React Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/React_Security_Cheat_Sheet.html), [Cross-Site Scripting Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html), [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), [Spring Security CORS](https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html) | Avoid raw HTML injection, validate URL schemes, retain cookie/CSRF protections, and keep credentialed CORS explicit. |
| [npm ci](https://docs.npmjs.com/cli/commands/npm-ci), [Node.js releases](https://nodejs.org/en/about/previous-releases) | Commit a lockfile and use `npm ci`; choose a supported LTS runtime compatible with Vite, Vitest and Router. |

##### Registry/runtime observations

`npm view` reported the candidate versions above on 2026-12-08. Vite 8.4.2
requires Node `^20.19.0 || >=22.12.0`; Vitest 5.1.2 requires
`^22.12.0 || ^24.0.0 || >=26.0.0`; React Router 8.5.3 requires Node
`>=22.22.0`. The observed React plugin was `@vitejs/plugin-react` 6.3.1
with a Vite 8 peer range. TypeScript 5.9.3 satisfies the declared peer range
of `openapi-typescript@7.13.0` (`^5.x`); TypeScript 6.0.3 was rejected for
that dependency combination. These are registry
metadata checks only: no install, lockfile resolution, build, type-check,
audit or browser test was run.

##### Remaining constraints and implementation risks

- The same-key recovery promise depends on persisting the key before sending
  the request and on clearing it only when the owning session ends or the
  result is definitively reconciled. The UI must surface storage write/read
  failures rather than silently submit without recovery protection.
- A response-only required schema property is expected to be additive, but
  strict consumers may reject an unexpected property because the schema
  disallows additional properties. Contract and consumer regression tests
  must establish compatibility before provider release.
- Production hosting/origin, CSP deployment policy, and release ordering
  beyond backend-before-frontend remain undecided and outside this feature.
- The 40-test backend baseline above is historical pre-change evidence. Current
  F-009 validation and remaining out-of-scope checks are recorded in
  [Convergence verification](#convergence-verification-t046t050) and the
  [validation quickstart](#testing-strategy).

#### Convergence verification (T046–T050)

##### T050: `BookDetail` consumer inventory and compatibility

The API source of truth is [`api/openapi.yaml`](../../../api/openapi.yaml):
`BookFormat` requires `id`, `format` and `price`, declares `id` as UUID, and
sets `additionalProperties: false`; `BookDetail` also sets
`additionalProperties: false` and requires its `formats` list. The frontend
types are generated from this contract.

In-repository producer and consumer path:

1. [`BookDetailRepository`](../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java)
   reads `book_format.id` as a UUID and includes it in `FormatData`.
2. [`BookDetailService`](../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java)
   maps each format UUID into the generated contract `BookFormat`; the
   [`CatalogueController`](../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java)
   returns the generated `BookDetail`.
3. [`CatalogueBookDetailIntegrationTest`](../../../backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java)
   asserts the exact response UUIDs, format codes and that each UUID is
   accepted unchanged by `PUT /api/v1/cart/items/{bookFormatId}`.
4. The generated frontend schema feeds
   [`productApi.ts`](../../../frontend/src/features/product/productApi.ts),
   [`ProductDetailPage.tsx`](../../../frontend/src/features/product/ProductDetailPage.tsx),
   [`FormatSelector.tsx`](../../../frontend/src/features/product/FormatSelector.tsx)
   and [`AddToBasketForm.tsx`](../../../frontend/src/features/product/AddToBasketForm.tsx).
   The selector value and cart path use the selected server-supplied UUID.
   [`fixtures.ts`](../../../frontend/src/test/fixtures.ts) creates typed details
   for tests.

Repository-wide searches for `BookDetail`, `BookFormat` and the generated
schema showed no other frontend API consumers or alternate response parsers.
The backend's separate catalogue `BookFormat` entity and order/cart format-ID
references are database/business consumers, not additional `BookDetail`
contract consumers. The frontend client is compile-time typed; it does not
perform runtime JSON-schema validation. No runtime validator was added because
that exceeds the authorized slice.

**Verification evidence:**

| Command (run from) | Result |
|---|---|
| `npm run api:types` (`frontend/`) | Exit 0; generated `BookFormat.id` remains required. |
| `git diff --exit-code -- src/shared/api/schema.d.ts` (`frontend/`) | Exit 0; generated schema has no drift. |
| `npm run typecheck` (`frontend/`) | Exit 0; all strict frontend consumers compile. |
| `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test` (`backend/`) | 44 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`. |

##### T046–T049: session, recovery and US1 accessibility checks

- T046 covers member A to member B transitions, cancellation of an in-flight
  private query, removal of cached private data, and an attempted late response.
- T047 covers unsupported store versions, extra/unrecognized operation fields,
  identical same-key replay without rewriting, changed same-key instructions,
  and storage read errors.
- T048 and T049 exact commands and results are in the quickstart validation
  table. The focused responsive test uses an isolated Playwright environment;
  its automated keyboard actions and computed measurements cover only the
  authorized US1 home, catalog, product-detail and restricted/not-found views.
- A 21px-high product back link was found during the first target-size run.
  The shared `.page-back-link` target now has a 44px minimum height; the
  follow-up run found no target smaller than 24×24.

**Scope limitation:** this convergence covered the initial Setup, Foundation
and US1 authorization. US2 tasks T020–T023 were later separately approved,
implemented and verified; US3 tasks T024–T030 are now approved for
implementation. US4–US5, payment keyboard behavior, address autocomplete,
cross-member browser privacy journeys and broader cross-story accessibility
remain unimplemented or deferred.

#### US3 pre-implementation baseline (2026-12-09)

Before beginning the separately approved US3 tasks T024–T030, the existing
backend basket, benefits, address and quote regression tests were run from
`backend/` with the repository's isolated PostgreSQL test setup:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
$env:MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o '-Dtest=CartControllerIntegrationTest,CartPricingIntegrationTest,CartPointsIntegrationTest,MemberAddressIntegrationTest,CheckoutQuoteIntegrationTest' test
```

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| CartControllerIntegrationTest | 5 | 0 | 0 | 0 |
| CartPricingIntegrationTest | 12 | 0 | 0 | 0 |
| CartPointsIntegrationTest | 5 | 0 | 0 | 0 |
| MemberAddressIntegrationTest | 5 | 0 | 0 | 0 |
| CheckoutQuoteIntegrationTest | 2 | 0 | 0 | 0 |
| **Total** | **29** | **0** | **0** | **0** |

Result: `BUILD SUCCESS`. The tests cover existing server-side cart ownership,
quantity and pricing behavior, non-redeeming points previews, owned-address
operations, and quote stability. This is a backend regression baseline, not
evidence of a frontend US3 journey; the new UI and browser journey remain
unimplemented until the approved tasks are completed.

## Data Models

### F-009 Shopping MVP Data Model

This is the planned frontend/API model, not a new database schema. The backend
and `api/openapi.yaml` remain authoritative. There is no migration or change to
business-data persistence.

#### Server-owned entities and read models

| Entity/read model | Source and relationships | Validation/display invariants |
|---|---|---|
| Shopper session | Existing session/member endpoint; visitor is unauthenticated, member has a server-issued identity. | Never derive identity or ownership from URL/form/local state. On bootstrap, reload, logout, expiry or identity change, clear private cached views before rendering another identity. |
| Book detail and purchasable format | Catalogue detail response: book → `formats[]`; planned additive `id` on each format maps to the existing `book_format.id`. | Format selection uses this server UUID and server price. Do not infer identity, fabricate rating/stock/delivery data, or display inaccessible details. Optional values are unavailable when omitted, not zero. |
| Basket | Existing guest/member basket response with format lines and server summary. | Quantity is a positive whole number within API limits. Badge equals returned total quantity. Price/tax/delivery/discount/points/payable are display-only server values. Unavailable lines remain visible and correctable; basket is not stock reservation. |
| Benefit preview | Server-returned coupon/points selection and eligibility associated with the basket. | Preview is not redemption. Display the server's selected state, eligibility, available points and savings; do not calculate or claim benefits locally. |
| Saved address | Member-owned address returned by the existing address endpoints; checkout references an address UUID. | Only select an address returned for the current member. Keep address text only in transient form/query memory; do not put it in a URL or recovery envelope. Digital-only checkout needs no address. |
| Checkout review | Latest server-calculated basket, address, delivery estimate, totals and `reviewToken` fingerprint. | Require deliberate confirmation of current terms. A stale/invalid response invalidates the displayed review and requires a new quote and explicit confirmation. No client-side total or eligibility authority. |
| Order and payment result | Owner-authorized order list/detail and payment result/status from existing endpoints. | Render current status/history from server evidence. Only a definitive successful state is confirmed; declined, processing, unknown, expired and compensation states remain distinct. |
| Buy Again result | Existing all-or-nothing operation returns the current basket at current prices/availability. | A replay with the same key returns the current basket without re-applying additions. No source address, coupon, points, order or payment is copied. |

#### Client-only state

| State | Location/lifetime | Rules |
|---|---|---|
| Catalogue search/filter/sort/page and return location; order-history page and size | URL query parameters/history. | Catalogue values are validated against supported API filters and preserved when opening/leaving a book detail. Order-history page/size are non-sensitive navigation state. Never serialize private order data or recovery metadata. |
| Open form values | React component/form memory. | Preserve safe values after validation errors where appropriate. Password and payment simulation values are transient and never logged or persisted. |
| Server query cache | TanStack Query memory. | Key private data by current member ID. Cancel in-flight queries and clear all private entries on logout, confirmed expiry or identity change. Propagate abort signals and ignore late responses from the previous identity. |
| Submission recovery envelope | Browser local storage, scoped under the current member UUID, only while that server session remains active. | Store only the fields below. Validate version/schema before use. If parsing, quota write or storage access fails, show an actionable error and do not send a protected write without its recovery record. Remove a record when its result is reconciled; remove all records for that owner on logout, detected expiry or identity mismatch. |

#### Submission recovery record

The envelope is deliberately separate from server response/query data. The
canonical idempotency key is a UUID; serialize it as the quoted Structured
Fields string required by the existing contract.

```text
RecoveryStore
  version: 1
  memberId: UUID
  operations: RecoveryOperation[]

RecoveryOperation
  PlaceOrder
    kind: "place-order"
    key: UUID
    reviewToken: 64-character server fingerprint
    addressId?: UUID

  Payment
    kind: "payment"
    key: UUID
    orderId: UUID
    method: existing payment-method enum
    mockOutcome: approved | declined | processing | unknown

  Zero-payable Payment
    kind: "payment"
    key: UUID
    orderId: UUID
    notRequired: true

  BuyAgain
    kind: "buy-again"
    key: UUID
    orderId: UUID
```

The `reviewToken` is defined in OpenAPI as a stale-review fingerprint, not an
authorization credential. The optional address identifier and order
identifier are resource references, not private address/order contents. The
payment outcome is an enum, not the mock token. Generate the transient token
from the outcome only when sending the request.

For a zero-payable payment, persist the explicit `notRequired: true` variant
before the bodyless payment request. Do not add a method, mock outcome or
token; this record exists only to preserve the same idempotency key if the
response is interrupted.

**Never include** a password, session cookie/ID, CSRF token, mock payment
token, PAN/CVV, full API response, order/address contents, contact details,
price breakdown, or credentials. Do not log this envelope or the idempotency
header. Do not store a server response body to make a later screen appear
successful.

##### Recovery lifecycle

1. Generate a new UUID only when the user deliberately starts a new protected
   action. Persist its envelope before making the request.
2. A timeout, reload, reopened page or interrupted response resumes the exact
   operation with the same key and same intent fields. Never convert an
   uncertain retry into a new key.
3. Keep the record while the server reports an unresolved state; provide a
   clear same-operation retry/status action. A definitive decline is
   reconciled; a new payment attempt requires an explicit new user action and
   key.
4. On logout, confirmed session expiry or a different authenticated member,
   clear the old owner's record and private query cache. A malformed record
   is never replayed; surface the problem and remove the invalid record.
5. On reload after a session has ended, do not resurrect that owner's browser
   state. Authenticate first and rebuild from owner-authorized server reads.

#### State transitions

```text
Session: unknown -> guest | member(A)
         member(A) -> logging-out -> guest
         member(A) -> expired -> guest
         member(A) -> member(B) only after cache/recovery cleanup

Protected submission:
  no-intent -> persisted-intent -> sending -> unresolved
  unresolved -> same-key-retry -> definitive-result -> removed
  unresolved -> same-key-retry -> unresolved (retain intent)
  definitive decline -> user chooses new attempt -> new key/new intent
  session ends -> clear owner metadata; re-bootstrap from server reads
```

No client transition may mark an order paid or a Buy Again operation complete
without a matching authoritative response. Loading, empty, validation,
unauthorized/forbidden, unavailable-service, pending, success and failure are
separate visible states.

#### Constraints and relationships

- One active session identity governs every private address, basket, benefit,
  order and recovery record.
- A `PlaceOrder` record refers to the current checkout fingerprint and, when
  required, one member-owned delivery address.
- A `Payment` record refers to one existing owner-authorized order; the
  server decides whether payment is currently eligible.
- A `BuyAgain` record refers to one existing owner-authorized order; the
  server decides current format availability and stock.
- The frontend does not persist catalogue, basket, address, checkout, order
  or payment response objects in application-managed persistent storage.

## Interfaces

### specs/009-frontend-shopping/contracts/customer-journey.md

#### F-009 Customer Journey and API Contract Map

This is a planning map, not an edited OpenAPI contract or a new API. Existing
operations are consumed as currently defined in `api/openapi.yaml`. The one
proposed contract delta is the additive book-format identifier below.

##### Proposed contract delta: format identity

Current `BookFormat` requires `format` and `price`; `PUT /api/v1/cart/items/{bookFormatId}`
requires the UUID that the book-detail response currently omits. Add the
existing identifier to each format in `BookDetail.formats[]`:

```yaml
BookFormat:
  type: object
  additionalProperties: false
  required: [id, format, price]
  properties:
    id:
      type: string
      format: uuid
    format:
      type: string
      maxLength: 32
    price:
      $ref: '#/components/schemas/Price'
```

This proposal is limited to the public book-detail format schema/read
projection. It is not yet implemented. Preserve existing visibility checks,
format label, price and response meaning; do not expose exact stock. Verify
strict existing consumers because `additionalProperties` is false. No database
migration or new endpoint is proposed.

##### Journey-to-contract mapping

| Journey / requirements | Existing API contract | Required UI behavior and verification |
|---|---|---|
| US1 discovery; FR-001, FR-002, FR-003, FR-004 | `GET /api/v1/home`, `/categories`, `/publishers`, `/books`, `/books/{bookId}`, `/books/{bookId}/related` | Keep filters/sort/page in the URL; search uses only supported query parameters. Preserve navigation state to/from detail. Handle absent optional values as unavailable and restricted/missing detail identically. Use `BookDetail.formats[].id` (proposed delta) for add-to-cart. |
| US2 session; FR-004, FR-005, FR-006, FR-018 | `GET /api/v1/csrf`, `POST /api/v1/members`, `POST /api/v1/auth/session`, `POST /api/v1/auth/logout`, `GET /api/v1/members/me` | Use the server session, bootstrap CSRF before unsafe calls, and submit the cookie/header pair. Registration is not sign-in. After sign-in, show the server's transferred basket once. On logout/expiry/account change, cancel private requests and clear cache/recovery metadata. Do not retain passwords or credentials. |
| US3 basket/benefits; FR-007, FR-008, FR-016 | `GET /api/v1/cart`, `PUT`/`DELETE /api/v1/cart/items/{bookFormatId}`, `PUT`/`DELETE /api/v1/cart/coupon`, `PUT`/`DELETE /api/v1/cart/points` | Display the returned basket and full server-calculated breakdown. Do not reserve stock or calculate totals locally. Preserve unavailable lines and make supported correction/removal available. Show member-only benefit eligibility as preview until the server confirms the operation. |
| US3 addresses/quote; FR-009, FR-010 | `GET`/`POST /api/v1/members/me/addresses`, `GET`/`PATCH`/`DELETE /api/v1/members/me/addresses/{addressId}`, `PUT /api/v1/members/me/addresses/{addressId}/default`, `GET /api/v1/checkout/quote` | Use only current-member addresses. Validate fields from typed errors and keep safe form input transiently. Require an address for physical formats only. Re-quote after changes and require fresh confirmation after stale-review rejection. |
| US4 placement; FR-010, FR-011 | `POST /api/v1/orders` with quoted UUID `Idempotency-Key` and the current review token/address instructions | Persist minimal same-intent metadata before sending; replay the same key/body after interruption. Never show an order success before an authoritative order response. A stale/invalid review requires a new quote and explicit user confirmation. |
| US4 mock payment; FR-011, FR-012, FR-013 | `POST /api/v1/orders/{orderId}/payments` with quoted UUID `Idempotency-Key`; `GET /api/v1/orders/{orderId}` for current order status | Only the existing four simulated methods and mock outcomes; no real payment fields. Same-key replay is the unresolved-status/recovery action. A replacement mock token is ignored by the existing contract. Distinguish success, decline, processing/unknown, expired, not-required and compensation; a new declined-payment attempt needs a new explicit user action/key. Zero-payable completion skips payment. |
| US5 history/detail/resume; FR-004, FR-013, FR-014 | `GET /api/v1/orders` (paginated), `GET /api/v1/orders/{orderId}`, and the existing payment operation for an eligible pending order | Render only owner-authorized order snapshots/status history and newest-first pages. Resume only when the server says payment is eligible; refresh status before offering recovery. Preserve F-007 status values as returned. |
| US5 Buy Again; FR-011, FR-015 | `POST /api/v1/orders/{orderId}/buy-again` with quoted UUID `Idempotency-Key`; `GET /api/v1/cart` | Same-key retry returns current basket without duplicate merge. Show all-or-nothing unavailable details. Today's prices/availability apply; do not copy order address, coupon, points, or payment. Do not create an order or payment. |
| All journeys; FR-016, FR-017, FR-018, FR-019 | Existing typed response and RFC 9457 Problem Details contracts; protected operations retain existing session/CSRF/ownership behavior | Represent loading, empty, validation, unauthorized/forbidden, unavailable-service, pending, success and failure distinctly. Do not hide malformed/unexpected responses. Meet accessibility and storage/privacy invariants. Existing endpoints/security remain intact except the narrow detail-format read addition. |

##### Explicit non-contract changes

- No payment-status, generic recovery, frontend configuration, fixture, or
  deployment endpoint is added.
- No price, payable amount, owner, order status, eligibility, or stock
  authority moves to the browser.
- No raw payment credentials or real payment gateway are introduced.
- No wishlist, review submission/reading, recommendations, writer-follow,
  cancellation, return, operations/admin, or delivery workflow screen is
  added in this increment.

##### Acceptance and regression mapping

| Acceptance target | Evidence required after implementation |
|---|---|
| US1/AC1–AC5; FR-001–FR-004; SC-002 | Browser search/filter/detail/back journey; correct UUID reaches the basket; empty/optional/restricted states; contract/provider regression keeps existing fields and visibility. |
| US2/AC1–AC5; FR-004–FR-006, FR-018; SC-004 | Registration/sign-in/sign-out/reload/account-switch/session-expiry journeys; one basket transfer; no stale private response or prohibited browser/log value. |
| US3/AC1–AC5; FR-007–FR-009, FR-016 | Basket/benefits/address journeys for guest/member, physical/digital-only cases, errors and server totals. |
| US4/AC1–AC5; FR-010–FR-013; SC-001, SC-003 | Physical, digital-only and zero-payable journeys; stale review; repeated click/interrupted response/reload with one original key; each mock result and compensation state; no false confirmation. |
| US5/AC1–AC4; FR-011, FR-014–FR-015; SC-002–SC-003 | Owner-only history/detail, eligible pending payment recovery and Buy Again with same-key interruption; unavailable line is all-or-nothing and no order/payment is created. |
| FR-017; SC-005 | Automated axe scans on every in-scope journey page and relevant interactive state plus manual keyboard/focus review, dark-theme contrast/target measurements and 320 CSS px reflow check. |
| FR-019; SC-006 | Run the selected full backend regression suite and link the existing-field/visibility/idempotency test evidence; report every unrun check explicitly. |

## Testing Strategy

### Verification Strategy and Traceability

The five user stories and all measurable criteria are linked to concrete journeys and assertions in [contracts/customer-journey.md](#interfaces) and [quickstart.md](#testing-strategy). The critical preservation checks are: exact format identity, one guest basket transfer, server-owned prices/benefits, owner-only data, no stale/foreign cache, same-key retry of each protected write, no false payment success, no private recovery data beyond the allowed envelope, and no loss of existing API response behavior.

### F-009 Shopping MVP: Validation Quickstart

This guide describes validation for the approved shopping MVP. The authorized
implementation includes Setup, Foundation and US1 (T001–T019), approved US2
tasks T020–T023, US3 tasks T024–T030, US4 tasks T031–T035, and newly approved
US5 tasks T036–T040. Cross-story tasks T041–T043 and convergence tasks
T051–T053 were subsequently authorized and verified below. Commands marked
**run** in
[Current validation status](#current-validation-status) were executed with the
recorded results; everything else is still a planned check.

#### Prerequisites

- Node.js 22.23.5 LTS (or a compatible runtime satisfying Vite, Vitest and
  React Router requirements) and npm.
- JDK 25 and the committed Maven Wrapper, as documented in
  [the backend runbook](../../../docs/runbook.md).
- Podman and a disposable PostgreSQL 18 instance for database-backed browser
  tests. Do not point an E2E run at a personal/shared database.
- A modern browser installed by Playwright for the selected project.
- No production credentials, live payment account, external artwork or
  deployed environment is needed.

#### Install and local development

Run from the repository root in Windows PowerShell:

```powershell
Set-Location 'frontend'
npm ci
npm run api:types
npm run typecheck
npm run lint
npm run test -- --run
npm run build
```

Expected outcomes: dependency resolution matches the committed lockfile;
generated API types match `../api/openapi.yaml`; typecheck, lint, focused
tests and production build exit successfully. `npm ci` intentionally fails
if the lockfile and `package.json` disagree. Do not bypass that mismatch by
installing without the lockfile.

Start the backend using the existing local procedure in
[docs/runbook.md](../../../docs/runbook.md), with an isolated development
database. In a separate PowerShell window:

```powershell
Set-Location 'frontend'
npm run dev
```

Expected outcome: Vite listens on `http://127.0.0.1:5173` (strict port) and
proxies `/api` to the backend at `http://localhost:8080` while keeping the
browser's `Host` header (`changeOrigin: false`), so unsafe requests stay
same-origin for the API's CORS and CSRF checks. Verify the storefront, API
health, CSRF bootstrap, session bootstrap, and one public book detail in the
browser. The browser should call the same-origin Vite URL; no permissive CORS
origin or Vite host wildcard is needed.

#### Browser and accessibility tests

One-time browser install (run once per machine, from `frontend/`):

```powershell
npx playwright install chromium
```

Prerequisites for each run: the Podman machine is running, the `postgres:18`
image is available, and nothing listens on port 8080 or 5173. Then run:

```powershell
Set-Location 'frontend'
npm run e2e
```

`npm run e2e` (`playwright test`) performs setup and teardown itself:

- **Setup** (`e2e/global-setup.ts`) generates a 32-hex run ID and runs
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File e2e\environment.ps1 -Action start -RunId <runId>`.
  The script refuses to start if port 8080 is in use; starts a run-owned
  `bw-e2e-<runId>` PostgreSQL 18 container on a random loopback port; packages
  the backend with `.\mvnw.cmd -B -ntp -DskipTests package`; starts the JAR
  against that database only (normal Flyway migrations, including V4 demo
  data); waits for `GET /api/v1/health`; inserts and verifies one
  entitlement-only fixture book; and writes `e2e/.state/run.json`.
- **Vite** is started by Playwright's `webServer` (`npm run dev`) and never
  reuses an existing server.
- **Teardown** (`e2e/global-teardown.ts`) runs
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File e2e\environment.ps1 -Action stop`,
  which verifies the recorded PID is the backend JAR, stops it, stops and
  removes the run-owned container (discarding its database), and deletes the
  state file.

If a run is interrupted before teardown, run the same stop command from
`frontend/`, then confirm that no `bw-e2e-*` container
(`podman ps -a --filter "name=bw-e2e-"`), no listener on 8080/5173 and no
`e2e/.state/run.json` remain. Setup refuses to start while a state file exists.

Expected outcome: Playwright completes the user-visible journeys below
against the real API and isolated data. Each test must clean up its own
member/orders or discard the database; it must not use a developer's existing
`bookworm` database.

The harness should apply the normal migrations, including the repository's
catalogue demo data in
[V4__catalogue_demo_data.sql](../../../backend/src/main/resources/db/migration/V4__catalogue_demo_data.sql),
create unique member accounts per run, and create order/payment states through
the journeys or isolated test fixtures. Browser code must discover format IDs
from API responses, not use migration fixture IDs. The harness must stop the
backend and dispose of the run-owned database even when a test fails.

1. **Guest to physical purchase (US1–US4, SC-001):** browse/filter, choose a
   format, add it to the guest basket, sign in, verify the server's single
   basket transfer, select an owned address, review, complete a clearly
   simulated successful payment, and verify one confirmed order/history
   entry with server totals.
2. **Digital-only purchase (US3–US4, SC-001):** no address is requested;
   complete the existing mock payment flow and verify one confirmed order.
3. **Zero-payable purchase (US3–US4, SC-001):** complete without a payment
   method or token and verify `not required` from the server.
4. **Submission recovery (US4–US5, SC-003):** repeat-click, interrupt a
   response, reload/reopen while the owning session remains active, and
   recover placement, payment and Buy Again using the original key. Assert
   zero duplicate orders/payments/basket additions; unresolved payment is
   never shown as success.
5. **Session/ownership (US2, US5, SC-004):** verify reload, sign-out,
   account switch, expiry, late response cancellation and member A/B
   isolation. Inspect application storage, URLs and logs for the prohibited
   values in FR-018; allowed recovery metadata must be member-scoped and
   cleared with its session.
6. **Order history and Buy Again (US5, SC-002):** page through newest-first
   owner-only history, read stored snapshots/status history, resume only an
   eligible pending payment and prove Buy Again uses current server terms,
   copies no benefits/address, and creates no order/payment.
7. **Accessibility (FR-017, SC-005):** run axe on every in-scope journey
   page and relevant interactive state, requiring zero serious/critical
   findings. Manually keyboard-test navigation, payment-method tabs, form
   errors, focus visibility and dynamic announcements; measure dark-theme
   contrast/target dimensions and verify no lost controls or page-level
   horizontal scroll at 320 CSS px. Automated axe is not a certification.

#### Contract and backend regressions (future)

From `backend/`, after the format-ID change and before enabling the UI:

```powershell
.\mvnw.cmd -B -ntp verify
```

Expected outcome: the selected full backend suite passes, including contract
validity/conformance, book-detail response mapping, catalogue visibility,
cart format identity, session/CSRF, idempotency/replay, and existing security
regressions. Before enabling the UI, inventory repository consumers of the
changed `BookDetail` contract and verify strict consumer/schema compatibility;
record the consumers and actual check results. Database-backed tests use
disposable PostgreSQL 18 containers.
The response test must prove each returned format UUID identifies the same
format accepted by the existing cart operation, while existing fields,
prices, visibility and stock privacy remain unchanged.

The pre-change focused baseline command (already run; not a new verification)
was:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
$env:MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'
Set-Location 'backend'
.\mvnw.cmd -B -ntp -o '-Dtest=ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test
```

Actual result: **40 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
That baseline does not verify the customer API purchase journey or any
frontend behavior. Refer to [research.md](#research) for the exact
summary lines, coverage and checks not run.

#### Dependency and secret checks

From `frontend/`:

```powershell
npm audit
```

`npm ci` completed successfully (313 packages installed; 314 audited), and
`npm audit` found **0 vulnerabilities**. Do not suppress future findings
without a documented reason. Verify packages are correctly named and sourced,
and confirm no secret has been placed in source, environment files, generated
client output, build artifacts, logs or Vite `VITE_*` variables.

#### Current validation status

Results recorded 2026-12-11 (local time) for the Setup, Foundation, US1 and
authorized US2–US5 slices. Unless noted, frontend commands were run from
`frontend/` and backend commands from `backend/` with the
`JAVA_HOME`/`MAVEN_OPTS` shown above.

| Check | Command | Result |
|---|---|---|
| Approved specification and traceability | Artifact review | Reviewed; US1–US5, FR-001–FR-019 and SC-001–SC-006 mapped in the plan/contracts. |
| Focused backend baseline (pre-change) | See above | **Run** before planning: 40 tests, 0 failures/errors/skips. |
| Format-ID contract and backend US1 (T013, T014, T017) | `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test` | **Run**: `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0`; `BUILD SUCCESS` (detail 4, conformance 9, validity 7, deny-by-default 24). Each Lantern Archive format UUID maps to its format code and is accepted by `PUT /api/v1/cart/items/{bookFormatId}` as that format. |
| Generated API types | `npm run api:types`; `git diff --exit-code -- src/shared/api/schema.d.ts` | **Run** from `frontend/`: generation exit 0; no generated-file drift; `BookFormat.id` remains required as a UUID string. |
| Typecheck | `npm run typecheck` | **Run**: exit 0. |
| Lint | `npm run lint` | **Run**: exit 0, no warnings. |
| Unit/component tests (T006–T007, T020, T023–T025, T031, T036, T046–T047) | `npm run test -- --run` | **Run**: `Test Files 15 passed (15)`, `Tests 83 passed (83)`. Includes the prior auth/session/cart/checkout/payment cases plus order-history loading/empty/error, pagination, snapshots/status, payment eligibility, Buy Again replay and unavailable-line feedback. Vitest is configured with one worker to avoid cross-file MSW/jsdom contention observed in parallel runs. |
| Production build | `npm run build` | **Run**: exit 0; Vite transformed 209 modules. |
| Browser install | `npx playwright install chromium` | **Run**: exit 0 (Chrome Headless Shell 159.0.8154.6). |
| Full approved-scope browser regression (US1–US5, T036–T043) | `npm run e2e` | **Run before T051–T053**: `26 passed (3.3m)`, exit 0; isolated backend and PostgreSQL environment were stopped and removed. Includes all 35 cross-story axe scans, responsive/privacy/session checks, and the US1–US5 journeys. The later focused regression for the changed auth/checkout specs is recorded below. |
| Focused US2 browser journeys (T021) | `npm run e2e -- e2e/auth-session.spec.ts` | **Run**: `2 passed (1.4m)`, exit 0. Covered guest registration, sign-in basket transfer and reload; sign-out, account switching, expired-session guest state, Back navigation, and a delayed profile response. |
| Focused US4 browser journeys (T032) | `npm run e2e -- e2e/checkout-payment.spec.ts` | **Run**: `5 passed`, exit 0. Covered physical purchase and interrupted same-key placement/payment recovery, stale-review reconfirmation, digital-only checkout, zero-payable checkout without payment details, and unresolved processing. Journeys use a run-specific shared shopping identity; backend registration throttling remains unchanged. |
| Responsive, keyboard, contrast and target-size review (T049) | `npm run e2e -- --grep 'reflows at 320 CSS px'` | **Run**: `1 passed (1.1m)`. At 320 CSS px, document width equaled viewport width on home/catalog/product/not-found; measured 12/20/11/5 controls, with no target below 24×24 (smallest: 68×24, 67×24, 67×24 and 67×40 px respectively). First-Tab skip-link focus was visible with a 3px outline on every state. CSS-token contrast ratios: body 16.30:1, muted 9.85:1, link 9.90:1, success 12.71:1, warning 9.41:1, button 10.63:1. |
| Lockfile install and dependency audit (T048) | `npm ci`; `npm audit` | **Run**: install succeeded (313 packages; 314 audited); audit found 0 vulnerabilities. |
| `BookDetail` consumer inventory and strict-schema compatibility (T050) | See [research.md](#research) | **Run**: OpenAPI regeneration produced no frontend type drift; focused backend contract/format/cart suite passed 44 tests, 0 failures/errors/skips; `BookFormat.id` required UUID passed to cart unchanged. Frontend response handling remains compile-time typed (no runtime response schema validator). |
| Full backend suite (`.\mvnw.cmd -B -ntp -o clean verify`, from `backend/`) | Passed (2026-12-09) | `Tests run: 589, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`, 04:07 min, exit 0 (Podman machine running; no test containers left behind). The `BookDetail` consumer inventory and strict-schema compatibility are recorded separately under T050. |
| US3 backend baseline before UI implementation | `.\mvnw.cmd -B -ntp -o '-Dtest=CartControllerIntegrationTest,CartPricingIntegrationTest,CartPointsIntegrationTest,MemberAddressIntegrationTest,CheckoutQuoteIntegrationTest' test` | **Run** from `backend/`: 29 tests, 0 failures, errors or skips; `BUILD SUCCESS`. Detailed class counts are in [research.md](#research). |
| US3 frontend interaction and browser journeys (T024–T030) | `npm run test -- --run`; `npm run e2e` | **Run** from `frontend/`: unit/component tests and `cart-addresses.spec.ts` cover the US3 implementation; the previously recorded unit suite passed 83 tests and the latest full browser suite passed 28 journeys. The run-owned PostgreSQL container and backend process were stopped and removed by teardown. Covered server-authoritative totals, 409 stock rejection and correction, guest/member benefit preview, address CRUD/default/validation, physical quote with saved address, digital quote without `addressId`, and optional approximate delivery estimate. |
| US3 account-switch form cleanup | `npm run test -- --run src/features/cart/address.test.tsx` | **Run**: 3 tests passed; verifies unsaved address form values are cleared when the signed-in member changes. |
| Final US3 quality checks | `npm run typecheck`; `npm run lint`; `npm run build`; `git diff --check` | **Run** from the repository/frontend roots as appropriate: typecheck and lint exited 0; production build exited 0; whitespace check exited 0. |
| US5 focused order-history/payment-resumption/Buy Again journeys (T037) | `npm run e2e -- e2e/orders-buy-again.spec.ts` | **Run**: 6 passed, exit 0. Covered paginated order history and detail, foreign-order not-found, service-unavailable recovery, payment eligibility refresh/no auto-charge, Buy Again current basket, unavailable-line feedback and interrupted same-key replay. |
| Cross-story accessibility and responsive review (T041–T042) | `npm run e2e -- e2e/accessibility.spec.ts` | **Run**: 2 passed; 35 axe page/state scans reported 0 violations. On 27 responsive states, viewport and document widths were 320 CSS px, no target was below 24×24, and dark theme was active. CSS-token contrast ratios were body 16.30:1, muted 9.85:1, link 9.90:1, error 9.41:1, success 12.71:1, focus 10.69:1, and border 5.16:1. The states scanned were home, catalog, book-detail, restricted-book, not-found-route, register, sign-in, sign-in-error, guest-basket, guest-addresses, guest-checkout, guest-order-history, guest-order-detail, guest-payment, guest-confirmation, member-addresses-empty, member-address-create-form, member-basket, member-basket-coupon-error, physical-checkout-review, physical-checkout-accepted, pending-payment, payment-method-credit-card/debit-card/upi/external-wallet, payment-outcome-approved/declined/processing/unknown, order-confirmation, order-history-loading, order-history, order-history-unavailable, and order-detail. Keyboard checks verified visible skip-link focus on 16 route states, payment-tab Arrow/Home/End behavior with a 3px focus outline, and all 9 address autocomplete values. |
| Privacy/session regression (T043) | `npm run e2e -- e2e/catalog-shopping.spec.ts e2e/privacy-session.spec.ts`; `npm run e2e` | **Run**: focused command passed 10 tests; the full browser regression passed 26 tests. Three privacy journeys inspected order/payment URLs, local/session storage, browser console and isolated backend logs for credentials, private address/order data, cookies, CSRF values and mock tokens; none were present. Member B received the indistinguishable order-not-found view after account change, a late member-A response was ignored, and session expiry removed private content and recovery data while prompting sign-in. |
| Convergence browser regression (T051–T052) | `npm run e2e -- e2e/auth-session.spec.ts e2e/checkout-payment.spec.ts` | **Run** from `frontend/`: `9 passed (2.2m)`, exit 0. T051 verifies the exact merged quantity 16 remains unavailable after reload and can be corrected to stock quantity 12. T052 verifies checkout session expiry clears the quote/address/recovery data, the stale order POST is rejected with 401, no payment request occurs, and re-authentication fetches a fresh quote with unchecked consent and disabled placement until the user accepts again. The isolated backend and PostgreSQL container were stopped and removed. |
| T054 low-stock fixture and authentication-throttle regression | `npm run e2e -- e2e/auth-session.spec.ts -g "sign-in retains an unavailable merged quantity so the member can correct it"`; `npm run e2e -- e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts`; `npm run e2e` | **Run** from `frontend/`: focused T051 passed 1/1 (1.4m), focused auth/cart journeys passed 4/4 (1.8m), and the final full browser regression passed 28/28 (3.2m), exit 0. An intermediate full rerun passed 27/28; cleanup was added after the cart/address journey left an ebook in the shared member basket. The isolated low-stock format has stock 12; T051 merges 8+8 to unavailable 16 and corrects it to 12. Auth/cart tests reuse run-scoped members and clean shared basket state. The earlier HTTP 429 did not recur; production limits were unchanged. Teardown stopped the backend and removed the disposable PostgreSQL container. |
| Follow-up typecheck and changed-test lint (T051–T054) | `npm run typecheck`; `npx eslint e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts e2e/fixtures.ts`; `git diff --check` | **Run** after T054: all exited 0. PowerShell parser validation of `frontend/e2e/environment.ps1` also passed. |

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Customer Shopping UI (F-009 MVP)

**Purpose**: Validate specification completeness and quality before planning.
**Created**: 2026-12-07
**Feature**: [spec.md](requirements.md)
**Review Ownership**: Built-in specification-quality review, maintained by
`speckit-specify` / `speckit-clarify`.
**Marker Semantics**: Checked items mean requirements-quality review passed;
they do not mean application behavior has been implemented or tested.

##### Content Quality

- [x] CHK001 No implementation details (languages, frameworks, API designs)
- [x] CHK002 Focused on user value and business needs
- [x] CHK003 Written for non-technical stakeholders
- [x] CHK004 All mandatory sections completed

##### Requirement Completeness

- [x] CHK005 No unresolved clarification markers remain
- [x] CHK006 Requirements are testable and unambiguous
- [x] CHK007 Success criteria are measurable
- [x] CHK008 Success criteria are technology-agnostic
- [x] CHK009 All acceptance scenarios are defined
- [x] CHK010 Edge cases are identified
- [x] CHK011 Scope is clearly bounded
- [x] CHK012 Dependencies and assumptions identified

##### Feature Readiness

- [x] CHK013 All functional requirements have clear acceptance criteria
- [x] CHK014 User scenarios cover primary flows
- [x] CHK015 Success criteria cover the requested measurable outcomes
- [x] CHK016 No implementation details leak into specification

##### Notes

- Requirements review: five user stories, 24 acceptance scenarios, 19
  functional requirements and six success criteria. FR-016 through FR-019
  apply across the journeys and are covered by the edge cases and
  SC-003 through SC-006; the other FRs cite their story/scenario links.
- The user selected the shopping MVP. F-007/F-008 customer screens are
  deferred increments, not completion claims for the whole F-009 roadmap.
- The format-identity dependency is explicit in FR-002 and the scope
  boundary. Exact contract design is deferred to planning, with source
  evidence in [research.md](#research).
- A focused existing-backend baseline passed 40 tests with no
  failures/errors/skips; this is not UI acceptance evidence.
- The user accepted the specification with `approve_spec` on 2026-12-07,
  including the narrow format-identity addition, after reviewing this
  evidence. The planning gate is open; plan approval, tasks and application
  implementation are not authorized by this checklist.

## Unmapped Content

### Architecture and Design

#### Browser/API boundary

The browser is a presentation client only. `api/openapi.yaml` remains the contract source; `openapi-typescript` generates schema types and `openapi-fetch` provides typed requests. A small shared API layer applies the same-origin base path, credentials, CSRF header for unsafe calls, cancellation signal, and typed error conversion. It does not duplicate business rules or return success-shaped fallbacks.

For local development, configure Vite's `server.proxy` for `/api` to the backend at `http://localhost:8080`. Use an explicit local host and strict port; never set `allowedHosts: true` or `host: true` for convenience. The production deployment topology is not decided by this feature; same-origin proxying is preferred, and any cross-origin deployment must use the backend's explicit credentialed CORS allowlist.

#### Application structure and state

- React feature modules follow the approved `src/app`, `src/features/{catalog,product,cart,payment,orders,auth}`, and `src/shared/{ui,lib,api}` structure. Cross-feature imports use public `index.ts` exports.
- React Router Data Mode owns route hierarchy, URLs, nested layouts and navigation. Query fetching/cache and server synchronization belong to TanStack Query; do not implement a second competing server cache in route loaders.
- Query keys include the current member identity where data is private. On logout, confirmed session expiry or identity change, cancel in-flight requests and clear the query cache before rendering a different identity. Propagate `AbortSignal` through the typed fetch layer and guard late responses.
- Store only search/filter/sort/page state in the URL. Never put passwords, session/CSRF tokens, mock tokens, address data or private order contents in URLs.
- UI values derived from basket/order responses are computed during render; do not maintain a second client price/total/eligibility source. Loading, empty, validation, authorization, unavailable-service, pending, success and failure states are explicit.
- Component errors use an error boundary; API failures remain typed, user-actionable states and are not swallowed.

#### Authentication, CSRF and recovery

1. Establish the current session from the existing member/session endpoint; unauthenticated visitors remain guests. Fetch the CSRF bootstrap endpoint before the first unsafe operation and read the CSRF cookie only to echo its value in the required header.
2. Registration does not imply sign-in. On sign-in, rely on the server's one guest-basket transfer; then invalidate/refetch session and basket queries. Never perform a second transfer.
3. Before order placement, payment, or Buy Again, create a quoted UUID key and save a versioned recovery record under the authenticated member's namespace. Retain only the operation kind, key, required resource UUIDs and the minimum same-intent fields: checkout review fingerprint/address UUID; payment method and mock-outcome enum; or source-order UUID. These are not session credentials, and the OpenAPI contract defines the review token as a fingerprint, not an authorization credential. Do not persist payment token, password, cookie, CSRF token, address contents, order response, or full checkout response.
4. On reload/reopen while the owning session remains active, replay the identical operation with its original key and intent. A retry is never a new key. Payment recovery recreates a mock token from the stored outcome enum; the backend contract says an existing same-key payment ignores a replacement token. If the result is still processing/unknown, retain the key and offer a deliberate same-operation status/recovery action. A declined result is final for that attempt; a new attempt requires a distinct explicit user action and key.
5. On explicit logout, detected expiry or member mismatch, remove that member's recovery record and all private query state. A later sign-in starts with authoritative order/cart reads; never replay another member's metadata. A malformed record is not submitted; expose a recovery error and remove it safely.

No recovery endpoint is proposed: the existing order placement, payment and Buy Again operations persist/replay same-key submissions, and existing owner-authorized order/cart reads provide the authoritative current view. The UI does not invent a payment status or claim a result when the API is unresolved.

#### Format identifier and compatibility

Add the existing book-format UUID to the public `BookDetail.formats[]` schema and read projection only. Keep the existing format label, price, currency, visibility, ordering and stock privacy unchanged. The front end passes this server-supplied UUID to the existing basket operation; it never infers an ID.

This is response-only and needs no schema/data migration. Update contract/conformance and book-detail tests to prove the ID matches the selected purchasable format and that prior fields/visibility are unchanged. Deploy the backend contract/provider change before enabling the UI. Rollback is to remove the added response property and generated UI usage; no stored data needs reversal. Since strict contract consumers may validate `additionalProperties: false`, verify existing generated consumers and contract conformance before release; do not silently broaden unrelated schemas.

#### Accessibility, content and privacy

Use semantic elements, associated labels and field errors, visible keyboard focus, announced cart/payment changes, safe HTTP(S) catalogue image links, and responsive layouts that preserve controls at 320 CSS px. Follow the approved dark-theme guidance: measure at least 4.5:1 normal-text and 3:1 large-text/UI-component contrast, and 24×24 CSS-pixel minimum targets. Apply appropriate autocomplete attributes to address fields; the mock-payment UI has no credential fields. Implement payment-method tabs using the WAI-ARIA APG keyboard interaction pattern. Run axe on every in-scope journey page and its relevant interactive states, then complete manual keyboard/focus review; automated scans are not certification.

The mock payment page clearly identifies each action as simulated, offers only the existing methods and explicit simulation outcomes, and contains no card/bank/wallet credential inputs. Never log request bodies, passwords, session/CSRF values, idempotency keys, mock tokens or private API responses.
