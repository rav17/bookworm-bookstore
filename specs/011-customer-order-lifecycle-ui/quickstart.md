# Customer Order Lifecycle UI: Validation Guide

This guide lists the commands used to validate the implementation. The
results recorded on 2026-12-11 are actual runs against the final F-011 code.
The acceptance mapping is in the verification table of
[tasks.md](./tasks.md#acceptance-verification-table).

## Prerequisites

- Windows PowerShell, Node.js version allowed by `frontend/package.json`, npm,
  Java/Maven Wrapper, and Podman with its supported machine running.
- Do not use a shared or production database. The Playwright global setup
  creates a run-owned PostgreSQL 18 container and a run-owned backend on
  loopback; global teardown removes those resources.
- Before granting test-only ADMIN authority or calling operations routes, the
  fixture must verify `frontend/e2e/.state/run.json` matches the active run ID
  and exact `bw-e2e-<RunId>` container name, then confirm that container is
  running. Fail closed on any mismatch.
- Run all Node commands from `frontend\`.
- Before a Playwright run, confirm that `frontend\e2e\.state\run.json` does not
  exist and that ports 8080 and 5173 have no listener. A stale state file
  means an earlier run did not tear down cleanly.
- The run-owned backend receives `BOOKWORM_SHIPPING_RETURNINSTRUCTIONS` from
  `frontend/e2e/environment.ps1`. Without it, F-007 rejects return requests
  with 409 (fail closed). The value is test-only text, not production
  configuration.

## Focused unit and component checks

```powershell
Set-Location frontend
npm run test -- --run src/features/orders/orderLifecycle.test.tsx src/features/orders/orderLifecycleApi.test.tsx src/features/orders/orders.test.tsx src/features/orders/statusLabels.test.ts src/shared/api/recovery.test.ts
```

Covers cancellation confirmation, duplicate-submit blocking, every refund,
return, and return-shipment state, all three return reasons, invalid
(over-quantity and fractional) return quantities, uncertain-outcome
reconciliation with the saved key, keyboard focus after each step change,
owner-scoped API reads and writes, recovery-record validation, status labels,
and the absence of invented delivery dates.

Result after convergence corrections (2026-12-11): **passed**. Test Files
5 passed (5); Tests 82 passed (82). This includes delayed lifecycle responses
after session cleanup, mixed physical/digital lines with prior returns, and
read-only progress refresh with preserved review state and visible errors.

## Full unit regression

```powershell
Set-Location frontend
npm run test -- --run
```

Result after convergence corrections (2026-12-11): **passed**. Test Files
18 passed (18); Tests 149 passed (149).

## Static and production checks

```powershell
Set-Location frontend
npm run typecheck
npm run lint
npm run build
```

Result (2026-12-11): all three **passed** with exit code 0. Vite printed
`✓ built in 780ms`.

## Integrated browser scenarios

```powershell
Set-Location frontend
npm run e2e -- --grep "customer order lifecycle"
```

These nine journeys in `frontend/e2e/order-lifecycle.spec.ts` run in the
run-owned environment:

- Confirmed, shipped, delivered, and digital-only presentation, with no
  invented tracking.
- Explicit-confirmation cancellation with snapshot comparison.
- Dropped-response reconciliation for cancellation and for returns.
- Service-rejected cancellation and return.
- Partial physical return (one of two purchased units) with separate
  shipment and refund progress, updated using "Refresh order progress".
- Guest and non-owner privacy.
- A keyboard-only cancellation-and-return journey with axe checks and native
  Chromium rejection of excessive (`3`) and fractional (`1.5`) quantities.

The operations identity used to advance shipments exists only in that
isolated run.

Original focused result (2026-12-11, before convergence corrections):
**passed**, 9 passed (2.1m). All nine updated journeys also passed in the final
full browser regression below. The keyboard/axe journey
logged `[F-011 axe] <state>: 0 serious/critical, 0 total` for seven states:
cancellation-available, cancellation-confirmation, cancellation-accepted,
return-form, return-validation-error, return-review, and return-progress.

## Full browser regression

```powershell
Set-Location frontend
npm run e2e
```

This command verifies that the F-011 status labels and shared fixtures do not
regress the other Playwright specs.

Final result (2026-12-11): **passed**, 37 passed (4.2m), across eight spec files.
The same run logged `0 serious/critical, 0 total` for all seven `[F-011 axe]`
states and all 35 existing `[T041 axe]` states, including `order-detail`,
which now contains the lifecycle panel. Teardown printed `Stopped backend
PID 29072 and removed the isolated PostgreSQL container.`

The first convergence regression attempt had 33 passes, two failures and
two not run: the new refresh announcement made an existing broad status
locator ambiguous, and subsequent fixture setup failed after the worker
restart. Narrowing the assertion to "Current status:" fixed the introduced
selector conflict; the full isolated rerun passed without changing privacy
fixtures. After teardown, no E2E state file or port 8080/5173 listener remained.

## Using lifecycle progress

Open **Orders**, choose an owned order, and use the separate confirmation
or return review before submitting. Return quantities apply only to
physical lines; the backend decides timing and cumulative eligibility.
Choose **Refresh order progress** to read later shipment or refund state
without resubmitting the action. An uncertain submission keeps the saved
intent for server reconciliation rather than inventing a success.

## Not run

- Browsers other than Chromium. The Playwright configuration defines only a
  Chromium project.
- Manual screen-reader review. The keyboard flow and automated axe checks
  do not replace an assistive-technology walkthrough.
- Production-like or deployed environments. Deployment is out of scope.

## Acceptance evidence

Each FR/SC row in the feature task verification table links to the
assertions or browser scenarios above. A successful build alone does not
verify service authorization, idempotent reconciliation, privacy, or
accessible interaction.
