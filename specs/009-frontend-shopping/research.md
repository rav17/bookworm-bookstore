# F-009 Shopping MVP - Pre-specification Evidence

## Stage and scope decision

This is brownfield integration of a new customer UI with the existing
bookstore backend. It is not an approved implementation plan.

On 2026-12-07 the user selected `shopping_mvp` after reviewing the roadmap
and the choice between a bounded shopping journey and all customer screens
through F-008. That choice authorized specification drafting/review only. The
[specification](./spec.md) makes F-007/F-008 UI increments explicit deferrals.

After reviewing the completed artifacts, scope, validation and limitations,
the user selected `approve_spec` on 2026-12-07. The specification, including
the narrow format-identity addition, is approved for planning. No plan,
task generation or implementation approval has been granted.

No application source, backend contract or existing diagram was edited.
The workspace already contained extensive changes from earlier features;
they are preserved. Copilot integration selection preserved customized
infrastructure files and resolved the existing specification template.
No feature branch, commit, push, deployment or dependency installation ran.

## Evidence reviewed and integration boundaries

| Evidence | Observed boundary / implication |
|---|---|
| [Roadmap, section 7](../../docs/solution-plan.md#7-delivery-roadmap) | F-009 is required; the first UI slice is the shopping journey over existing backend features. F-010 delivery is separate. |
| [Current architecture registry](../../docs/architecture/solution/current/index.md#view-registry) | All F-008-affected views are recorded as accepted. Do not regenerate earlier stages or treat a proposed frontend as current architecture. |
| [Frontend standards, section 8](../../docs/engineering-standards.md#8-frontend-rules-ui-is-in-scope--decision-d-1) | Existing stack, generated-client, session/CSRF, accessibility and testing rules govern planning. Versions and primary-source guidance must be rechecked before code generation. |
| [OpenAPI customer operations](../../api/openapi.yaml) | Existing discovery, auth, member addresses, cart/benefits, quote/placement, payment, history and Buy Again operations are the integration boundary. No new business workflow is needed for the selected slice. |
| [AuthenticationController](../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) | Sign-in uses session protection, performs the server-side guest basket transfer, then saves the security context. Logout invalidates the session and clears CSRF state. The UI must not implement another transfer. |
| [F-004 data model](../004-cart-pricing/data-model.md) | Cart lines use format IDs; same-book formats share stock. Sign-in merges may exceed current stock and remain visible as unavailable, not truncated. |
| [Checkout and payment contract](../../api/openapi.yaml) | Checkout requires an owned address only for physical formats. Placement rejects stale reviews. Placement, payment and Buy Again take quoted UUID idempotency keys. Payable amount/status are server-owned. |
| [MockPaymentGateway](../../backend/src/main/java/com/bookworm/payment/adapter/mock/MockPaymentGateway.java) | Payment uses allowlisted simulated tokens and supports successful, declined and unresolved/reconciled outcomes. There is no real credential-entry requirement. |
| [F-008 specification](../008-personalisation-engagement/spec.md) | Existing curated ratings remain separate from review aggregates. Review-reading screen integration belongs to a later F-009 increment under the selected scope, not this shopping MVP. |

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

## Integration gap: selected book format

The public `BookFormat` schema in [the contract](../../api/openapi.yaml)
currently contains only `format` and `price`. The cart mutation
`PUT /api/v1/cart/items/{bookFormatId}` requires the format UUID.

This is also visible in the implementation:

- [BookDetailRepository](../../backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java)
  selects `format_code`, `price_amount` and `currency_code`, not `book_format.id`.
- [BookDetailData.FormatData](../../backend/src/main/java/com/bookworm/catalog/book/BookDetailData.java)
  carries only format, amount and currency.
- [BookDetailService](../../backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java)
  maps only those values into the public response.
- [The F-004 task record](../004-cart-pricing/tasks.md) explicitly preserved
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

## Actual baseline checks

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
[its task record](../008-personalisation-engagement/tasks.md), not a rerun here.

## Planning checklist after specification approval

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

## F-009 plan research (2026-12-08)

This section completes Phase 0 research for the approved shopping MVP. No
application code or dependency manifest was changed, and no dependency was
installed. The registry versions below are observations made during planning,
not an approved lockfile.

### Decisions and alternatives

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

### Existing behavior and idempotent recovery evidence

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

### Format identifier compatibility

The current detail response's `BookFormat` requires only `format` and
`price`; the basket write requires the format UUID. The minimum implementation
is to add that existing UUID to the detail read projection, DTO and OpenAPI
response schema. It requires no database migration. Keep the response change
isolated to detail formats, verify existing consumers and strict schema
validation (`additionalProperties: false`), preserve all existing fields and
visibility checks, and deploy the provider before the UI. Rollback removes
the field and generated UI usage; it does not require data restoration.

### Official technology/security/accessibility guidance checked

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

### Registry/runtime observations

`npm view` reported the candidate versions above on 2026-12-08. Vite 8.4.2
requires Node `^20.19.0 || >=22.12.0`; Vitest 5.1.2 requires
`^22.12.0 || ^24.0.0 || >=26.0.0`; React Router 8.5.3 requires Node
`>=22.22.0`. The observed React plugin was `@vitejs/plugin-react` 6.3.1
with a Vite 8 peer range. TypeScript 5.9.3 satisfies the declared peer range
of `openapi-typescript@7.13.0` (`^5.x`); TypeScript 6.0.3 was rejected for
that dependency combination. These are registry
metadata checks only: no install, lockfile resolution, build, type-check,
audit or browser test was run.

### Remaining constraints and implementation risks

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
  [validation quickstart](./quickstart.md#current-validation-status).

## Convergence verification (T046–T050)

### T050: `BookDetail` consumer inventory and compatibility

The API source of truth is [`api/openapi.yaml`](../../api/openapi.yaml):
`BookFormat` requires `id`, `format` and `price`, declares `id` as UUID, and
sets `additionalProperties: false`; `BookDetail` also sets
`additionalProperties: false` and requires its `formats` list. The frontend
types are generated from this contract.

In-repository producer and consumer path:

1. [`BookDetailRepository`](../../backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java)
   reads `book_format.id` as a UUID and includes it in `FormatData`.
2. [`BookDetailService`](../../backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java)
   maps each format UUID into the generated contract `BookFormat`; the
   [`CatalogueController`](../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java)
   returns the generated `BookDetail`.
3. [`CatalogueBookDetailIntegrationTest`](../../backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java)
   asserts the exact response UUIDs, format codes and that each UUID is
   accepted unchanged by `PUT /api/v1/cart/items/{bookFormatId}`.
4. The generated frontend schema feeds
   [`productApi.ts`](../../frontend/src/features/product/productApi.ts),
   [`ProductDetailPage.tsx`](../../frontend/src/features/product/ProductDetailPage.tsx),
   [`FormatSelector.tsx`](../../frontend/src/features/product/FormatSelector.tsx)
   and [`AddToBasketForm.tsx`](../../frontend/src/features/product/AddToBasketForm.tsx).
   The selector value and cart path use the selected server-supplied UUID.
   [`fixtures.ts`](../../frontend/src/test/fixtures.ts) creates typed details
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

### T046–T049: session, recovery and US1 accessibility checks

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

## US3 pre-implementation baseline (2026-12-09)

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
