# Implementation Plan: F-010 Delivery Evidence

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Approved-for-planning specification at `specs/010-delivery-evidence/spec.md`.

**Status**: Plan executed; implementation evidence and remaining limitations
are recorded in [tasks.md](./tasks.md) and
[verification-report.md](./verification-report.md).

**Planning approval boundary (historical)**: Task generation followed approval
of this plan, and implementation followed review of tasks and cross-artifact
analysis plus separate approval. PR publication, reviewer access changes, and
video upload remain separately gated.

## Summary

F-010 packages trustworthy delivery evidence for the implemented F-001–F-009
scope: reviewed AI-assisted test work, actual test and coverage results,
evidence-backed security findings, endpoint/method tests with controlled
database checks, accurate README/runbook instructions, and a safe demonstration
handoff. Preserve the existing OpenAPI contract and product behavior.

The implementation used the existing Maven, Vitest, Playwright, PostgreSQL 18
and Podman setup. It added JaCoCo reporting for Java and Vitest's V8 provider
for TypeScript without inventing a threshold, and created a repository-managed
Insomnia collection with a placeholder-only environment. Inso CLI ran against
a disposable PostgreSQL environment. All current OpenAPI operations are
mapped, with passed, blocked and not-run outcomes distinguished.

## Technical Context

**Language/Version**: Java 25.0.5.1, Spring Boot 4.1.3, TypeScript 5.9.3,
Node.js 24.14.1 (project minimum Node.js 22.23.5).

**Primary Dependencies**: Maven Wrapper 3.9.16, JUnit 5, Testcontainers with
PostgreSQL 18, React 19, Vitest 5.1.2, Testing Library, Playwright 1.65.2,
OpenAPI 3.1, Insomnia native v5 collection files, and Inso CLI. The Inso CLI
was not on `PATH` at planning time; implementation verified Inso CLI 13.5.0
from a temporary executable location. A permanent install was blocked by
available disk space. JaCoCo Maven plugin 0.8.16 and `@vitest/coverage-v8`
matching the installed Vitest version are implemented.

**Storage**: No product schema or persistent business data changes. Store
reviewable reports and collection definitions as text artifacts. Run API
write checks only against a disposable PostgreSQL 18 database; keep
generated coverage outputs, temporary test identities, credentials, raw
private responses and demo recordings out of shared artifacts unless
separately approved.

**Testing**: `.\mvnw.cmd -B -ntp clean verify`; Vitest tests and coverage;
Playwright E2E; `inso run collection`; `npm audit`; and the opt-in Maven
Dependency-Check profile when an `NVD_API_KEY` is available. The current
baseline and its one intermittent database-container error are recorded in
[research.md](./research.md). Coverage reporting is now configured; final
measurements and the Dependency-Check limitation are in
[verification-report.md](./verification-report.md).

**Target Platform**: Windows local development with JDK 25, Node/npm,
Podman, and loopback-only services. No production deployment or cloud test
environment is introduced.

**Project Type**: Existing Spring Boot modular monolith, React/Vite SPA, and
version-controlled delivery documentation/test artifacts.

**Performance Goals**: N/A. F-010 adds no runtime performance requirement.

**Constraints**:
- Do not add customer-facing features or change API/business behavior.
- `api/openapi.yaml` remains the API inventory. The planning count was 47
  method/path operations; the implementation recounted 47. Refresh the
  collection and mapping whenever the OpenAPI contract changes.
- Use synthetic identities and non-production data only. Do not store/log
  PAN/CVV, passwords, session/CSRF values, tokens, database passwords or
  private response bodies.
- Do not invent a coverage threshold. Report actual measurements and any
  checks not run.
- Follow `docs/engineering-standards.md` and the runbook's scan guidance.
  The opt-in dependency scan must receive its NVD key only through the
  current shell environment, never a committed file.
- Use the repository PR template if a PR is later authorized. Do not publish
  a PR, grant access, upload a recording or deploy without explicit approval.

**Scale/Scope**: Current API inventory of 47 operations, existing backend and
frontend test suites, and local delivery evidence for F-001–F-009. No new
application domain or database entity.

