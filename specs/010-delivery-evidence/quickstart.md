# F-010 Delivery Evidence: Validation Quickstart

This guide records the verified F-010 commands and the remaining limitations.
The original pre-implementation baseline, including one intermittent backend
database-container error, is preserved in [research.md](./research.md).

## Prerequisites

- Windows PowerShell, JDK 25 and the committed Maven Wrapper.
- Node.js 22.23.5 or compatible and npm.
- Podman machine running with the PostgreSQL 18 image available.
- Insomnia and Inso CLI for the local request collection. Inso CLI 13.5.0 was
  verified and used from a temporary executable location. A permanent install
  could not be completed because only about 103 MB of disk space was free for
  an approximately 348 MB executable. Follow the official
  [Inso CLI setup](https://developer.konghq.com/inso-cli/) when installing it
  locally.
- No production credentials, live payment account, production database or
  external deployment.

## Automated verification (verified)

From `backend/`:

```powershell
.\mvnw.cmd -B -ntp clean verify
```

Observed: **589 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
JaCoCo reported instructions 63.25%, branches 43.85%, lines 66.16%, methods
61.76%, classes 95.25%, and complexity 49.69%. No coverage threshold is set.
An earlier pre-implementation full run had one intermittent PostgreSQL
connection reset; the final run passed, and both outcomes are retained in the
verification report. One final verification attempt overlapped frontend
coverage and stopped after 12 tests with a JRE native-memory allocation
failure; the same backend command passed when rerun serially. See the report
for both results.

If tests fail before the Maven report phase, and JaCoCo execution data exists,
run the report goal separately and label its measurements partial:

```powershell
.\mvnw.cmd -B -ntp jacoco:report
```

From `frontend/`:

```powershell
npm ci
npm run typecheck
npm run lint
npm run test -- --run
npm run test:coverage
npm run build
npm run e2e
```

`test:coverage` runs Vitest with its V8 provider. Observed: **85 tests across
15 files passed**; statements 85.58%, branches 79.89%, functions 86.43%, and
lines 85.71%. `typecheck`, `lint`, production `build`, and `npm audit` also
passed; the audit reported 0 vulnerabilities. Generated reports remain
ignored and are not handoff artifacts.

The final F-010 verification did not rerun `npm ci` or `npm run e2e`.
`npm ci` is therefore listed as a setup step but not re-exercised in this
verification. The pre-implementation E2E baseline was 28 passed; it is
historical baseline evidence, not a final F-010 E2E result. The final
synthetic checkout journey was separately recorded and reviewed as described
below.

## API collection and persistent effects (verified)

From the repository root, start the existing run-owned isolated
PostgreSQL/backend environment. Never attach the collection to a shared
developer database.

```powershell
$runId = [guid]::NewGuid().ToString('N')
powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action start -RunId $runId
if ($LASTEXITCODE -ne 0) { throw 'Isolated environment startup failed.' }
try {
    inso --version
    if ($LASTEXITCODE -ne 0) { throw 'Inso CLI version check failed.' }
    inso run collection "Book Worm API" --env "Local" --workingDir "api\insomnia\.insomnia\bookworm-api.yaml"
    if ($LASTEXITCODE -ne 0) { throw "Inso collection failed with exit code $LASTEXITCODE." }
    # Complete any read-only database-effect checks here, before cleanup.
}
finally {
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action stop
    if ($LASTEXITCODE -ne 0) { throw 'Isolated environment cleanup failed.' }
}
```

The directory-based `--workingDir "api\insomnia"` form did not load the
collection; point `--workingDir` directly at the YAML file as shown. The
initial Inso run executed **21 passed** cases; **3 privileged** cases were
blocked and **23** were not run by Inso. On 2026-12-11, the 23 eligible
operations were exercised separately with direct PowerShell HTTP requests:
all returned their expected statuses, and response fields/read-backs were
checked. A terminal-state read-only SQL audit confirmed the resulting
synthetic order, payment, cancellation, return, review, address,
wishlist/follow, and cart state. A targeted 2026-12-11 follow-up reran the six
cart mutation operation IDs and took an immediate read-only SQL snapshot after
each successful response. Other supplemental writes still have terminal-state
SQL evidence and API read-backs rather than per-write snapshots; see
[endpoint-results.md](./endpoint-results.md) for the evidence boundary and
the separate Inso/manual outcome totals. The targeted reruns do not change the
unique-operation coverage totals. See also
[api-operation-coverage.md](./contracts/api-operation-coverage.md).

Perform any read-only database-effect queries inside the `try` block while
that run's container is available. The `finally` block stops the run-owned
environment if Inso returns an error or the command is interrupted. Verify
the container/state file are removed after the run. Consult
[api-operation-coverage.md](./contracts/api-operation-coverage.md) for case
fields and outcome rules.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action stop
```

Do not store actual passwords or tokens in the tracked environment. Cases
requiring unavailable roles or prerequisites are marked blocked/not-run with
the reason; they are not reported as passed.

## Security and privacy checks (verified with limitations)

- Review findings against `docs/engineering-standards.md` and the existing
  runbook security section. The scoped review is in
  [security-review.md](./security-review.md).
- `npm audit` from `frontend/` passed with 0 vulnerabilities.
- The backend opt-in dependency scan requires a session-only `NVD_API_KEY`:
  set it in the current PowerShell session, then run
  `.\mvnw.cmd -B -ntp verify -Psecurity-scan` from `backend/`. Never put the
  key in a file or enable Maven debug logging.
- Gitleaks 8.30.1 scanned a password-free working-tree copy and outgoing
  `main` history with redaction. Each scan reported five reviewed
  `generic-api-key` false positives; no live credential was identified.
- Maven Dependency-Check was **not run** because `NVD_API_KEY` was absent from
  the shell. Do not treat the historical F-001 scan as current evidence.
- The 22-second synthetic checkout demonstration was reviewed and remains
  local; see [verification-report.md](./verification-report.md).

## Handoff rules

README/runbook commands and observed results are recorded in the root
documentation. The template-based PR #6 body is included in
[verification-report.md](./verification-report.md). The [T013 delivery record](./tasks.md#phase-7-convergence)
tracks the published pull requests. Reviewer-access changes, video upload, and deployment remain gated
on separate explicit approval.
