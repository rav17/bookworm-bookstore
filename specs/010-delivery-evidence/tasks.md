# Tasks: F-010 Delivery Evidence

**Input**: Design documents from `specs/010-delivery-evidence/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`,
`contracts/api-operation-coverage.md`, and `quickstart.md`.

**Tests**: The specification explicitly requires automated verification,
coverage reporting, endpoint cases, database-effect checks, and human review
of AI-assisted tests. These validation tasks are included; no new
customer-facing behavior is introduced.

**Organization**: Tasks are grouped by user story and priority. The repository,
feature structure, test harness and baseline already exist, so no additional
project-initialization or shared-foundation tasks are needed.

## Phase 1: Setup

**Purpose**: Project initialization and basic structure.

No tasks. The existing repository, toolchain and F-010 design artifacts are
the setup.

## Phase 2: Foundational

**Purpose**: Shared infrastructure blocking all user stories.

No additional blocking tasks. Each story owns its required coverage,
collection, or handoff work; generated `target/` and `coverage/` outputs are
already ignored by the repository `.gitignore`.

## Phase 3: User Story 1 - Review release verification (Priority: P1) - MVP

**Goal**: Produce an honest, human-reviewed record of AI-assisted tests,
automated test outcomes, coverage measurements, and security findings.

**Independent Test**: A reviewer checks `verification-report.md` against the
commands and generated reports; confirms every AI-assisted test suggestion
has a human disposition; and verifies every security finding has an explicit
severity and disposition, including unresolved items.

### Tasks

