# F-009 Shopping MVP: Validation Quickstart

This guide describes validation for the approved shopping MVP. The authorized
implementation includes Setup, Foundation and US1 (T001–T019), approved US2
tasks T020–T023, US3 tasks T024–T030, US4 tasks T031–T035, and newly approved
US5 tasks T036–T040. Cross-story tasks T041–T043 and convergence tasks
T051–T053 were subsequently authorized and verified below. Commands marked
**run** in
[Current validation status](#current-validation-status) were executed with the
recorded results; everything else is still a planned check.

## Prerequisites

- Node.js 22.23.5 LTS (or a compatible runtime satisfying Vite, Vitest and
  React Router requirements) and npm.
- JDK 25 and the committed Maven Wrapper, as documented in
  [the backend runbook](../../docs/runbook.md).
- Podman and a disposable PostgreSQL 18 instance for database-backed browser
  tests. Do not point an E2E run at a personal/shared database.
- A modern browser installed by Playwright for the selected project.
- No production credentials, live payment account, external artwork or
  deployed environment is needed.

## Install and local development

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
[docs/runbook.md](../../docs/runbook.md), with an isolated development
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

## Browser and accessibility tests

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
[V4__catalogue_demo_data.sql](../../backend/src/main/resources/db/migration/V4__catalogue_demo_data.sql),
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

## Contract and backend regressions (future)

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
frontend behavior. Refer to [research.md](./research.md) for the exact
summary lines, coverage and checks not run.

## Dependency and secret checks

From `frontend/`:

```powershell
npm audit
```

`npm ci` completed successfully (313 packages installed; 314 audited), and
`npm audit` found **0 vulnerabilities**. Do not suppress future findings
without a documented reason. Verify packages are correctly named and sourced,
and confirm no secret has been placed in source, environment files, generated
client output, build artifacts, logs or Vite `VITE_*` variables.

## Current validation status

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
| `BookDetail` consumer inventory and strict-schema compatibility (T050) | See [research.md](./research.md#convergence-verification-t046t050) | **Run**: OpenAPI regeneration produced no frontend type drift; focused backend contract/format/cart suite passed 44 tests, 0 failures/errors/skips; `BookFormat.id` required UUID passed to cart unchanged. Frontend response handling remains compile-time typed (no runtime response schema validator). |
| Full backend suite (`.\mvnw.cmd -B -ntp -o clean verify`, from `backend/`) | Passed (2026-12-09) | `Tests run: 589, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`, 04:07 min, exit 0 (Podman machine running; no test containers left behind). The `BookDetail` consumer inventory and strict-schema compatibility are recorded separately under T050. |
| US3 backend baseline before UI implementation | `.\mvnw.cmd -B -ntp -o '-Dtest=CartControllerIntegrationTest,CartPricingIntegrationTest,CartPointsIntegrationTest,MemberAddressIntegrationTest,CheckoutQuoteIntegrationTest' test` | **Run** from `backend/`: 29 tests, 0 failures, errors or skips; `BUILD SUCCESS`. Detailed class counts are in [research.md](./research.md#us3-pre-implementation-baseline-2026-12-09). |
| US3 frontend interaction and browser journeys (T024–T030) | `npm run test -- --run`; `npm run e2e` | **Run** from `frontend/`: unit/component tests and `cart-addresses.spec.ts` cover the US3 implementation; the previously recorded unit suite passed 83 tests and the latest full browser suite passed 28 journeys. The run-owned PostgreSQL container and backend process were stopped and removed by teardown. Covered server-authoritative totals, 409 stock rejection and correction, guest/member benefit preview, address CRUD/default/validation, physical quote with saved address, digital quote without `addressId`, and optional approximate delivery estimate. |
| US3 account-switch form cleanup | `npm run test -- --run src/features/cart/address.test.tsx` | **Run**: 3 tests passed; verifies unsaved address form values are cleared when the signed-in member changes. |
| Final US3 quality checks | `npm run typecheck`; `npm run lint`; `npm run build`; `git diff --check` | **Run** from the repository/frontend roots as appropriate: typecheck and lint exited 0; production build exited 0; whitespace check exited 0. |
| US5 focused order-history/payment-resumption/Buy Again journeys (T037) | `npm run e2e -- e2e/orders-buy-again.spec.ts` | **Run**: 6 passed, exit 0. Covered paginated order history and detail, foreign-order not-found, service-unavailable recovery, payment eligibility refresh/no auto-charge, Buy Again current basket, unavailable-line feedback and interrupted same-key replay. |
| Cross-story accessibility and responsive review (T041–T042) | `npm run e2e -- e2e/accessibility.spec.ts` | **Run**: 2 passed; 35 axe page/state scans reported 0 violations. On 27 responsive states, viewport and document widths were 320 CSS px, no target was below 24×24, and dark theme was active. CSS-token contrast ratios were body 16.30:1, muted 9.85:1, link 9.90:1, error 9.41:1, success 12.71:1, focus 10.69:1, and border 5.16:1. The states scanned were home, catalog, book-detail, restricted-book, not-found-route, register, sign-in, sign-in-error, guest-basket, guest-addresses, guest-checkout, guest-order-history, guest-order-detail, guest-payment, guest-confirmation, member-addresses-empty, member-address-create-form, member-basket, member-basket-coupon-error, physical-checkout-review, physical-checkout-accepted, pending-payment, payment-method-credit-card/debit-card/upi/external-wallet, payment-outcome-approved/declined/processing/unknown, order-confirmation, order-history-loading, order-history, order-history-unavailable, and order-detail. Keyboard checks verified visible skip-link focus on 16 route states, payment-tab Arrow/Home/End behavior with a 3px focus outline, and all 9 address autocomplete values. |
| Privacy/session regression (T043) | `npm run e2e -- e2e/catalog-shopping.spec.ts e2e/privacy-session.spec.ts`; `npm run e2e` | **Run**: focused command passed 10 tests; the full browser regression passed 26 tests. Three privacy journeys inspected order/payment URLs, local/session storage, browser console and isolated backend logs for credentials, private address/order data, cookies, CSRF values and mock tokens; none were present. Member B received the indistinguishable order-not-found view after account change, a late member-A response was ignored, and session expiry removed private content and recovery data while prompting sign-in. |
| Convergence browser regression (T051–T052) | `npm run e2e -- e2e/auth-session.spec.ts e2e/checkout-payment.spec.ts` | **Run** from `frontend/`: `9 passed (2.2m)`, exit 0. T051 verifies the exact merged quantity 16 remains unavailable after reload and can be corrected to stock quantity 12. T052 verifies checkout session expiry clears the quote/address/recovery data, the stale order POST is rejected with 401, no payment request occurs, and re-authentication fetches a fresh quote with unchecked consent and disabled placement until the user accepts again. The isolated backend and PostgreSQL container were stopped and removed. |
| T054 low-stock fixture and authentication-throttle regression | `npm run e2e -- e2e/auth-session.spec.ts -g "sign-in retains an unavailable merged quantity so the member can correct it"`; `npm run e2e -- e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts`; `npm run e2e` | **Run** from `frontend/`: focused T051 passed 1/1 (1.4m), focused auth/cart journeys passed 4/4 (1.8m), and the final full browser regression passed 28/28 (3.2m), exit 0. An intermediate full rerun passed 27/28; cleanup was added after the cart/address journey left an ebook in the shared member basket. The isolated low-stock format has stock 12; T051 merges 8+8 to unavailable 16 and corrects it to 12. Auth/cart tests reuse run-scoped members and clean shared basket state. The earlier HTTP 429 did not recur; production limits were unchanged. Teardown stopped the backend and removed the disposable PostgreSQL container. |
| Follow-up typecheck and changed-test lint (T051–T054) | `npm run typecheck`; `npx eslint e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts e2e/fixtures.ts`; `git diff --check` | **Run** after T054: all exited 0. PowerShell parser validation of `frontend/e2e/environment.ps1` also passed. |
