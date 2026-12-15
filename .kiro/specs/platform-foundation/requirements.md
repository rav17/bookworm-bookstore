# Requirements Document

## Introduction

Migrated from `specs/001-platform-foundation/spec.md`. Feature title: Platform Foundation (F-001).

**Delivery Branch**: `main` in [rav17/bookworm-bookstore](https://github.com/rav17/bookworm-bookstore) (public, verified 2026-12-03); feature directory is `specs/001-platform-foundation`

**Created**: 2026-11-28

**Status**: Approved 2026-11-28 by the workspace user (as written); specification owner and required reviewer confirmed 2026-12-03

**Amendments**: 2026-12-01, approved by the workspace user at the US4 gate: FR-011 is scoped to error responses the application produces, with Tomcat's own pre-application 400 recorded as an accepted exception (spike S-9). SC-004 was aligned with the amended FR-011 as a consequential edit, kept on 2026-12-01 after the workspace user left the choice to the recommendation ("do what you feel is best and recommended").

**Specification owner**: Ravindra (confirmed by the workspace user on 2026-12-03)

**Required reviewers**: Architect (confirmed by the workspace user on 2026-12-03; manager access to the final pull request remains required by the brief)

**Input**: User description: "F-001 Platform foundation — a runnable, secured, documented, contract-first backend service skeleton for the Book Worm e-bookstore, on which every later feature (member, catalog, cart, order, payment, shipping) can be built, tested and demonstrated. Source: `docs/solution-plan.md` §7 (F-001) and requirements DEL-02, DEL-03, DEL-04, DEL-06."

The "users" of this feature are the people who build, review and run the Book Worm service. Shoppers see nothing new yet; they benefit later because every feature inherits the guarantees defined here.

### Assumptions

- **Scope boundary**: This feature delivers no shopper-visible function. Registration/login, catalog, cart, order, payment, shipping and the UI are later features (F-002 … F-009). Cloud deployment and a CI pipeline are out of scope; the initial public repository publication is authorized separately above.
- **Version-control status**: FR-009's version-control requirement passed on 2026-12-03. T101 verified the contract in initial commit `913ee814a7ea0f7f178d5c8bcfd878f1a5f4fc45` on local and remote `main` in public `rav17/bookworm-bookstore`. Publication does not imply final reviewer acceptance.
- **Data model**: The business data model (DEL-01) is a manual deliverable owned by the user (brief slide 11) and is out of scope; F-001 ships only an empty schema baseline.
- **Stack**: Technology choices are fixed by the brief and approved decisions D-1…D-9, recorded in the constitution (Principle VI) and `docs/engineering-standards.md`; this specification states outcomes, and `/speckit-plan` will map them to the stack.
- **Reviewer and owner**: The specification owner and required reviewer are recorded above. The brief's manager-access requirement for the final pull request remains a separate delivery constraint.
- **Documentation exposure** (decided 2026-11-28): API documentation is public in local development only; in any other environment it is not public (the plan sets the exact rule).
- **Authentication scope**: F-001 provides the deny-by-default posture and uniform 401/403 behaviour; the actual user login and session design (approved option: server-side session with CSRF protection) is F-002.
- **Environment**: JDK 25 and Podman are installed. The host has PostgreSQL 18.7 program files but no local data cluster, Windows service or listener on 5432. C: had 19.25 GiB free on 2026-12-03. F-001's database-backed checks use the verified Podman runtime and PostgreSQL 18.7 containers; a separate host PostgreSQL service is not required.
- **Developer environment**: Windows with PowerShell; commands in the runbook are given for PowerShell.

## Glossary

This feature introduces no business data. The concepts it defines are:

- **Service configuration**: the externally supplied settings (port, database location, credentials, allowed origins) and their validation rules.
- **API contract**: the version-controlled description of every endpoint, request, response and error; the source of truth for code, documentation and the future UI client.
- **Schema change**: one ordered, versioned, recorded step that moves the database schema forward; applied from an empty database to the latest state.
- **Error response**: the standard problem format (stable code, summary, correlation identifier).
- **Health status**: healthy / not-ready, derived from database reachability.
- **Feature area**: one of the six named business areas with an enforced boundary.

## Requirements

### Requirement 1: Start the service and see it healthy

**User Story:** As a developer with the documented prerequisites installed, I want to check out the project, supply local configuration, run one documented command, and get a running service that confirms it can reach its database, so that anything else can be demonstrated, tested and reviewed.

**Priority:** P1

**Notes**

- A developer with the documented prerequisites installed checks out the project, supplies local configuration, runs one documented command, and gets a running service that confirms it can reach its database.
- **Why this priority**: Nothing else can be demonstrated, tested or reviewed until the service runs. The brief requires the application to run locally and be exercised endpoint by endpoint.
- **Independent Test**: From a clean checkout, follow only the runbook; the health endpoint answers "healthy". Stop the database and the health endpoint answers "not healthy". This alone delivers a demonstrable, running service.

#### Acceptance Criteria

1. WHILE the prerequisites are installed and the database is reachable, WHEN the developer runs the documented start command THEN THE System SHALL start the service, apply any pending schema changes, and the health endpoint SHALL report healthy without authentication.
2. WHILE the database is unreachable at start-up, WHEN the developer starts the service THEN THE System SHALL fail fast (or report not-ready) with a message naming the connectivity problem and SHALL NOT print the database password.
3. WHILE a required setting is missing or invalid, WHEN the service starts THEN THE System SHALL refuse to start and name the setting without revealing any secret value.
4. WHILE the service is running and healthy, WHEN the database becomes unreachable THEN THE System SHALL report not-ready from the health endpoint within 30 seconds, and SHALL recover automatically when the database returns.
5. THE System SHALL let a developer start the service from a clean checkout using one documented command, requiring only documented prerequisites and configuration. (FR-001)
6. THE System SHALL supply all environment-specific settings (ports, database location, credentials) from outside the source code; no secret value SHALL exist in the repository, and a secret scan SHALL pass. (FR-002)
7. THE System SHALL refuse to start when a required setting is missing or invalid, naming the setting but never printing secret values. (FR-003)
8. THE System SHALL expose a public health endpoint that reports healthy only when the database is reachable and exposes no sensitive detail to anonymous callers. (FR-004)
9. THE System SHALL provide a runbook that documents prerequisites, configuration, start, verify, troubleshooting (including the container-runtime and port/database failure cases) and how to add a feature area. (FR-020)
10. IF the service's port is already in use THEN THE System SHALL fail start-up with a message naming the port. (Edge case)
11. IF database credentials are wrong or missing THEN THE System SHALL fail start-up with a message that never echoes the credentials. (Edge case)
12. IF at least 1,000 health checks occur within one 2-second cache TTL THEN THE System SHALL probe the database at most once, and anonymous responses SHALL expose no internal details. This edge case adds no response-latency target. (Edge case)
13. THE System SHALL let a developer with the prerequisites installed reach a healthy running service in 10 minutes or less, following only the runbook, on a clean checkout. (SC-001)
14. THE System SHALL make the health endpoint reflect loss of the database within 30 seconds and recovery without a restart. (SC-007)

### Requirement 2: One command proves the whole build is sound

**User Story:** As a developer or reviewer, I want to run one documented command that compiles the project, runs all automated checks and reports pass or fail, including checks that use a real, disposable database, so that I have a trustworthy, repeatable safety net for all later AI-generated code.

**Priority:** P1

**Notes**

- A developer or reviewer runs one documented command that compiles the project, runs all automated checks and reports pass or fail, including checks that use a real, disposable database of the same kind used in production.
- **Why this priority**: The brief requires AI-generated tests and verified behaviour. A trustworthy, repeatable verification command is the safety net for all later AI-generated code.
- **Independent Test**: Run the command twice on a clean checkout; both runs pass with the same results. Introduce one deliberate failure of each kind (a failing test, a boundary violation, a contract drift) and confirm each makes the command fail.

#### Acceptance Criteria

1. WHILE a clean checkout and the documented prerequisites exist, WHEN the verification command runs THEN THE System SHALL compile, run unit, database-backed, structural and contract checks, and exit successfully only if all pass.
2. WHILE database-backed tests run, WHEN they execute THEN THE System SHALL use for each a real, isolated, disposable database instance and leave no data behind; in-memory substitutes SHALL NOT be used.
3. WHILE the container runtime needed for disposable databases is not available, WHEN the command runs THEN THE System SHALL stop with a clear message saying what is missing and how to proceed, rather than silently skipping the database-backed tests.
4. THE System SHALL provide one documented command that compiles the project and runs unit, database-backed, structural and contract checks, and SHALL exit non-zero if any check fails. (FR-007)
5. THE System SHALL run database-backed tests against a real, isolated, disposable instance of the same database engine as production, and SHALL NOT use in-memory substitutes. (FR-008)
6. THE System SHALL manage dependency versions in one place, and the verification command SHOULD report known-vulnerable dependencies. (FR-019)
7. IF the wrong runtime version is installed THEN THE System SHALL stop the build with a message stating the required and found versions. (Edge case)
8. IF two developers (or two runs) use the same database at once THEN THE System SHALL keep database-backed tests isolated from each other and from the developer's own data. (Edge case)
9. THE System SHALL pass the verification command on a clean checkout in two consecutive runs with identical test counts and pass/fail/skip outcomes, including the identity of any approved skipped tests. Each run SHALL complete in 5 minutes or less on a typical developer machine, and the command SHALL fail for each of three deliberately injected faults (failing test, boundary violation, contract drift). (SC-002)

### Requirement 3: The API contract is the single source of truth

**User Story:** As a developer, reviewer or future UI developer, I want to open one version-controlled, machine-readable API contract and a readable documentation page generated from it, with the running service behaving as the contract states, so that the pull request and the React UI client rest on the same contract.

**Priority:** P2

**Notes**

- A developer, reviewer or future UI developer opens one version-controlled, machine-readable API contract and a readable documentation page generated from it, and the running service behaves as the contract states.
- **Why this priority**: The brief requires an OpenAPI specification and API documentation in the pull request, and the React UI will consume a client generated from the same contract.
- **Independent Test**: Validate the contract (zero errors), open the generated documentation, and call the contract's endpoints on the running service; then change an endpoint without changing the contract and see the build fail.

#### Acceptance Criteria

1. WHILE the contract file exists, WHEN the build validates it THEN THE System SHALL report zero validation errors, and the contract SHALL describe the health endpoint and the standard error format.
2. WHILE the service is running locally, WHEN a developer opens the documentation page THEN THE System SHALL show every contracted endpoint, request, response and error shape.
3. WHILE the implementation diverges from the contract, WHEN the verification command runs THEN THE System SHALL fail and identify the divergence.
4. THE System SHALL describe the API with a machine-readable OpenAPI contract that is version-controlled, validated in the build, and treated as the source of truth; the build SHALL fail when the implementation diverges from it. (FR-009)
5. THE System SHALL generate a human-readable API documentation page from the contract and make it available when the service runs locally. (FR-010)
6. IF the contract file is invalid or unreadable THEN THE System SHALL fail the build before any code is compiled against it. (Edge case)
7. THE System SHALL validate the contract with 0 errors, and one deliberately injected contract drift SHALL be caught by the build. (SC-005)

### Requirement 4: Errors are uniform and access is denied by default

**User Story:** As anyone calling the service (a tester, a later UI, a reviewer using a REST client), I want to receive the same predictable error format for every failure and not reach any endpoint unless it was explicitly made public, so that security and error consistency are established before the first business endpoint exists.

**Priority:** P2

**Notes**

- Anyone calling the service (a tester, a later UI, a reviewer using a REST client) receives the same predictable error format for every failure, and cannot reach any endpoint unless it was explicitly made public.
- **Why this priority**: Security and error consistency are cheapest to establish before the first business endpoint exists, and retrofitting them later is how access-control gaps appear. It also protects payment-related data from the start.
- **Independent Test**: Sweep every contracted endpoint without credentials; only the explicitly public ones answer. Provoke each error class and check the format.

#### Acceptance Criteria

1. WHILE an endpoint is not on the public list, WHEN it is called without credentials THEN THE System SHALL respond "unauthenticated" in the standard error format.
2. WHILE a caller is authenticated but lacks permission, WHEN they call a restricted endpoint (proven with a test-only fixture that does not ship) THEN THE System SHALL respond "forbidden" in the standard error format.
3. WHILE a request is malformed, oversized, wrongly typed or unsupported, WHEN it reaches the service THEN THE System SHALL respond with a client error (never a server error) in the standard format.
4. WHILE an unexpected internal failure occurs, WHEN it occurs THEN THE System SHALL respond with a generic server error carrying a correlation identifier, containing no stack trace, class name, SQL or configuration detail.
5. WHILE any response is inspected, WHEN it is inspected THEN THE System SHALL show that it carries the agreed security headers and does not disclose server or framework versions.
6. THE System SHALL make every error response the application produces (for any request the embedded web server hands to the application, including the server's error dispatch and requests rejected by the security firewall) use one standard problem format with a stable machine-readable code, a human-readable summary and a correlation identifier, and SHALL NOT disclose stack traces, class names, SQL or configuration. *Accepted exception (amended 2026-12-01 at the US4 gate)*: a request that the embedded web server rejects before any application code runs (an oversized request header or a malformed request line) receives the server's own plain 400 page without a correlation identifier; that page still SHALL NOT disclose stack traces, class names, SQL, configuration, or the server name or version (spike S-9; runbook troubleshooting in quickstart.md section 7). (FR-011)
7. THE System SHALL be deny-by-default: every endpoint requires authentication unless it is on an explicit public list; the initial public list is the health endpoint and the API documentation. (FR-012)
8. THE System SHALL return "unauthenticated" for anonymous calls and "forbidden" for authenticated callers lacking permission, both in the standard format; the 403 path SHALL be proven with a test-only fixture that does not ship. (FR-013)
9. THE System SHALL produce client errors, never server errors, for malformed, oversized, wrongly typed or unsupported requests. (FR-014)
10. THE System SHALL protect state-changing requests from browsers against cross-site request forgery, and SHALL deny cross-origin access unless an origin is explicitly allowed by configuration. The concrete login/session design is deferred to F-002. (FR-015)
11. THE System SHALL include the agreed security headers in responses and SHALL NOT disclose server or framework versions. (FR-016)
12. THE System SHALL make logs structured, carrying the correlation identifier, and SHALL NOT contain credentials, tokens, card numbers, security codes or personal data. (FR-017)
13. IF a request body is empty, extremely large, or not valid text in the declared format THEN THE System SHALL respond with a client error in the standard format. (Edge case)
14. IF logs are inspected after a failed request THEN THE System SHALL show that they carry the correlation identifier and contain no credentials, tokens, card data or personal data. (Edge case)
15. THE System SHALL reject anonymous calls for 100% of contracted endpoints other than the explicit public list, proven by an automated sweep of the contract. (SC-003)
16. THE System SHALL use the standard format for 100% of error responses produced in tests within FR-011's scope, and 0 error responses (including FR-011's accepted exception) SHALL contain a stack trace, class name, SQL fragment or configuration value. (SC-004)
17. THE System SHALL ensure a repository and captured-test-log scan finds no secrets, email addresses, phone numbers, or known sentinel values outside their defining test sources. Every 13–19 digit candidate SHALL be reviewed and none SHALL be confirmed as card data. A manual review SHALL find no other personal data values. (SC-008)

### Requirement 5: The database schema is versioned and reproducible

**User Story:** As a developer, I want to create the database schema from an empty database through ordered, versioned changes, and have the service detect when the schema and the code disagree, so that schema changes are reproducible before any business table exists.

**Priority:** P3

**Notes**

- A developer can create the database schema from an empty database through ordered, versioned changes, and the service detects when the schema and the code disagree.
- **Why this priority**: Reproducible schema changes are required before any business table exists. The business data model itself is the user's manual deliverable (DEL-01) and is deliberately not part of this feature.
- **Independent Test**: Point the service at an empty database and start it; the schema baseline is applied. Start it again; nothing changes. Alter the schema by hand; start-up reports the mismatch.

#### Acceptance Criteria

1. WHILE the database is empty, WHEN the service starts THEN THE System SHALL apply all versioned schema changes in order and record them, within 1 minute.
2. WHILE the database is already migrated, WHEN the service starts again THEN THE System SHALL make no schema change.
3. WHILE the schema differs from what the code expects, WHEN the service starts THEN THE System SHALL report the mismatch and SHALL NOT run silently against the wrong schema.
4. WHILE the baseline is inspected, WHEN it is inspected THEN THE System SHALL show that it contains no business tables (member, catalog, order, payment, shipping) because the data model is approved separately.
5. THE System SHALL make database schema changes only through ordered, versioned, repeatable-from-empty changes; the application SHALL NOT create or alter schema on its own, and SHALL detect a code/schema mismatch at start-up. (FR-005)
6. THE System SHALL ensure the initial schema baseline contains no business tables. (FR-006)
7. IF a schema change fails halfway THEN THE System SHALL NOT start the service, and the failure SHALL identify the change. (Edge case)
8. THE System SHALL let an empty database reach the latest schema in 1 minute or less, and a second start SHALL make 0 schema changes. (SC-006)

### Requirement 6: Later features have clear, enforced places to live

**User Story:** As a maintainer adding a feature, I want to find the six business areas from the architecture slide (Member, Store, Catalog, Order, Payment, Shipping) as separate, named areas with enforced boundaries, so that features can be added one at a time without tangling.

**Priority:** P3

**Notes**

- A maintainer adding a feature finds the six business areas from the architecture slide (Member, Store, Catalog, Order, Payment, Shipping) as separate, named areas with enforced boundaries, so features can be added one at a time without tangling.
- **Why this priority**: Clean, extendable code is an explicit goal. Boundaries are far cheaper to enforce before code accumulates.
- **Independent Test**: Add a deliberate dependency from one area onto another area's internals; the verification command fails and names the offending dependency.

#### Acceptance Criteria

1. WHILE the project structure exists, WHEN a maintainer inspects it THEN THE System SHALL give each of the six business areas a named home and a documented rule for how other areas may use it.
2. WHILE code in one area reaches into another area's internals, WHEN the verification command runs THEN THE System SHALL fail and name the violation.
3. THE System SHALL organise the code into named areas for Member, Store, Catalog, Order, Payment and Shipping, with an automated check that fails the verification command on a boundary violation. (FR-018)

## Unmapped Content

### Clarifications

#### Session 2026-12-02

- Q: Which data categories should SC-008 treat as personal data in repository and test-log scans? (SC-008) → A: Automated checks cover secrets, card-like 13–19 digit values, email addresses, phone numbers, and known sentinels; manually review other personal data.
- Q: Which action should satisfy FR-009's version-control requirement for the OpenAPI contract while the repository has no commits or remote? (FR-009) → A: Keep FR-009 pending until the user approves a repository/commit policy; this clarification authorizes no commit or push.
- Q: What should “identical results” mean for SC-002's two clean-checkout verification runs? (SC-002) → A: Test counts and pass/fail/skip outcomes must match, including any approved skipped tests; elapsed times may differ, but each run must finish within five minutes.
- Q: What workload should satisfy the “thousands of health checks stay cheap” edge case? (Edge case / plan cache TTL) → A: Exercise 1,000 calls within one 2-second TTL, assert at most one database probe, and add no latency threshold.

#### Session 2026-12-03: Repository publication

- The workspace user explicitly approved creating the **public** GitHub repository `rav17/bookworm-bookstore`, making local commits, and pushing `main`, with a repository-local GitHub profile/noreply author identity. This supersedes T100's earlier prohibition for this delivery.
- Publish application code, tests, the API contract, specifications, documentation, and project workflows. Exclude secrets, generated build/log/Graphify output, local IDE workspace state, and the original course slide deck. No PR, collaborator invitation, CI setup, or deployment was authorized.
