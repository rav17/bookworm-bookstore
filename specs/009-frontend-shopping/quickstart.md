# F-009 Shopping MVP: Validation Quickstart

This guide describes validation for the approved shopping MVP. The authorized
implementation slice is Setup, Foundation and US1 (T001–T019); US2–US5 and
polish are not implemented. Commands marked **run** in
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

## Dependency and secret checks (future)

From `frontend/` after the reviewed dependency set and lockfile exist:

```powershell
npm audit
```

Review all findings; do not suppress a finding without a documented reason.
Verify packages are correctly named and sourced, commit the lockfile, and
confirm no secret has been placed in source, environment files, generated
client output, build artifacts, logs or Vite `VITE_*` variables. Audit
results are not yet available.

## Current validation status

Results recorded 2026-12-09 (local time) for the Setup, Foundation and US1
slice. Unless noted, frontend commands were run from `frontend/` and backend
commands from `backend/` with the `JAVA_HOME`/`MAVEN_OPTS` shown above.

| Check | Command | Result |
|---|---|---|
| Approved specification and traceability | Artifact review | Reviewed; US1–US5, FR-001–FR-019 and SC-001–SC-006 mapped in the plan/contracts. |
| Focused backend baseline (pre-change) | See above | **Run** before planning: 40 tests, 0 failures/errors/skips. |
| Format-ID contract and backend US1 (T013, T014, T017) | `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test` | **Run**: `Tests run: 44, Failures: 0, Errors: 0, Skipped: 0`; `BUILD SUCCESS` (detail 4, conformance 9, validity 7, deny-by-default 24). Each Lantern Archive format UUID maps to its format code and is accepted by `PUT /api/v1/cart/items/{bookFormatId}` as that format. |
| Generated API types | `npm run api:types` | **Run**: exit 0; `BookFormat` has `id: string` (`Format: uuid`). The output is committed, so future drift shows as a Git diff after `npm run api:types` (for example `git diff --exit-code -- frontend/src/shared/api/schema.d.ts`). |
| Typecheck | `npm run typecheck` | **Run**: exit 0 (after regeneration). |
| Lint | `npm run lint` | **Run**: exit 0, no warnings. |
| Unit/component tests | `npm run test -- --run` | **Run**: `Test Files 6 passed (6)`, `Tests 31 passed (31)`. |
| Production build | `npm run build` | **Run**: exit 0; lazy `catalog` (15.09 kB) and `product` (10.88 kB) chunks; main JS 369.14 kB (gzip 115.97 kB). |
| Browser install | `npx playwright install chromium` | **Run**: exit 0 (Chrome Headless Shell 159.0.8154.6). |
| US1 browser journeys with axe (T016) | `npm run e2e` | **Run 4**: `6 passed (1.0m)`, exit 0; teardown printed `Stopped backend PID 26172 and removed the isolated PostgreSQL container.` Afterwards no backend process, no `bw-e2e-*` container, no 8080/5173 listener and no state file. Earlier runs found and fixed: JDBC URL interpolation (run 1), 403 on cart `PUT` through the proxy and teardown leaving the JVM running (run 2), teardown exit check (run 3). See [research.md](./research.md). |
| `npm ci` | Not run | Lockfile reproducibility check deferred to T045. |
| `npm audit` / dependency review | Not run | Deferred to T045. |
| Full backend suite (`.\mvnw.cmd -B -ntp -o clean verify`, from `backend/`) | Passed (2026-12-09) | `Tests run: 589, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`, 04:07 min, exit 0 (Podman machine running; no test containers left behind). This covers the run part of T044; the T044 consumer inventory is still pending. |
| US2–US5 journeys, purchase/recovery, privacy-session | Not run | Not implemented; outside the authorized MVP slice. |
| Accessibility beyond US1 pages, manual keyboard/contrast/320 px review | Not run | Automated axe (tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa`) passed only for the US1 pages in the E2E run; manual review deferred to T042. |
