# F-010 Delivery Verification Report

**Delivery status**: See [T013: F-010 pull request](./tasks.md#phase-7-convergence).
The results below are from the December 10 verification run, not a test of a later branch.
**Date**: 2026-12-10  
**Scope**: Coverage reporting, reviewed AI-assisted tests, API operation
coverage/execution, scoped security review, verified documentation, and a
synthetic local shopping demonstration. No product API or runtime behavior
was intentionally changed.

## Verification summary

| Area | Command / procedure | Result |
|---|---|---|
| Backend | From `backend/`: `.\mvnw.cmd -B -ntp clean verify` | **Passed**: 589 tests, 0 failures, 0 errors, 0 skipped. JaCoCo: instructions 63.25%, branches 43.85%, lines 66.16%, methods 61.76%, classes 95.25%, complexity 49.69%. No threshold is configured. |
| Frontend tests and coverage | From `frontend/`: `npm run test:coverage` | **Passed**: 85 tests across 15 files. Vitest V8: statements 85.58%, branches 79.89%, functions 86.43%, lines 85.71%. |
| Frontend static checks | From `frontend/`: `npm run typecheck`; `npm run lint`; `npm run build` | All **passed**. |
| Frontend dependency audit | From `frontend/`: `npm audit` | **Passed**: 0 vulnerabilities reported. |
| API operation execution | Inso CLI 13.5.0 against the run-owned PostgreSQL 18/backend environment | 47/47 operations represented; 21 passed, 3 blocked, 23 not run. See [endpoint results](./endpoint-results.md). |
| AI-assisted test review | Human review of suggestions and additions | Three suggestions rejected as duplicate coverage; one sign-out/recovery candidate approved and implemented as two focused assertions. See [AI test review](./ai-test-review.md). |
| Security/privacy review | Gitleaks 8.30.1, `npm audit`, evidence and demo review | Five reviewed Gitleaks heuristic false positives per scan; no live credential identified. Maven Dependency-Check not run because `NVD_API_KEY` was absent. See [security review](./security-review.md). |
| Demo | Browser-driven synthetic checkout; reviewed recording | Passed: paperback basket, current checkout quote, approved simulated payment, and order confirmation. Recording duration 22 seconds. |

The pre-implementation baseline included one intermittent PostgreSQL
connection-reset error in a 589-test Maven run; its isolated rerun passed
2/2. The final full Maven verification passed all 589 tests. The baseline
failure is preserved in [research.md](./research.md), not rewritten as a
successful baseline. During final T012 verification, an initial backend run
overlapped the frontend coverage run and its Surefire fork stopped after 12
tests with a native-memory allocation failure (1,724,880 bytes); it reported
no assertion failures. The same backend command was rerun serially and passed
all 589 tests in 6:54. This transient environment failure is disclosed rather
than counted as a passing run.

## API execution

The method/path inventory was recounted from `api/openapi.yaml`: **47
operations**. The Inso v5 collection has one case per operation and passed
collection/schema validation. Its successful local command used a
`--workingDir` path directly to
`api/insomnia/.insomnia/bookworm-api.yaml`; the directory form did not load
the data source.

21 operations passed their response checks. Read-only database counts were
unchanged for the public and authenticated read groups. Registration changed
the synthetic member count from 0 to 1; address creation changed the address
count from 0 to 1, and deletion changed it from 1 to 0. Login established a
session used by subsequent authenticated reads; the application has no
database-backed Spring Session configuration, so no business-database row
change was expected for that operation.

Three privileged shipment/return operations were blocked because no
authorized `ADMIN`/`shipping:manage` identity was provisioned. The remaining
23 cases are explicitly not run because their operation-specific fixtures
or action sequences were not exercised. This is not a claim that those
operations are unavailable. All final outcomes and reasons are recorded in
[api-operation-coverage.md](./contracts/api-operation-coverage.md) and
[endpoint-results.md](./endpoint-results.md).

After cleanup, a local YAML check matched all 47 collection method/path pairs
to the OpenAPI inventory, found 47 unique Insomnia request IDs, and confirmed
the recorded outcome totals (21 passed, 3 blocked, 23 not run). The collection
was not re-executed after its isolated environment was stopped; these checks
validate its structure and preserved outcomes without changing test data.

The isolated environment was stopped. The stop script reported backend PID
29104 stopped and the container removed; verification found no port 8080
listener, no matching container, and no active run state file.

## Security and privacy

The scoped review found no confirmed live secret or exploitable
vulnerability, but it does not certify the full application as security
clean. Gitleaks reported five `generic-api-key` matches in each scan: fixed
synthetic idempotency-key test fixtures, fake password-redaction sentinels,
and a documented error-code string. The findings were reviewed as false
positives; their redacted temporary reports were removed. The backend
Dependency-Check scan was not run because `NVD_API_KEY` was not present in
the shell. The prior F-001 scan is not used as current evidence.

The demonstration uses synthetic account/address values and the application's
simulated payment. It contains no real card, bank, or wallet credentials,
production data, session/CSRF values, or real personal data. A sampled-frame
review and the complete scripted flow review found no sensitive content. The
video remains local and was not uploaded.

## Demonstration deliverables

- Video: `$env:USERPROFILE\.copilot\session-state\82a13307-dd48-40d5-bcf3-0ff35105c6d6\delivery-checkout-demo.webm`
- Script: `$env:USERPROFILE\.copilot\session-state\82a13307-dd48-40d5-bcf3-0ff35105c6d6\delivery-checkout-demo.js`

Expected outcome: browse an in-stock book, add a paperback, review the
server-calculated ₹600.00 checkout, choose the approved simulated UPI outcome,
and reach an order confirmation. Actual outcome: all assertions passed and
the confirmation displayed payment success, the selected item, and ₹600.00.
After confirmation, the header briefly displayed a stale basket count of 1;
opening the basket showed it empty and the header count 0. This was outside
F-010's scope at the time. It was subsequently assessed, fixed, and verified
on 2026-12-11: the successful-checkout E2E test now reaches confirmation with
`Basket (0)` without opening the basket, and the focused placement suite
passes. See the [bug assessment](../../.specify/bugs/stale-basket-count/assessment.md),
[fix](../../.specify/bugs/stale-basket-count/fix.md), and
[verification](../../.specify/bugs/stale-basket-count/test.md). The historical
F-010 run itself was not rerun or retroactively changed.

## Unrun, blocked, and authorization-gated work

- Maven Dependency-Check: not run; `NVD_API_KEY` was unavailable.
- API cases: 3 blocked for the privileged role and 23 not run; see the
  operation-level reasons in [endpoint-results.md](./endpoint-results.md).
- Inso CLI 13.5.0 worked from a temporary executable location. A permanent
  installation was not possible in the available disk space.
- `npm ci` and `npm run e2e` were not rerun in final F-010 verification. The
  pre-implementation E2E baseline of 28 passed remains historical evidence;
  the synthetic checkout demonstration was separately executed and reviewed.
- No production/shared database, live payment provider, or deployed service
  was used.
- At the time this report was first prepared, no PR had been created or
  published. After separate explicit authorization, the
  [F-010 delivery PR #2](https://github.com/rav17/bookworm-bookstore/pull/2)
  was published and merged to `main` by @rav17 on 2026-12-11 (`28a36aa`).
  Reviewer access was not changed, the video was not uploaded, and no
  deployment occurred.

## Final cross-cutting checks

- `git diff --check` passed; no files are staged. JaCoCo, frontend coverage,
  and frontend build outputs are ignored by Git.
- The final collection check matched all 47 OpenAPI operations and their
  `operationId` values, confirmed unique request IDs, and verified the
  recorded 21/3/23 outcome counts.
- `graphify update .` completed and rebuilt the code graph. The updater
  skipped 11 SQL files because the optional `tree_sitter_sql` parser is not
  installed; no parser dependency was installed for this delivery.
- The run-owned API state file is absent; ports 8080 and 5173 are not
  listening. The five sampled demo-frame PNGs and crash logs from the
  disclosed memory-limited test attempt were removed.

## Local pull request-body draft (historical, 2026-12-10)

The following draft preserves the repository template headings, comments,
checklist items, and order. The repository has no confirmed reviewer names or
related issue, so those remain pending/N/A rather than invented.

## Summary and scope

<!-- Describe the outcome, why it is needed, and what is deliberately excluded. -->

- Work type: Brownfield delivery evidence
- Related issue or work item: N/A; no linked issue was provided.
- Specification owner: Project owner; name not recorded in repository artifacts.
- Required reviewers: Pending; no reviewers were confirmed.

## Source artifacts

<!-- Replace with repository-relative links. Use N/A with a reason where a
workflow does not require an artifact; do not create a feature spec for a repair
or documentation-only change merely to fill this template. -->

- Specification: [F-010 spec](./spec.md)
- Plan and research: [plan](./plan.md), [research](./research.md)
- Tasks: [tasks and verification table](./tasks.md)
- Bug assessment, fix, and verification reports (repairs/hotfixes): N/A; this is not a repair.
- Alternative plans and comparison evidence (exploratory work): N/A; no alternatives were prototyped.

## Requirements and verification evidence

<!-- One row per in-scope acceptance criterion, including relevant edge cases
and preserved behavior. Cite an existing criterion ID or story/scenario heading.
Link the task and test/assertion or manual procedure. Record commands, environment,
and results below or link durable evidence. A matching test name, generated test,
or structural check alone does not prove behavior. For documentation-only work,
describe the actual review performed instead of inventing runtime tests. -->

| Criterion / expected behavior | Task ID or scoped change | Test/assertion or manual procedure | Actual result and evidence |
| --- | --- | --- | --- |
| SC-001: All documented API operations are represented and outcomes recorded. | T006-T008 | Recounted `api/openapi.yaml`; validated the 47-case Insomnia collection and executed eligible cases in isolated PostgreSQL 18. | 47/47 mapped; 21 passed, 3 blocked, 23 not run. [Mapping](./contracts/api-operation-coverage.md), [results](./endpoint-results.md). |
| SC-002: Executed persistent API writes have their effects checked in controlled data. | T008 | Read-only row-count checks before/after registration and address creation/deletion; authenticated reads followed login. | Registration 0→1; address 0→1→0; reads unchanged. Session is in-memory; no business DB mutation expected. [Results](./endpoint-results.md). |
| SC-003: Exact test counts, coverage, and unavailable checks are reported without a new threshold. | T001-T004 | `.\mvnw.cmd -B -ntp clean verify`; `npm run test:coverage`; frontend typecheck, lint, build and audit. | Backend 589 passed, no failures/errors/skips; frontend 85 tests/15 files passed. Native coverage and command outcomes are in this report and [quickstart](./quickstart.md). |
| SC-004: AI-assisted tests have human dispositions and security findings have explicit status. | T003, T005 | Reviewed AI suggestions; ran redacted Gitleaks scans and npm audit; checked `NVD_API_KEY` availability. | Human decisions recorded; five scanner false positives reviewed per scan; npm audit 0; Dependency-Check not run. [AI review](./ai-test-review.md), [security review](./security-review.md). |
| SC-005: README/runbook instructions are exercised or labelled unverified. | T009 | Compared documented commands with the backend, frontend and Inso runs; reviewed the run-owned environment cleanup. | Added commands and observed results match; temporary Inso install limitation and unrun Dependency-Check are explicit. [README](../../README.md), [runbook](../../docs/runbook.md). |
| SC-006: Handoff links reports, API materials, security review, documentation, PR and demo or states blockers. | T009-T013 | Reviewed report links, PR #2 body and changed files, video/script paths, and authorization status. | [PR #2](https://github.com/rav17/bookworm-bookstore/pull/2) was published and merged; its body links the API contract, collection, and dated verification evidence. The video and script remain local; reviewer access was not changed, no upload or deployment occurred. |
| Preserved behavior: API contract, authorization/ownership, CSRF, pricing, idempotency, mock payment and existing journeys remain unchanged. | T003-T008 | Full backend/frontend checks; Inso responses; scripted UI journey against the isolated environment. | F-010 changed test/coverage tooling and evidence, not product API/runtime behavior. The historical basket-count observation above was later addressed in a separate fix; its focused component and checkout E2E verification passed (see linked bug report). |
| Edge case: missing roles or fixtures are not reported as passed. | T008 | Compared each operation's prerequisites with the isolated run and recorded outcomes. | Three privileged cases are blocked; 23 cases are not run with reasons. |
| Edge case: secrets/private data are absent from reports and recording. | T005, T010 | Reviewed redacted Gitleaks findings and sampled demo frames/script; used only synthetic values. | No live secret or real personal/payment data identified. Gitleaks heuristic false positives are disclosed. |
| Edge case: PR publication, access changes and video upload remain gated. | T010-T013 | Confirm the owner authorized publication before opening the PR; distinguish it from reviewer access, video upload and deployment. | PR #2 was published after separate authorization and later merged. No reviewer invitation/access change, video upload, or deployment occurred. |

- Commands and environment: Commands were run from the documented `backend/`,
  `frontend/`, or repository-root directories. The API and browser demo used
  a run-owned PostgreSQL 18/backend environment on loopback with synthetic
  data. Exact commands and outcomes are recorded above and in the linked
  quickstart/results.
- Baseline and pre-existing failures (brownfield/repairs): The pre-F-010
  baseline had one intermittent PostgreSQL connection reset among 589
  backend tests; the isolated rerun passed 2/2. The final F-010 full run
  passed 589/589. Unrelated F-009 worktree changes were preserved.
- Regression results: Backend full verification passed; frontend coverage,
  typecheck, lint, build, and dependency audit passed. The demo reached
  confirmed simulated payment. A later, separate basket-count repair passed
  the focused placement suite and successful-checkout E2E test; see the linked
  bug verification report.
- Checks not run, blocked, or failed, and why: Maven Dependency-Check was not
  run because `NVD_API_KEY` was unavailable. Three operations were blocked
  for the unprovisioned authorized role; 23 were not run for missing fixture
  sequences. Inso permanent installation was blocked by available disk
  space. None is represented as passed.

## Decisions and compatibility

<!-- Link decisions in research.md or plan.md: decision, rationale, alternatives
rejected, and who approved it and when (only if approval actually occurred).
For exploration, include measured comparisons, limitations, and the decision
to select an approach, clarify, or stop. -->

- Significant decisions and approved plan deviations: No product behavior or
  API change. Inso uses the collection YAML file as `--workingDir`; the
  directory form failed to load the collection. No unapproved plan deviation
  was introduced.
- Contracts, dependencies, and affected teams: OpenAPI remains unchanged.
  JaCoCo and Vitest V8 reporting are development-only; no team assignment
  beyond pending reviewers was confirmed.
- Breaking changes, migrations, rollout, and rollback: N/A; no application
  schema or runtime contract changed.
- Unresolved risks, temporary exceptions, and follow-up work: Run
  Dependency-Check when an authorized NVD key is available and execute the
  remaining API cases with approved fixtures/roles. The demo remains local
  and unpublished; no reviewer access changes or deployment occurred.

## Review checklist

<!-- Check only verified items. Explain any N/A or exception rather than
checking an inapplicable item. This template does not run or enforce CI gates. -->

- [ ] In-scope behavior and edge cases are covered by the linked evidence.
- [ ] Specifications, plans, tasks, code, and user-facing documentation agree where applicable.
- [x] Actual validation results and checks not run are disclosed.
- [x] Relevant regressions are compared with the baseline.
- [ ] Constitution compliance and any exceptions have been reviewed.
- [ ] Compatibility, migration, and rollback implications have been addressed where applicable.
- [ ] Required reviews and approvals are recorded, not assumed.

## Approval requested

- Decision and exact scope being approved: This report records the original
  authorization gate and subsequent F-010 PR #2 publication/merge. No new
  implementation or external-action approval is requested.
- Artifact/change summary: F-010 coverage, API, security and documentation
  evidence; published PR #2; synthetic demo retained locally.
- Actual review and validation findings: See the verification table and
  linked reports above.
- Remaining risks and exceptions: Dependency-Check is unrun; API cases remain
  blocked/not run; the demo remains local and unpublished.
- What approval authorizes: No new external action. The prior authorization
  covered publication of PR #2 only; reviewer access, video sharing, and
  deployment remain separate actions and were not performed.
