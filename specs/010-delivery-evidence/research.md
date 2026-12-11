# F-010 Delivery Evidence: Research and Baseline

**Status**: Historical planning and pre-implementation baseline, 2026-12-10.
Subsequent implementation, endpoint, and security results are recorded in
[verification-report.md](./verification-report.md),
[endpoint-results.md](./endpoint-results.md), and
[security-review.md](./security-review.md). The baseline below remains
unchanged as the comparison point.

## Decisions

### 1. Produce real coverage measurements without setting a threshold

**Decision**: Add JaCoCo reporting for the Java suite and Vitest's V8 coverage
provider for the frontend, with no minimum threshold. Report measurements
alongside test outcomes; if a suite fails, label its coverage as partial rather
than a successful full-suite result.

**Rationale**:

- The current `backend/pom.xml` has no JaCoCo plugin, and
  `frontend/vitest.config.ts` has no coverage configuration. Current test runs
  therefore produce no code-coverage measurements, so FR-002/SC-003 cannot be
  honestly completed using current configuration alone.
- Vitest's official coverage guide recommends V8 for supported V8 runtimes,
  documents the optional `@vitest/coverage-v8` package, and notes that
  `coverage.include` is needed to show unimported source files:
  <https://vitest.dev/guide/coverage.html>.
- JaCoCo's official change history says release 0.8.14 introduced official
  Java 25 support; release 0.8.16 is the latest stable release observed
  (2026-10-24). Its Maven plugin documents `prepare-agent` and report
  generation, with reports under `target/site/jacoco/`:
  <https://www.jacoco.org/jacoco/trunk/doc/changes.html> and
  <https://www.jacoco.org/jacoco/trunk/doc/maven.html>.
- The constitution explicitly establishes no coverage threshold absent an
  approved requirement. Coverage is descriptive evidence, not a gate.

**Alternatives considered**:

- Report that coverage is unavailable: rejected because the approved success
  criterion requires actual coverage measurements.
- Add a threshold: rejected because none is approved.
- Use Vitest Istanbul: not selected; V8 is the documented recommended option
  and the current Node runtime uses V8.

### 2. Use Insomnia-native local collection files

**Decision**: Use Insomnia native v5 YAML files, stored with the API test
materials, and Inso CLI for local execution. Keep the tracked environment
limited to placeholders. Do not use cloud schedules, cloud monitoring, or
Git publication as part of this plan.

**Rationale**:

- The roadmap explicitly permits Insomnia or browser testing for DEL-07.
- Kong's official Git Sync documentation says project resources are YAML in
  the repository and that Inso CLI works with locally available data:
  <https://developer.konghq.com/insomnia/git-sync/>.
- The official Inso CLI guide documents `inso run collection` and local data
  discovery through `.insomnia` or the Insomnia app data directory:
  <https://developer.konghq.com/inso-cli/>.
- The official environment guide says private sub-environments are not synced
  or exported, and secret variables are encrypted; it warns confidential
  variables are plain text:
  <https://developer.konghq.com/insomnia/environments/>.
- The import/export guide documents Postman v2.0/v2.1 import, Inso collection
  execution, and the native v5 YAML format:
  <https://developer.konghq.com/insomnia/import-export/>.
- Postman Collection v2.1 is a viable portable alternative; its export flow
  scans collections for secrets, and the Collection Runner records test
  results. Newman supports v2.1 but Postman's current docs state it will not
  receive updates or fixes:
  <https://learning.postman.com/docs/getting-started/importing-and-exporting/exporting-data/>
  and
  <https://learning.postman.com/docs/reference/newman-cli/command-line-integration-with-newman/>.

**Alternatives considered**:

- Postman Collection v2.1 plus its desktop runner: viable if the owner prefers
  that workflow; Insomnia imports the format. Not selected because the
  repository-native Insomnia workflow supports local collection execution
  without relying on the older Newman runner.
- Newman CLI: rejected for new automation because the official Postman docs
  say it will not receive updates or fixes.
- Inso automation in CI/cloud: out of scope; no CI or external publication
  is authorized.

**Planning-time readiness note**: `inso` was not on `PATH`. The approved
implementation later used Inso CLI 13.5.0 from a temporary executable
location; permanent installation was blocked by available disk space. See
[quickstart.md](./quickstart.md) for the observed command and limitation.

### 3. Reuse the isolated PostgreSQL test environment

**Decision**: Prefer the existing F-009 E2E environment lifecycle for local
API execution rather than introducing a second database harness. Confirm in
implementation that its run-owned start/stop workflow supports the collection
and controlled SQL effect checks.