## Constitution Check

*Gate: pass before Phase 0 research; re-check after Phase 1 design.*

### Pre-research gate

| Principle/check | Result | Evidence / application |
|---|---|---|
| I. Intent before implementation | PASS | Approved-for-planning [spec.md](./spec.md) defines US1–US3, FR-001–FR-009 and SC-001–SC-006. No application changes are authorized at this gate. |
| II. Evidence-based brownfield change | PASS | Existing API contract, engineering standards, runbook, F-009 validation guide and current baselines were inspected; actual results and the backend failure are in [research.md](./research.md). |
| III. Verifiable outcomes | PASS | [contracts/api-operation-coverage.md](./contracts/api-operation-coverage.md) defines traceability from each API method/path to case and result; [quickstart.md](./quickstart.md) separates planned checks from recorded baseline. |
| IV. Bounded exploration | PASS | This is a bounded delivery-evidence plan, not a prototype or production feature. |
| V. Explicit review/scope control | PASS | Plan approval precedes task generation; tasks and analysis plus a separate approval precede implementation. External publication remains gated. |
| VI. Stack and security MUSTs | PASS | Reuses the approved stack, preserves server-side pricing/authorization, adds no business persistence, and forbids secrets or payment data in committed evidence. |

### AI-codegen checklist (engineering standards §10)

| Checklist item | Result | Planned control |
|---|---|---|
| Requirement and acceptance-criterion traceability | PASS | Every report and API case maps to the approved spec and acceptance criteria. |
| OpenAPI-first server/controller work | N/A | No API or controller changes are planned; the existing OpenAPI remains authoritative. |
| Package-by-feature; no cross-module repository/entity access | N/A | No product source module is added. Test tooling and evidence artifacts stay in their existing project boundaries. |
| Explicit DTO boundary; no JPA entities across controllers | PASS | Collection requests/responses use documented API schemas only; database assertions are out-of-band and never expose entities through HTTP. |
| Flyway migration, `ddl-auto`, `open-in-view` | N/A | No schema or runtime persistence change. |
| Money/currency, lazy associations, indexed FKs | N/A | No domain persistence or pricing logic change. Existing server authority remains unchanged. |
| Database constraints enforce invariants | N/A | No schema change. |
| Deny-by-default security and ownership checks | PASS | Security review and endpoint cases verify existing documented behavior; no authorization code is weakened. |
| Password encoding, generic auth errors, throttling | PASS | Use only synthetic local identities; review existing behavior and do not place credentials in the collection or reports. |
| Client cannot supply authoritative price/owner/status/role | PASS | Test inputs follow the OpenAPI contract; assert server-calculated values and owner enforcement. |
| Order/payment state machine and idempotency | PASS | Include covered order/payment/idempotency behavior in the test inventory; never fabricate successful states. |
| Atomic stock and locked balances | N/A | No implementation change; capture relevant existing tests as evidence. |
| PAN/CVV/password/token/secret handling and payment port | PASS | Use mock payment flows only; redact output; do not export secret-bearing environments or raw logs. |
| Problem Details, CORS, actuator/docs exposure | PASS | Review against current engineering standards and contract; no exposure/configuration changes planned. |
| Secrets and dependency provenance | PASS | Keep local credentials out of tracked files; pin any new coverage dependency and record the opt-in scan's actual result or that it was not run. |
| Focused, slice, PostgreSQL and security tests | PASS | Reuse existing tests, add only evidence-needed coverage, and use PostgreSQL 18; no H2 or production data. |
| Clock, money types, comments and suppressions | N/A | No domain implementation or clock/money behavior change. |
| Actual commands/results recorded | PASS | [research.md](./research.md) records exact baseline commands, results, failure, isolated rerun, and checks not run. |

### Phase 1 design re-check

