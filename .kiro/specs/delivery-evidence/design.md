# Design Document

## Overview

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

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-10 | **Spec**: [spec.md](requirements.md)

**Input**: Approved-for-planning specification at `specs/010-delivery-evidence/spec.md`.

**Status**: Plan executed; implementation evidence and remaining limitations
are recorded in [tasks.md](tasks.md) and
[verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).

**Planning approval boundary (historical)**: Task generation followed approval
of this plan, and implementation followed review of tasks and cross-artifact
analysis plus separate approval. PR publication, reviewer access changes, and
video upload remain separately gated.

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
[research.md](#research). Coverage reporting is now configured; final
measurements and the Dependency-Check limitation are in
[verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).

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
| I. Intent before implementation | PASS | Approved-for-planning [spec.md](requirements.md) defines US1–US3, FR-001–FR-009 and SC-001–SC-006. No application changes are authorized at this gate. |
| II. Evidence-based brownfield change | PASS | Existing API contract, engineering standards, runbook, F-009 validation guide and current baselines were inspected; actual results and the backend failure are in [research.md](#research). |
| III. Verifiable outcomes | PASS | [contracts/api-operation-coverage.md](#interfaces) defines traceability from each API method/path to case and result; [quickstart.md](#testing-strategy) separates planned checks from recorded baseline. |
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
| Actual commands/results recorded | PASS | [research.md](#research) records exact baseline commands, results, failure, isolated rerun, and checks not run. |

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
limitations are recorded in [tasks.md](tasks.md) and
[verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).

## Complexity Tracking

No constitution violations or additional application architecture are
proposed. The two coverage providers add only the reporting needed for the
approved success criterion; no threshold or CI workflow is added.

## Research

### F-010 Delivery Evidence: Research and Baseline

**Status**: Historical planning and pre-implementation baseline, 2026-12-10.
Subsequent implementation, endpoint, and security results are recorded in
[verification-report.md](../../../specs/010-delivery-evidence/verification-report.md),
[endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md), and
[security-review.md](../../../specs/010-delivery-evidence/security-review.md). The baseline below remains
unchanged as the comparison point.

#### Decisions

##### 1. Produce real coverage measurements without setting a threshold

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

##### 2. Use Insomnia-native local collection files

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
[quickstart.md](#testing-strategy) for the observed command and limitation.

##### 3. Reuse the isolated PostgreSQL test environment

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

#### Current repository inventory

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

#### Baseline checks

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

#### Known gaps and controls

- The pre-implementation full backend run had a Testcontainers/PostgreSQL
  connection reset, while the isolated rerun passed. The later F-010 full
  suite result and any final verification retries are recorded in
  [verification-report.md](../../../specs/010-delivery-evidence/verification-report.md); do not attribute the
  baseline failure's root cause without additional evidence.
- Coverage could not be reported at baseline. F-010 added measurement tooling
  without a threshold; actual measurements are in
  [verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).
- API write effects must be checked only in disposable PostgreSQL 18 data.
- Administrative operations or other operations requiring unavailable roles
  must be marked blocked/not run; do not fabricate credentials or grant
  production access.
- At planning time, the security review, AI-test review log, endpoint
  execution, README/runbook reconciliation, and demonstration were future
  work. Their implementation results and remaining gaps are recorded in the
  linked F-010 reports.

## Data Models

### F-010 Delivery Evidence Data Model

This feature creates evidence artifacts, not product tables or a new database
schema. Existing business data remains owned by the backend and is exercised
only in an isolated PostgreSQL 18 environment.

#### Evidence records

| Record | Fields | Relationships and validation |
|---|---|---|
| Endpoint coverage case | Stable case key (`method + path`), optional `operationId`, role/preconditions, controlled input, expected status/schema, expected persistent effect, execution state and evidence reference. | One case maps to one operation in the current `api/openapi.yaml`; every operation is represented. Recount and compare the inventory when implementation starts. |
| Verification run | Exact command or review activity, date/runtime context, pass/fail/skip/blocked/not-run result, counts, coverage measurements if produced, sanitized evidence location. | Multiple runs can verify one acceptance criterion. A failed or partial run cannot be reported as a successful full verification. |
| AI test review | Prompt intent, generated suggestion/reference, human decision (accepted/changed/rejected), rationale, resulting test change and reviewer confirmation. | Every AI-assisted test change is traceable to a requirement and a human review decision. Keep generated text and test data free of secrets/private data. |
| Security finding | Finding ID, severity, affected area, evidence, disposition, remediation owner/status and verification result; release-blocking flag where applicable. | A disposition is explicit; unresolved findings remain visible. Evidence is sanitized and does not reproduce secrets or private user data. |
| Delivery evidence bundle | Links to verification, API collection/results, security review, updated documentation, PR state/reference and demonstration location/status. | Each required item is linked or explicitly identified as blocked by authorization/prerequisite. External publication/upload is not implied by a local reference. |

#### State and data handling

```text
Endpoint case: planned -> passed | failed | blocked | not-run
Finding: open -> disposition-recorded -> remediation-verified
AI suggestion: drafted -> accepted | changed | rejected
Delivery item: planned -> locally-prepared -> shared (only after approval)
```

- Store reviewable text reports and placeholder collection settings in the
  repository. Keep generated coverage output under ignored build/report
  directories.
- Use generated synthetic identities and disposable data. Do not retain a
  database dump or raw response body as evidence.
- Never store PAN/CVV, passwords, session/CSRF values, tokens, real personal
  data or database credentials in the collection, reports, logs or recording.
- A missing role, unavailable prerequisite or unrun check is a status, not a
  pass. Distinguish blocked from not-run and state the reason.
- There are no new product persistence entities, migrations or API response
  models in this feature.

## Interfaces

### specs/010-delivery-evidence/contracts/api-operation-coverage.md

#### API Operation Coverage Contract

##### Source of truth

The [OpenAPI contract](../../../api/openapi.yaml) defines each operation's parameters, security requirements and responses. To browse it in Swagger UI, start the backend with the `local` profile as described in the [runbook](../../../docs/runbook.md) and open `http://localhost:8080/docs/index.html`. No running service is needed to review the contract or the recorded evidence.

Use the `operationId` to trace a contract entry to its Insomnia request below, then check the [execution results](../../../specs/010-delivery-evidence/endpoint-results.md) for what actually happened. For example, `registerMember` (`POST /api/v1/members`) expects HTTP 201; the recorded run also checked the synthetic member count went from 0 to 1. `payForOrder` has a collection case too, but the Inso run did not exercise its order fixture; it passed only in the supplemental direct-HTTP run. **47 mapped operations does not mean 47 passed tests.** Refresh the mapping when the contract changes.

##### Current operation mapping

The repository-local Insomnia v5 collection is [`api/insomnia/.insomnia/bookworm-api.yaml`](../../../api/insomnia/.insomnia/bookworm-api.yaml). Each named request includes the `operationId` (when defined), prerequisites, expected success status and top-level JSON shape, and expected persistent effect. Every response script asserts the documented success status and top-level JSON shape/required object properties when present.

| Method | OpenAPI path | operationId | Collection request | Preconditions | Expected success | Expected persistent effect | Outcome |
|---|---|---|---|---|---|---|---|
| GET | /api/v1/health | getHealth | GET /api/v1/health [getHealth] | Anonymous or guest-session access. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/orders/{orderId}/payments | payForOrder | POST /api/v1/orders/{orderId}/payments [payForOrder] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | Expected write: Pay for or complete the authenticated member's pending order. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/csrf | getCsrfToken | GET /api/v1/csrf [getCsrfToken] | Anonymous or guest-session access. | HTTP 204; No JSON body | No persistent database mutation is expected; this response may set the local CSRF cookie.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/members | registerMember | POST /api/v1/members [registerMember] | Anonymous or guest-session access. | HTTP 201; object | Expected write: Register a customer account. Confirm the corresponding persisted change with a read-only query against the run-owned database. | passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/auth/session | createSession | POST /api/v1/auth/session [createSession] | Anonymous or guest-session access. | HTTP 200; object | No business-database mutation is expected; verify the servlet-container session with an authenticated follow-up request.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/auth/logout | logout | POST /api/v1/auth/logout [logout] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 204; No JSON body | No business-database mutation is expected; verify session invalidation with a subsequent anonymous request.| manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me | getCurrentMember | GET /api/v1/members/me [getCurrentMember] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me/recommendations | listMemberRecommendations | GET /api/v1/members/me/recommendations [listMemberRecommendations] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me/wishlist | listMemberWishlist | GET /api/v1/members/me/wishlist [listMemberWishlist] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/members/me/wishlist/{bookId} | addBookToWishlist | PUT /api/v1/members/me/wishlist/{bookId} [addBookToWishlist] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 204; No JSON body | Expected write: Add a book to the signed-in member's wishlist. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/members/me/wishlist/{bookId} | removeBookFromWishlist | DELETE /api/v1/members/me/wishlist/{bookId} [removeBookFromWishlist] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 204; No JSON body | Expected write: Remove a book from the signed-in member's wishlist. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me/writers | listFollowedWriters | GET /api/v1/members/me/writers [listFollowedWriters] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/members/me/writers/{writerId} | followWriter | PUT /api/v1/members/me/writers/{writerId} [followWriter] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: writerId. | HTTP 204; No JSON body | Expected write: Follow a writer for the signed-in member. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/members/me/writers/{writerId} | unfollowWriter | DELETE /api/v1/members/me/writers/{writerId} [unfollowWriter] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: writerId. | HTTP 204; No JSON body | Expected write: Remove a writer from the signed-in member's followed list. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me/addresses | listMemberAddresses | GET /api/v1/members/me/addresses [listMemberAddresses] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; array | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/members/me/addresses | createMemberAddress | POST /api/v1/members/me/addresses [createMemberAddress] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 201; object | Expected write: Add a delivery address for the authenticated member. Confirm the corresponding persisted change with a read-only query against the run-owned database. | passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/members/me/addresses/{addressId} | getMemberAddress | GET /api/v1/members/me/addresses/{addressId} [getMemberAddress] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: addressId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PATCH | /api/v1/members/me/addresses/{addressId} | updateMemberAddress | PATCH /api/v1/members/me/addresses/{addressId} [updateMemberAddress] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: addressId. | HTTP 200; object | Expected write: Update an address owned by the authenticated member. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/members/me/addresses/{addressId} | deleteMemberAddress | DELETE /api/v1/members/me/addresses/{addressId} [deleteMemberAddress] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: addressId. | HTTP 204; No JSON body | Expected write: Delete an address owned by the authenticated member. Confirm the corresponding persisted change with a read-only query against the run-owned database. | passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/members/me/addresses/{addressId}/default | setDefaultMemberAddress | PUT /api/v1/members/me/addresses/{addressId}/default [setDefaultMemberAddress] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: addressId. | HTTP 200; object | Expected write: Make an owned address the member's default. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/categories | listCategories | GET /api/v1/categories [listCategories] | Anonymous or guest-session access. | HTTP 200; array | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/publishers | listPublishers | GET /api/v1/publishers [listPublishers] | Anonymous or guest-session access. | HTTP 200; array | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/books | searchBooks | GET /api/v1/books [searchBooks] | Anonymous or authenticated optional-session access. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/books/{bookId} | getBook | GET /api/v1/books/{bookId} [getBook] | Anonymous or authenticated optional-session access. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/books/{bookId}/reviews | listBookReviews | GET /api/v1/books/{bookId}/reviews [listBookReviews] | Anonymous or authenticated optional-session access. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/books/{bookId}/reviews | submitBookReview | POST /api/v1/books/{bookId}/reviews [submitBookReview] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 201; object | Expected write: Submit the member's one current review for a purchased book. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/books/{bookId}/related | listRelatedBooks | GET /api/v1/books/{bookId}/related [listRelatedBooks] | Anonymous or authenticated optional-session access. Replace path placeholders with run-owned fixture identifiers: bookId. | HTTP 200; array | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/home | getCatalogueHome | GET /api/v1/home [getCatalogueHome] | Anonymous or authenticated optional-session access. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/cart | getCart | GET /api/v1/cart [getCart] | Anonymous or guest-session access. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/cart/items/{bookFormatId} | setCartItemQuantity | PUT /api/v1/cart/items/{bookFormatId} [setCartItemQuantity] | Anonymous or guest-session access. Replace path placeholders with run-owned fixture identifiers: bookFormatId. | HTTP 200; object | Expected write: Set the desired quantity of one format in the current cart. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/cart/items/{bookFormatId} | removeCartItem | DELETE /api/v1/cart/items/{bookFormatId} [removeCartItem] | Anonymous or guest-session access. Replace path placeholders with run-owned fixture identifiers: bookFormatId. | HTTP 200; object | Expected write: Remove one format from the current cart. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/cart/coupon | setCartCoupon | PUT /api/v1/cart/coupon [setCartCoupon] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | Expected write: Preview one eligible coupon on the current member cart. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/cart/coupon | clearCartCoupon | DELETE /api/v1/cart/coupon [clearCartCoupon] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | Expected write: Clear the coupon selection from the current member cart. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| PUT | /api/v1/cart/points | setCartPoints | PUT /api/v1/cart/points [setCartPoints] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | Expected write: Preview a whole number of the current member's own gift points. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| DELETE | /api/v1/cart/points | clearCartPoints | DELETE /api/v1/cart/points [clearCartPoints] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | Expected write: Clear the gift-points selection from the current member cart. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/checkout/quote | getCheckoutQuote | GET /api/v1/checkout/quote [getCheckoutQuote] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/orders | placeOrder | POST /api/v1/orders [placeOrder] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 201; object | Expected write: Place the currently reviewed checkout. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/orders | listOrders | GET /api/v1/orders [listOrders] | Authenticated member session; provide an isolated run-owned member identity. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| passed; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/orders/{orderId}/cancellation | cancelOrder | POST /api/v1/orders/{orderId}/cancellation [cancelOrder] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | Expected write: Cancel an eligible confirmed order. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/orders/{orderId}/cancellation | getOrderCancellation | GET /api/v1/orders/{orderId}/cancellation [getOrderCancellation] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/orders/{orderId}/returns | requestOrderReturn | POST /api/v1/orders/{orderId}/returns [requestOrderReturn] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 201; object | Expected write: Request a return for eligible physical quantities. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| GET | /api/v1/orders/{orderId}/returns | listOrderReturns | GET /api/v1/orders/{orderId}/returns [listOrderReturns] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/operations/orders/{orderId}/shipment-events | recordShipmentProgress | POST /api/v1/operations/orders/{orderId}/shipment-events [recordShipmentProgress] | Trusted operations authority and the referenced run-owned order/return fixture. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | Expected write: Record trusted manual outbound shipment progress. Confirm the corresponding persisted change with a read-only query against the run-owned database. | blocked; required operations role was not provisioned |
| POST | /api/v1/operations/returns/{returnId}/shipment-events | recordReturnShipmentProgress | POST /api/v1/operations/returns/{returnId}/shipment-events [recordReturnShipmentProgress] | Trusted operations authority and the referenced run-owned order/return fixture. Replace path placeholders with run-owned fixture identifiers: returnId. | HTTP 200; object | Expected write: Record trusted manual return-shipment progress. Confirm the corresponding persisted change with a read-only query against the run-owned database. | blocked; required operations role was not provisioned |
| POST | /api/v1/operations/returns/{returnId}/decision | decideReturnAcceptance | POST /api/v1/operations/returns/{returnId}/decision [decideReturnAcceptance] | Trusted operations authority and the referenced run-owned order/return fixture. Replace path placeholders with run-owned fixture identifiers: returnId. | HTTP 200; object | Expected write: Accept or reject goods received for a return. Confirm the corresponding persisted change with a read-only query against the run-owned database. | blocked; required operations role was not provisioned |
| GET | /api/v1/orders/{orderId} | getOrder | GET /api/v1/orders/{orderId} [getOrder] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | No persistent database mutation is expected; confirm no state change for this read.| manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |
| POST | /api/v1/orders/{orderId}/buy-again | buyAgain | POST /api/v1/orders/{orderId}/buy-again [buyAgain] | Authenticated member session; provide an isolated run-owned member identity. Replace path placeholders with run-owned fixture identifiers: orderId. | HTTP 200; object | Expected write: Add a confirmed order's formats to the current basket atomically. Confirm the corresponding persisted change with a read-only query against the run-owned database. | manual API passed; Inso case not run; see [endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) |

##### Required case shape

Every operation case must retain these attributes in the collection and/or this mapping:

- HTTP method/path and `operationId` when defined.
- Required member/operations authority, session and CSRF state, fixture IDs, and ordering dependencies.
- Synthetic request values conforming to OpenAPI schemas; no real credentials or personal data.
- Expected status and response shape derived from OpenAPI.
- For writes, the anticipated state change and a read-only database check against the isolated run; for reads, no persistent mutation.
- A recorded `passed`, `failed`, `blocked`, or `not-run` outcome with reason/evidence. Pending cases are explicitly `not-run`, never implicitly passed.

##### Coverage and safety rules

1. Coverage is `represented current operations / current OpenAPI operations`; the representation target is 100%. Execution may remain blocked if required roles, fixture data, or session prerequisites are unavailable.
2. Every executed write must have its specified persistent effect checked using a read-only query against the run-owned PostgreSQL database.
3. Do not rely on guessed IDs, undocumented behavior, implicit admin access, or mocked success responses.
4. Group/order requests by prerequisites; runtime session and CSRF values remain local to the test environment. The tracked `Local` environment contains only placeholders.
5. Record sanitized outcomes; do not retain raw bodies, credentials, cookies, tokens, payment data, or personal data.
6. Update this mapping and affected request cases together for any contract change.

## Testing Strategy

### F-010 Delivery Evidence: Validation Quickstart

This guide records the verified F-010 commands and the remaining limitations.
The original pre-implementation baseline, including one intermittent backend
database-container error, is preserved in [research.md](#research).

#### Prerequisites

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

#### Automated verification (verified)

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

#### API collection and persistent effects (verified)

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
[endpoint-results.md](../../../specs/010-delivery-evidence/endpoint-results.md) for the evidence boundary and
the separate Inso/manual outcome totals. The targeted reruns do not change the
unique-operation coverage totals. See also
[api-operation-coverage.md](#interfaces).

Perform any read-only database-effect queries inside the `try` block while
that run's container is available. The `finally` block stops the run-owned
environment if Inso returns an error or the command is interrupted. Verify
the container/state file are removed after the run. Consult
[api-operation-coverage.md](#interfaces) for case
fields and outcome rules.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action stop
```

Do not store actual passwords or tokens in the tracked environment. Cases
requiring unavailable roles or prerequisites are marked blocked/not-run with
the reason; they are not reported as passed.

#### Security and privacy checks (verified with limitations)

- Review findings against `docs/engineering-standards.md` and the existing
  runbook security section. The scoped review is in
  [security-review.md](../../../specs/010-delivery-evidence/security-review.md).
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
  local; see [verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).

#### Handoff rules

README/runbook commands and observed results are recorded in the root
documentation. The template-based PR #6 body is included in
[verification-report.md](../../../specs/010-delivery-evidence/verification-report.md). The [T013 delivery record](tasks.md#phase-7-convergence)
tracks the published pull requests. Reviewer-access changes, video upload, and deployment remain gated
on separate explicit approval.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: F-010 Delivery Evidence

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-10
**Feature**: [spec.md](requirements.md)

##### Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

##### Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic (no implementation details)
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

##### Notes

- Checklist status reflects requirements-quality review only; it does not mean
  the specification has been approved or the feature implemented.
- Pull-request publication, reviewer access, and video sharing remain subject
  to separate explicit authorization.

## Unmapped Content

### Design and Architecture

#### Evidence flow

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

#### Coverage and API testing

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
  defined in [contracts/api-operation-coverage.md](#interfaces).
- Reuse the existing F-009 run-owned Podman/PostgreSQL 18 harness for local
  API testing if its start/stop lifecycle meets the collection workflow.
  Verify an approved database-inspection method during implementation; never
  mutate the developer's shared database.
- Store concise sanitized result summaries in the feature evidence. Do not
  commit raw logs, coverage HTML, database dumps, secrets, or personal data.

#### Planned structure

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