- [X] T001 [P] [US1] Add JaCoCo 0.8.16 `prepare-agent` and `report` configuration to `backend\pom.xml`, producing native reports under `backend\target\site\jacoco\` without a coverage threshold.
- [X] T002 [P] [US1] Add the Vitest V8 coverage provider matching Vitest 5.1.2, a `test:coverage` script, and source include/report settings in `frontend\package.json`, `frontend\package-lock.json`, and `frontend\vitest.config.ts`; do not set a threshold.
- [X] T003 [P] [US1] Use AI assistance to propose focused test additions for evidenced F-001–F-009 requirement gaps, verify each candidate against its originating approved feature specification/acceptance criteria and existing behavior (using `api\openapi.yaml` as the oracle only for API assertions), add only justified test assertions to the relevant existing test files, and record intent, accepted/changed/rejected suggestions, resulting files, and human review in `specs\010-delivery-evidence\ai-test-review.md`. The project owner accepted three no-change dispositions and approved a sign-out/recovery candidate; two focused assertions were added.
- [X] T004 [US1] Run the backend and frontend verification/coverage commands from `specs\010-delivery-evidence\quickstart.md`; record exact commands, test counts, native coverage metrics, failures, skips, and any partial/unavailable reports in `specs\010-delivery-evidence\verification-report.md`. If Maven stops before JaCoCo's report phase, run `.\mvnw.cmd -B -ntp jacoco:report` against available execution data and label the result partial.
- [X] T005 [US1] Perform the scoped defensive security review using `docs\engineering-standards.md`, `docs\runbook.md`, available test evidence, `npm audit`, and the approved secret-scan procedure; run Maven Dependency-Check only when `NVD_API_KEY` is available in the shell, and record evidence, severity, disposition, remediation status, and unrun scans in `specs\010-delivery-evidence\security-review.md`.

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

- [X] T006 [P] [US2] Set up and record the supported Windows Inso CLI version, then create the repository-local Insomnia v5 project and placeholder-only local environment under `api\insomnia\.insomnia\`; keep credentials and private values out of tracked files.
- [X] T007 [US2] Recount the current `api\openapi.yaml` method/path operations and create one Insomnia request case per operation in `api\insomnia\.insomnia\bookworm-api.yaml`, including `operationId` when defined, role/CSRF prerequisites, synthetic inputs, expected status/schema, and expected database effect (including no persistent mutation for reads); update `specs\010-delivery-evidence\contracts\api-operation-coverage.md` with the actual operation mapping.
- [X] T008 [US2] Run the collection against the run-owned PostgreSQL 18/backend environment from `frontend\e2e\environment.ps1`, assert each executed response's expected status/schema, verify each executed write with a read-only query against that run's database, confirm reads have no persistent mutation, and record passed/failed/blocked/not-run outcomes and sanitized evidence in `specs\010-delivery-evidence\endpoint-results.md`; always stop and verify cleanup, including after failure or interruption.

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

- [X] T009 [US3] Update root `README.md` and `docs\runbook.md` with the implemented F-010 scope, prerequisites, local API collection setup, API documentation links, and exact verification commands/results; exercise each added setup/verification instruction in a clean local environment or label it unverified.
- [X] T010 [US3] Record the core F-009 shopping journey (browse, basket, checkout, mock payment, confirmation) with synthetic data, review the recording for secrets/payment/personal data, keep the video outside tracked files, and document its local path and review outcome in `specs\010-delivery-evidence\verification-report.md`.
- [X] T011 [US3] Inspect `.github\pull_request_template.md` and `.github\PULL_REQUEST_TEMPLATE\`, then prepare a complete PR-body draft in `specs\010-delivery-evidence\verification-report.md` that preserves the template's headings, comments, checklist items, and ordering, fills only verified facts, and maps each acceptance criterion to evidence; record the publication authorization and keep reviewer-access changes separately gated.

**Checkpoint**: README/runbook instructions match actual results; the local
demo is reviewed and not uploaded; PR and reviewer-access status are accurate.

## Phase 6: Polish and Cross-Cutting Verification

**Purpose**: Reconcile evidence, retained requirements and implementation.

- [X] T012 Run final backend/frontend/collection checks after all story changes, verify the new README/runbook instructions in a clean local environment or mark them unverified, update the acceptance-criteria verification table in `specs\010-delivery-evidence\tasks.md` with actual outcomes and evidence links, verify no coverage output or sensitive data is staged, run `git diff --check`, refresh the local code graph with `graphify update .`, and reconcile `specs\010-delivery-evidence\spec.md`, `plan.md`, `quickstart.md`, `README.md`, and `docs\runbook.md`.

## Dependencies and Execution Order

### Phase dependencies

- **Setup (Phase 1)**: No separate task; existing repository/toolchain are in place.
- **Foundational (Phase 2)**: No additional shared blocker; story tasks start after implementation approval.
- **US1 (Phase 3)**: T001, T002 and T003 can run in parallel. T004 depends on T001–T003; T005 follows the test and review evidence.
- **US2 (Phase 4)**: T006 can start independently. T007 depends on T006; T008 depends on T007.
- **US3 (Phase 5)**: T009–T011 depend on the relevant results from US1 and US2.
- **Polish (Phase 6)**: T012 depends on all desired user-story tasks.

### User-story dependencies

- **US1 (P1)**: Independent after the implementation gate; no dependency on another user story.
- **US2 (P2)**: Independent after the implementation gate; does not depend on US1, but must not run container-backed checks concurrently with the full Maven Testcontainers suite on the shared Podman machine.
- **US3 (P3)**: Depends on US1/US2 evidence so documentation and handoff links reflect actual outcomes.

### Parallel opportunities

- Run T001, T002 and T003 in parallel; they touch Maven configuration, frontend coverage configuration, and test/review artifacts respectively.
- T006 can proceed alongside US1 setup/review tasks because its files and local CLI setup are separate.
- Build the API collection only after its environment is ready (T006 -> T007); execute it after building the collection (T007 -> T008).
- Do not run T004's container-backed backend suite at the same time as T008's disposable API environment; both use the shared Podman machine.
- US3 documentation, demo and local PR handoff depend on recorded evidence and should not be parallelized with changes to the same report.

## Verification Table

Actual results below are from completed implementation and final verification.
The pre-implementation baseline, including the intermittent backend
PostgreSQL connection reset and isolated 2/2 rerun, remains recorded in
[research.md](./research.md); the final-verification memory event is disclosed
in [verification-report.md](./verification-report.md).

| Acceptance criterion / preserved behavior | Task IDs | Assertion or procedure | Actual result / evidence |
|---|---|---|---|
| SC-001: 100% of current OpenAPI operations map to cases; execution outcomes are recorded. | T007, T008, T012 | Recount method/path operations, include `operationId` when defined, compare to collection/mapping, and record Inso status/schema checks separately from supplemental HTTP status/key-field checks. | 47/47 method/path pairs and `operationId` values matched; 47 unique request IDs; 44 operation-level passes and 3 privileged cases blocked. Inso executed 21 passes; 23 supplemental calls used PowerShell. See [mapping](./contracts/api-operation-coverage.md) and [results](./endpoint-results.md). |
| SC-002: Every executed API write has its expected persistent effect checked in controlled non-production data. | T007, T008, T012 | Compare write effects with read-only checks against the run-owned PostgreSQL 18 database and preserve limitations where only terminal-state evidence is available. | Initial registration/address effects were checked. A targeted fresh run added immediate SQL snapshots for all six cart mutations: quantity, coupon selection/clearing, points selection/clearing without balance debit, and item removal. Other supplemental writes still have terminal-state SQL evidence and API read-backs rather than per-write snapshots; see [results](./endpoint-results.md). |
| SC-003: Report exact commands, counts, actual coverage measurements, and blocked/not-run checks; no invented threshold. | T001, T002, T004, T012 | Inspect JaCoCo/Vitest native reports and verification report; verify failures and partial reports are clearly distinguished. | Serial backend `.\mvnw.cmd -B -ntp clean verify`: 589 passed, 0 failures/errors/skips; JaCoCo 63.25% instructions, 43.85% branches, 66.16% lines, 61.76% methods, 95.25% classes, 49.69% complexity. Frontend `npm run test:coverage`: 85 tests/15 files; 85.58% statements, 79.89% branches, 86.43% functions, 85.71% lines. `typecheck`, `lint`, `build`, and `npm audit` passed (0 vulnerabilities). No threshold. |
| SC-004: Each AI-assisted test change has human review; every security finding has a disposition. | T003, T005, T012 | Review `ai-test-review.md` for accepted/changed/rejected suggestions and `security-review.md` for evidence, severity and disposition. | Three suggestions rejected as duplicates; two sign-out/recovery assertions approved and added. Five Gitleaks heuristic matches per scan reviewed as false positives; npm audit 0; Dependency-Check not run without `NVD_API_KEY`. |
| SC-005: README/runbook setup and verification instructions are exercised or labelled unverified. | T009, T012 | Exercise added setup/verification steps in a clean local environment and compare with captured results; label any unexercised step unverified. | Backend/frontend commands and the run-owned API flow exercised; cleanup snippet syntax-checked. `npm ci` and final `npm run e2e` were not rerun and are explicitly identified; 28 E2E passes are baseline only. |
| SC-006: Handoff links reports, API materials/results, security review, docs, PR and demo, or identifies authorization/prerequisite blockers. | T009–T013 | Check the report links and read back each published PR's body, base, head, and changed files from GitHub. | [F-010 PR #2](https://github.com/rav17/bookworm-bookstore/pull/2) targets `main`. Its template body links the API contract, collection, and dated verification evidence. [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6) publishes the 2026-12-11 supplemental API evidence. The demo and script remain local. |
| Preserved behavior: API contract, authorization/ownership, CSRF, pricing, idempotency, payment mock behavior and existing product journeys remain unchanged. | T003–T008, T012 | Run existing backend/frontend/E2E regressions; inspect API cases and reviewed test diffs for unintended production behavior changes. | F-010 changed test/coverage tooling and evidence, not product API/runtime behavior. Backend and frontend verification passed; API response checks and the synthetic checkout passed. E2E was not rerun; baseline 28 passed is historical. The later basket-count repair is documented separately in the [bug verification report](../../.specify/bugs/stale-basket-count/test.md). |
| Edge case: unavailable database, role or prerequisite is not reported as passed. | T008, T012 | Verify outcome is blocked/not-run with an explicit reason and no fabricated result. | Three privileged operations are blocked. The other 44 operations have pass evidence; 23 were supplemental direct-HTTP calls, not Inso collection runs. |
| Edge case: unresolved security finding remains visible and is not described as fixed. | T005, T012 | Review finding status and its verification evidence. | Dependency-Check is explicitly unrun; the five heuristic matches are disclosed as reviewed false positives, not as a clean scan. |
| Edge case: secrets/private data are not included in reports or recording. | T005, T010, T012 | Inspect sanitized scan output and the local recording before handoff. | Redacted scans and demo review used synthetic data only; no live secret or real personal/payment data identified. Temporary review-frame PNGs were removed. |
| Edge case: PR publication, access changes and video upload remain gated. | T010–T013 | Confirm the owner authorized each publication before pushing the delivery branch and opening the PR. | The owner authorized the F-010 documentation PR and its completion record only. PR #2 was later merged by @rav17 on 2026-12-11 (merge commit `28a36aa`). [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6) was opened after a further separate authorization and merged by @rav17 to `main` on 2026-12-11 (merge commit `41d7e6f`). No reviewer invitation, access change, video upload, or deployment was performed. |

## Parallel Example: User Story 1

```text
Run together:
T001 Configure Java coverage in backend\pom.xml
T002 Configure frontend coverage in frontend\package.json and frontend\vitest.config.ts
T003 Review AI-assisted test candidates and record human decisions