| Gate | Result | Planned control |
|---|---|---|
| Scope and compatibility | PASS | No product API/schema change; collection inventory derives from `api/openapi.yaml`; documented behavior remains the oracle. |
| Coverage measurements | PASS | Add Java and TypeScript coverage reporting without thresholds; exclude generated reports from commits and distinguish partial results when tests fail. |
| API/database evidence | PASS | Execute only in the run-owned PostgreSQL 18 environment, verify writes, and report unavailable roles/prerequisites as blocked or not run. |
| Security/privacy | PASS | Findings include severity, evidence, disposition and verification state; redact reports and recordings before sharing. |
| Handoff and authorization | PASS | Prepare local handoff materials only; PR publication, manager/reviewer access and video upload require separate approval. |

**Gate result at planning time**: PASS for planning and design. Since then,
implementation and the scoped review have completed; actual evidence and
limitations are recorded in [tasks.md](./tasks.md) and
[verification-report.md](./verification-report.md).

## Design and Architecture

### Evidence flow

1. Reconcile all proposed work with FR/SC IDs and the current OpenAPI inventory.
2. Run the existing tests and new coverage commands; record exact commands,
   result counts, coverage reports and failures. Do not describe a failed
   suite as green.
3. Use a human-reviewed AI test suggestion log. Keep accepted, changed and
   rejected suggestions distinct; do not weaken existing assertions to make
   generated tests pass.
4. Run the endpoint collection against the local isolated environment. Each
   write case includes a controlled input and a database-effect check; cases
   requiring unavailable roles or prerequisites remain explicitly blocked.
5. Review security evidence against the existing OWASP/API and engineering
   standards. Record findings with severity, affected area, evidence,
   disposition and remediation verification; do not claim a clean review
   without results.
6. Reconcile README/runbook instructions against commands actually run.
   Prepare a local review handoff and a controlled demo; do not publish or
   upload without the relevant approval.

### Coverage and API testing

- Add JaCoCo reporting to the Maven build and Vitest V8 coverage reporting
  using a version aligned with Vitest 5.1.2. Report each tool's native
  measurements (Java instructions, branches, lines and methods; frontend
  statements, branches, lines and functions); set no threshold. If Maven
  stops before its report phase because a test fails, run the report goal
  separately against available execution data and label it partial.
- Use a repository-managed Insomnia native v5 collection/environment and
  Inso CLI for local collection execution. Keep only placeholder base URLs
  and variable names in tracked files; use private local values for any
  credentials. The exact collection inventory and evidence fields are
  defined in [contracts/api-operation-coverage.md](./contracts/api-operation-coverage.md).
- Reuse the existing F-009 run-owned Podman/PostgreSQL 18 harness for local
  API testing if its start/stop lifecycle meets the collection workflow.
  Verify an approved database-inspection method during implementation; never
  mutate the developer's shared database.
- Store concise sanitized result summaries in the feature evidence. Do not
  commit raw logs, coverage HTML, database dumps, secrets, or personal data.

### Planned structure

```text
specs/010-delivery-evidence/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── api-operation-coverage.md
├── verification-report.md          # produced during implementation
├── ai-test-review.md               # produced during implementation
├── endpoint-results.md             # produced during implementation
├── security-review.md              # produced during implementation
└── tasks.md                         # created only after plan approval

api/
├── openapi.yaml                     # unchanged inventory source
└── insomnia/
    └── .insomnia/                   # planned collection and placeholder environment

backend/
├── pom.xml                          # planned JaCoCo reporting configuration
└── target/site/jacoco/              # generated, not committed

frontend/
├── package.json / package-lock.json # planned coverage script/provider
├── vitest.config.ts                 # planned V8 coverage configuration
└── coverage/                        # generated, not committed

README.md                            # update delivery/evidence entry points
docs/
└── runbook.md                       # update accurate local verification steps
```

**Structure Decision**: Keep product source boundaries unchanged. Put the
endpoint collection beside the existing API contract, F-010 reports and
traceability in `specs/010-delivery-evidence/`, coverage tooling in the
existing Maven/Vitest projects, and verified user instructions in the
existing README/runbook.

## Complexity Tracking

No constitution violations or additional application architecture are
proposed. The two coverage providers add only the reporting needed for the
approved success criterion; no threshold or CI workflow is added.
