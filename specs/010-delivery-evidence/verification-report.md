# F-010 Delivery Verification Report

**Delivery status**: See [T013: F-010 pull request](./tasks.md#phase-7-convergence).
The results below are from the December 10 verification run, not a test of a
later branch, except the API supplement dated 2026-12-11 (see
[endpoint results](./endpoint-results.md)).

**Date**: 2026-12-10 (API supplement: 2026-12-11)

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
| API operation execution | Initial Inso CLI 13.5.0 run plus supplemental PowerShell HTTP run against the run-owned PostgreSQL 18/backend environment | 47/47 operations represented; 44 operation-level passes and 3 privileged operations blocked. The 23 supplemental operations were not run through Inso. See [endpoint results](./endpoint-results.md). |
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
collection/schema validation. Its successful initial command used a
`--workingDir` path directly to
`api/insomnia/.insomnia/bookworm-api.yaml`; the directory form did not load
the data source. That run passed 21 operation cases. A supplemental PowerShell
HTTP run exercised the other 23 non-privileged operation IDs and received all
expected HTTP statuses. Inso was unavailable for this supplemental run, so
the collection's after-response scripts were not executed for those requests.

The supplemental flow used synthetic member, address, catalogue, coupon,
gift-points, order, and return state. API read-backs checked the intermediate
member/cart states and the completed order/cancellation/return/logout flow.
A read-only database audit confirmed terminal persisted state: two orders
(one cancelled, one delivered), two captured payments, one cancellation, one
return request and shipment, one five-star review, two addresses with one
default and the updated address, no remaining wishlist/follow rows, and no
selected coupon, points, or cart lines. A targeted fresh run then reran the
six cart mutation operation IDs and took an immediate read-only SQL snapshot
after each response. This verifies the intermediate quantity, coupon, and
points states, including that selecting/clearing points does not debit the
available balance. Other supplemental writes still lack an immediate
per-write SQL snapshot; see [endpoint results](./endpoint-results.md).

Three privileged shipment/return operations were blocked because no
authorized `ADMIN`/`shipping:manage` identity was provisioned. Overall
operation-level outcomes are 44 passed (21 Inso plus 23 supplemental direct
HTTP), 3 blocked, and 0 not run. The Insomnia runner itself remains at 21
passed, 3 blocked, and 23 not run. Outcomes and reasons are recorded in
[api-operation-coverage.md](./contracts/api-operation-coverage.md) and
[endpoint-results.md](./endpoint-results.md).

After cleanup, the local collection validation still matched all 47
method/path pairs to the OpenAPI inventory and found 47 unique Insomnia
request IDs.

The initial Inso environment was stopped; its stop script reported backend
PID 29104 stopped and the container removed, with no listener, matching
container, or run state file.

The supplemental environment was also stopped; the stop script reported
backend PID 9924 stopped and the run-owned container removed. Verification
found `state_file_exists=False`, `port_8080_listeners=0`, and
`run_container_exists=False`. Its separate startup shell exited 1 when a
trailing `/api/v1/health` probe could no longer connect after cleanup; this
occurred after the API run and database audit had completed.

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
- API operations: 3 privileged cases blocked; 44 operation-level passes,
  including 23 supplemental direct-HTTP checks. The supplemental calls were
  not run through Inso; see [endpoint results](./endpoint-results.md) for the
  distinction and database-evidence limitation.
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
  After a further separate authorization,
  [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6) was opened
  against `main` with the 2026-12-11 supplemental API evidence and merged by
  @rav17 on 2026-12-11 as `41d7e6f`.
  Reviewer access was not changed, the video was not uploaded, and no
  deployment occurred.

Post-merge record (2026-12-11): GitHub confirms PR #6 was merged to `main` by
@rav17 as merge commit `41d7e6fa9e035da28da8df32b69767599f1e7711`. The
submitted PR body below is retained as it appeared at publication time.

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

## Pull request body (PR #6; supersedes the 2026-12-10 local draft)

This is the body submitted for [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6), reconciled with `main` after
PRs #2–#5 merged. The historical 2026-12-10 local draft it supersedes is
retained in Git history; the original F-010 delivery was published as [PR #2](https://github.com/rav17/bookworm-bookstore/pull/2).

The submitted body preserves the repository template headings, comments,
checklist items, and order. The repository has no confirmed reviewer names or
related issue, so those remain pending/N/A rather than invented.

## Summary and scope

<!-- Describe the outcome, why it is needed, and what is deliberately excluded. -->

- Work type: Brownfield delivery evidence <!-- Greenfield / brownfield / refactoring / exploratory / bug / hotfix / documentation -->
- Related issue or work item: N/A; no linked issue was provided. <!-- Link if one exists; otherwise N/A. -->
- Specification owner: Project owner; name not recorded in repository artifacts. <!-- Confirmed person or role; do not invent an assignment. -->
- Required reviewers: Pending; no reviewers were confirmed. <!-- Confirmed people or roles for affected boundaries, or pending. -->

## Source artifacts

<!-- Replace with repository-relative links. Use N/A with a reason where a
workflow does not require an artifact; do not create a feature spec for a repair
or documentation-only change merely to fill this template. -->

- Specification: [F-010 spec](specs/010-delivery-evidence/spec.md)
- Plan and research: [plan](specs/010-delivery-evidence/plan.md), [research](specs/010-delivery-evidence/research.md)
- Tasks: [tasks and verification table](specs/010-delivery-evidence/tasks.md)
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
| SC-001: All documented API operations are represented and outcomes recorded. | T006-T008 | Recounted `api/openapi.yaml`; validated the 47-case Insomnia collection, ran its eligible initial cases, and exercised the remaining eligible operations directly against the isolated API. | 47/47 mapped; 44 operation-level passes, 3 privileged cases blocked, and 0 operation-level not-run. Inso executed 21 passes; 23 supplemental calls used PowerShell. [Mapping](./contracts/api-operation-coverage.md), [results](./endpoint-results.md). |
| SC-002: Executed persistent API writes have their effects checked in controlled data. | T008 | Initial read-only row-count checks, supplemental API read-backs, terminal-state SQL audit, and a targeted fresh run with immediate read-only SQL snapshots after six cart writes. | Registration/address effects and terminal order, payment, cancellation, return, review, address, wishlist/follow, and cart states were verified. Immediate SQL snapshots confirmed each of the six cart mutation effects, including unchanged points balance. Other supplemental writes still have terminal-state SQL evidence and API read-backs rather than per-write snapshots; see [results](./endpoint-results.md). |
| SC-003: Exact test counts, coverage, and unavailable checks are reported without a new threshold. | T001-T004 | `.\mvnw.cmd -B -ntp clean verify`; `npm run test:coverage`; frontend typecheck, lint, build and audit. | Backend 589 passed, no failures/errors/skips; frontend 85 tests/15 files passed. Native coverage and command outcomes are in this report and [quickstart](./quickstart.md). |
| SC-004: AI-assisted tests have human dispositions and security findings have explicit status. | T003, T005 | Reviewed AI suggestions; ran redacted Gitleaks scans and npm audit; checked `NVD_API_KEY` availability. | Human decisions recorded; five scanner false positives reviewed per scan; npm audit 0; Dependency-Check not run. [AI review](./ai-test-review.md), [security review](./security-review.md). |
| SC-005: README/runbook instructions are exercised or labelled unverified. | T009 | Compared documented commands with the backend, frontend and Inso runs; reviewed the run-owned environment cleanup. | Added commands and observed results match; temporary Inso install limitation and unrun Dependency-Check are explicit. [README](../../README.md), [runbook](../../docs/runbook.md). |
| SC-006: Handoff links reports, API materials, security review, documentation, PR and demo or states blockers. | T009-T013 | Reviewed report links, the PR #2 and PR #6 bodies and changed files, video/script paths, and authorization status. | [PR #2](https://github.com/rav17/bookworm-bookstore/pull/2) was published and merged; its body links the API contract, collection, and dated verification evidence. [PR #6](https://github.com/rav17/bookworm-bookstore/pull/6) publishes the 2026-12-11 supplemental API evidence. The video and script remain local; reviewer access was not changed, no upload or deployment occurred. |
| Preserved behavior: API contract, authorization/ownership, CSRF, pricing, idempotency, mock payment and existing journeys remain unchanged. | T003-T008 | Full backend/frontend checks; Inso and supplemental API responses; scripted UI journey against the isolated environment. | F-010 changed test/coverage tooling and evidence, not product API/runtime behavior. The historical basket-count observation above was later addressed in a separate fix; its focused component and checkout E2E verification passed (see linked bug report). |
| Edge case: missing roles or fixtures are not reported as passed. | T008 | Compared each operation's prerequisites with the isolated run and recorded outcomes. | Three privileged cases are blocked. The other 44 operations have pass evidence; 23 of those were supplemental direct-HTTP calls, not Inso collection runs. |
| Edge case: secrets/private data are absent from reports and recording. | T005, T010 | Reviewed redacted Gitleaks findings and sampled demo frames/script; used only synthetic values. | No live secret or real personal/payment data identified. Gitleaks heuristic false positives are disclosed. |
| Edge case: PR publication requires authorization; access changes and video upload remain separately gated. | T010-T013 | Confirm the owner authorized each publication before opening the PR; distinguish it from reviewer access, video upload and deployment. | PR #2 was published after separate authorization and later merged. PR #6 was opened after a further separate authorization and is open. No reviewer invitation/access change, video upload, or deployment occurred. |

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
  run because `NVD_API_KEY` was unavailable. Three privileged operations
  remain blocked. The Inso runner did not execute 23 cases; those 23
  non-privileged operation IDs were exercised separately with direct
  PowerShell HTTP calls and passed. Inso permanent installation was blocked
  by available disk space. None is represented as an Inso pass.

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
  schema or runtime contract changed. <!-- N/A with reason if not applicable. -->
- Unresolved risks, temporary exceptions, and follow-up work: Run
  Dependency-Check when an authorized NVD key is available; execute the
  three privileged API operations only with an approved test role. Some
  supplemental writes have terminal-state SQL evidence and API read-backs
  rather than per-write SQL snapshots. Required reviewers remain
  unconfirmed. The demo remains local and unpublished; no reviewer access
  changes or deployment occurred.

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

- Decision and exact scope being approved: Review the F-010 supplemental API
  evidence in PR #6 (the 2026-12-11 direct-HTTP run and targeted per-write
  SQL snapshots). The original F-010 delivery was published and merged as
  PR #2. PR #6 publication is authorized; merge remains subject to the
  required reviews. No approval is requested for access changes, video
  upload, or deployment.
- Artifact/change summary: Updated F-010 API coverage, endpoint results,
  quickstart, Insomnia collection notes, tasks, and this report; synthetic
  demo retained locally.
- Actual review and validation findings: See the verification table and
  linked reports above.
- Remaining risks and exceptions: Dependency-Check is unrun; three privileged
  API operations remain blocked; 23 operations passed by direct HTTP rather
  than Inso; other supplemental writes lack per-write SQL snapshots; the demo
  remains local and unpublished.
- What approval authorizes: Review and comment on PR #6. Merge only after
  required reviews; reviewer-access changes, video sharing, and deployment
  require separate authorization. <!-- Merge only, further implementation, etc. Deployment requires separate authorization. -->