Then:
T004 Run the coverage and test commands after T001-T003 complete.
T005 Complete the scoped security review using the resulting evidence.
```

## Implementation Strategy

### MVP First (User Story 1)

1. Complete T001–T003, then T004–T005.
2. Independently validate the test/coverage report, AI test review and security findings.
3. Keep the current intermittent backend baseline error visible; do not fix it outside an approved repair scope.

### Incremental delivery

1. Deliver US1 verification evidence first.
2. Add US2 endpoint mapping and isolated database-effect evidence.
3. Complete US3 documentation and local-only handoff.
4. Run T012 and update every verification-table row from actual execution.

## Notes

- `[P]` marks tasks that can proceed in parallel without editing the same files.
- `[US1]`–`[US3]` map to the stories in `specs/010-delivery-evidence/spec.md`.
- T001–T012 prepare local evidence. Only T013 can publish an F-010 PR, each time after separate owner authorization under FR-007 (PR #2, then the supplemental-evidence PR #6). Reviewer access, demo upload, and deployment are outside T013; never commit secrets.
- If verification discovers a product defect or unexpected database effect, record the evidence and use the separately approved bug/feature workflow rather than silently expanding F-010.

## Phase 7: Convergence

- [X] T013 Publish the F-010 pull request with the [API review guide](./contracts/api-operation-coverage.md) and [verification report](./verification-report.md) after separate owner authorization (FR-007).

Published and verified on 2026-12-11: [F-010 delivery PR #2](https://github.com/rav17/bookworm-bookstore/pull/2) opened for review from `docs/f010-delivery-handoff` to `main`. GitHub returned the six expected documentation files and the verified PR body with 13 revision-pinned evidence links. The original evidence was already on `main`; the separate basket-count repair is not in this PR. PR #2 was subsequently merged by @rav17 on 2026-12-11 as `28a36aa`; no review approval or review comments were recorded. The merge was a separate action after publication.

Supplemental evidence published on 2026-12-11: after a further separate owner authorization, [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6) was opened for review from `feature/f012-member-recommendations-f009-architecture` to `main`. It updates the six F-010 evidence files with the 2026-12-11 supplemental direct-HTTP run (23 operations) and the targeted per-write SQL snapshots for six cart mutations. After PRs #2–#5 merged, its conflicts with `main` were resolved by merging `main` into the branch; PR #2 remains the original T013 delivery record. PR #6 was merged by @rav17 to `main` on 2026-12-11 as `41d7e6f`.
