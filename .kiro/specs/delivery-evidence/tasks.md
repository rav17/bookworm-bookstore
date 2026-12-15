# Implementation Plan

## Phase 1: Setup

## Phase 2: Foundational

## Phase 3: User Story 1 - Review release verification (Priority: P1) - MVP

**Goal**: Produce an honest, human-reviewed record of AI-assisted tests,
automated test outcomes, coverage measurements, and security findings.

**Independent Test**: A reviewer checks `verification-report.md` against the
commands and generated reports; confirms every AI-assisted test suggestion
has a human disposition; and verifies every security finding has an explicit
severity and disposition, including unresolved items.

### Tasks

- [x] T001 [P] [US1] Add JaCoCo 0.8.16 `prepare-agent` and `report` configuration to `backend\pom.xml`, producing native reports under `backend\target\site\jacoco\` without a coverage threshold.
  _Requirements: 1_
- [x] T002 [P] [US1] Add the Vitest V8 coverage provider matching Vitest 5.1.2, a `test:coverage` script, and source include/report settings in `frontend\package.json`, `frontend\package-lock.json`, and `frontend\vitest.config.ts`; do not set a threshold.
  _Requirements: 1_
- [x] T003 [P] [US1] Use AI assistance to propose focused test additions for evidenced F-001–F-009 requirement gaps, verify each candidate against its originating approved feature specification/acceptance criteria and existing behavior (using `api\openapi.yaml` as the oracle only for API assertions), add only justified test assertions to the relevant existing test files, and record intent, accepted/changed/rejected suggestions, resulting files, and human review in `specs\010-delivery-evidence\ai-test-review.md`. The project owner accepted three no-change dispositions and approved a sign-out/recovery candidate; two focused assertions were added.
  _Requirements: 1_
- [x] T004 [US1] Run the backend and frontend verification/coverage commands from `specs\010-delivery-evidence\quickstart.md`; record exact commands, test counts, native coverage metrics, failures, skips, and any partial/unavailable reports in `specs\010-delivery-evidence\verification-report.md`. If Maven stops before JaCoCo's report phase, run `.\mvnw.cmd -B -ntp jacoco:report` against available execution data and label the result partial.
  _Requirements: 1_
- [x] T005 [US1] Perform the scoped defensive security review using `docs\engineering-standards.md`, `docs\runbook.md`, available test evidence, `npm audit`, and the approved secret-scan procedure; run Maven Dependency-Check only when `NVD_API_KEY` is available in the shell, and record evidence, severity, disposition, remediation status, and unrun scans in `specs\010-delivery-evidence\security-review.md`.
  _Requirements: 1_

**Checkpoint**: The verification report contains actual test/coverage results
and AI review evidence; security findings are explicit and unresolved
high-impact items are not represented as fixed.

## Phase 4: User Story 2 - Verify the documented API (Priority: P2)

**Goal**: Map every current OpenAPI operation to a request case and verify
executed writes against controlled, non-production database effects.

**Independent Test**: Recount operations from `api\openapi.yaml`, confirm one
case per method/path with preconditions and expected results, run eligible
cases against the isolated environment, and verify persistent effects for
each executed write. Missing roles or prerequisites are reported as blocked
or not-run.

### Tasks

- [x] T006 [P] [US2] Set up and record the supported Windows Inso CLI version, then create the repository-local Insomnia v5 project and placeholder-only local environment under `api\insomnia\.insomnia\`; keep credentials and private values out of tracked files.
  _Requirements: 2_
- [x] T007 [US2] Recount the current `api\openapi.yaml` method/path operations and create one Insomnia request case per operation in `api\insomnia\.insomnia\bookworm-api.yaml`, including `operationId` when defined, role/CSRF prerequisites, synthetic inputs, expected status/schema, and expected database effect (including no persistent mutation for reads); update `specs\010-delivery-evidence\contracts\api-operation-coverage.md` with the actual operation mapping.
  _Requirements: 2_
- [x] T008 [US2] Run the collection against the run-owned PostgreSQL 18/backend environment from `frontend\e2e\environment.ps1`, assert each executed response's expected status/schema, verify each executed write with a read-only query against that run's database, confirm reads have no persistent mutation, and record passed/failed/blocked/not-run outcomes and sanitized evidence in `specs\010-delivery-evidence\endpoint-results.md`; always stop and verify cleanup, including after failure or interruption.
  _Requirements: 2_

**Checkpoint**: Every current operation is represented; each executed write
has an observed database effect; no production/shared database or real user
data was used.

## Phase 5: User Story 3 - Prepare the delivery handoff (Priority: P3)

**Goal**: Make local setup and verification instructions accurate, record a
privacy-reviewed demonstration, and prepare a reviewable but unpublished
handoff.

**Independent Test**: Follow each changed README/runbook instruction and
compare it with actual recorded results; inspect the local demo for secrets
and personal data; and confirm the handoff identifies the PR/publication and
video-sharing status accurately.

### Tasks

- [x] T009 [US3] Update root `README.md` and `docs\runbook.md` with the implemented F-010 scope, prerequisites, local API collection setup, API documentation links, and exact verification commands/results; exercise each added setup/verification instruction in a clean local environment or label it unverified.
  _Requirements: 3_
- [x] T010 [US3] Record the core F-009 shopping journey (browse, basket, checkout, mock payment, confirmation) with synthetic data, review the recording for secrets/payment/personal data, keep the video outside tracked files, and document its local path and review outcome in `specs\010-delivery-evidence\verification-report.md`.
  _Requirements: 3_
- [x] T011 [US3] Inspect `.github\pull_request_template.md` and `.github\PULL_REQUEST_TEMPLATE\`, then prepare a complete PR-body draft in `specs\010-delivery-evidence\verification-report.md` that preserves the template's headings, comments, checklist items, and ordering, fills only verified facts, and maps each acceptance criterion to evidence; record the publication authorization and keep reviewer-access changes separately gated.
  _Requirements: 3_

**Checkpoint**: README/runbook instructions match actual results; the local
demo is reviewed and not uploaded; PR and reviewer-access status are accurate.

## Phase 6: Polish and Cross-Cutting Verification

- [x] T012 Run final backend/frontend/collection checks after all story changes, verify the new README/runbook instructions in a clean local environment or mark them unverified, update the acceptance-criteria verification table in `specs\010-delivery-evidence\tasks.md` with actual outcomes and evidence links, verify no coverage output or sensitive data is staged, run `git diff --check`, refresh the local code graph with `graphify update .`, and reconcile `specs\010-delivery-evidence\spec.md`, `plan.md`, `quickstart.md`, `README.md`, and `docs\runbook.md`.

## Phase 7: Convergence

- [x] T013 Publish the F-010 pull request with the [API review guide](./contracts/api-operation-coverage.md) and [verification report](./verification-report.md) after separate owner authorization (FR-007).