**Evidence**: `frontend/e2e/environment.ps1` starts a run-owned PostgreSQL 18
container on a loopback port, packages and starts the backend, inserts only
its test fixtures, and writes a run-specific state file. Its stop action
checks the recorded backend process and removes only the named run-owned
container. The current F-009 quickstart documents this lifecycle. The script
does not retain the generated DB password in its state JSON; the database
inspection procedure must therefore be verified without exposing that
password.

**Alternatives considered**:

- Reuse a developer's local `bookworm` database: rejected because it can
  mutate personal/shared data and does not provide reproducible cleanup.
- Add a separate persistent test database: rejected unless the existing
  run-owned harness proves unsuitable; it would duplicate isolation logic.

## Current repository inventory

- `api/openapi.yaml` currently contains **47 method/path operations**. The
  implementation must recount the contract and map the then-current inventory
  rather than treating 47 as permanent.
- Current backend stack: Java 25, Spring Boot 4.1.3, Maven Wrapper 3.9.16,
  Testcontainers and PostgreSQL 18.
- Current frontend stack: Node.js 24.14.1, npm 11.11.0, TypeScript 5.9.3,
  Vitest 5.1.2, Playwright 1.65.2.
- Podman is installed and `podman-machine-default` was running at baseline.
- Inso CLI is not on `PATH`.
- The existing engineering standards require OpenAPI-first changes, no
  secrets in repository/logs, server-side authorization and pricing, and
  human review of AI-generated tests. The F-010 design introduces no product
  API, data model, or runtime behavior change.

## Baseline checks

Commands were run on the current worktree from the stated directories. These
are observations, not proof that F-010 is implemented.

| Area | Command | Result |
|---|---|---|
| Backend full suite | From `backend/`: `.\mvnw.cmd -B -ntp clean verify` | **Failed**: 589 tests, 0 failures, 1 error, 0 skipped. `CancelReturnShippingMigrationTest.appliesCancelReturnAndShippingSchemaToAnEmptyDatabase` received `java.net.SocketException: Connection reset` while querying the disposable PostgreSQL container after migrations. Maven printed `BUILD FAILURE` and `Total time: 09:12 h`. |
| Backend isolated rerun | From `backend/`: `.\mvnw.cmd -B -ntp -o '-Dtest=CancelReturnShippingMigrationTest' test` | **Passed**: 2 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS` (50.453 s). The full-suite error was not reproduced in this isolated rerun. Keep it visible as an intermittent baseline issue; do not silently claim the full suite is green or change unrelated code. |
| Frontend unit/component tests | From `frontend/`: `npm run test -- --run` | **Passed**: 15 test files, 83 tests; exit 0 (136.93 s). |
| Browser E2E | From `frontend/`: `npm run e2e` | **Passed**: 28 passed (4.0m); exit 0. The run-owned database container and state file were removed; ports 8080 and 5173 had no listeners afterward. |
| Frontend typecheck | From `frontend/`: `npm run typecheck` | **Passed**, exit 0. |
| Frontend lint | From `frontend/`: `npm run lint` | **Passed**, exit 0. |
| Frontend production build | From `frontend/`: `npm run build` | **Passed**, exit 0; Vite transformed 209 modules. |
| Frontend dependency audit | From `frontend/`: `npm audit` | **Passed**: 0 vulnerabilities reported. |
| Coverage | No existing coverage command/configuration | **Not run / not available**: no JaCoCo plugin and no Vitest coverage provider/configuration were found. |
| Backend Dependency-Check | `.\mvnw.cmd verify -Psecurity-scan` | **Not run**: the documented profile requires `NVD_API_KEY`; do not commit or expose the key. A prior historical scan in the runbook is not a current F-010 result. |
| Secret scan and security review | Gitleaks and evidence review | **Not run** for this planning baseline. Perform under the approved implementation scope and review sanitized output only. |

## Known gaps and controls

- The pre-implementation full backend run had a Testcontainers/PostgreSQL
  connection reset, while the isolated rerun passed. The later F-010 full
  suite result and any final verification retries are recorded in
  [verification-report.md](./verification-report.md); do not attribute the
  baseline failure's root cause without additional evidence.
- Coverage could not be reported at baseline. F-010 added measurement tooling
  without a threshold; actual measurements are in
  [verification-report.md](./verification-report.md).
- API write effects must be checked only in disposable PostgreSQL 18 data.
- Administrative operations or other operations requiring unavailable roles
  must be marked blocked/not run; do not fabricate credentials or grant
  production access.
- At planning time, the security review, AI-test review log, endpoint
  execution, README/runbook reconciliation, and demonstration were future
  work. Their implementation results and remaining gaps are recorded in the
  linked F-010 reports.
