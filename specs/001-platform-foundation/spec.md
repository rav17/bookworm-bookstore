# Feature Specification: Platform Foundation (F-001)

**Delivery Branch**: `main` in [rav17/bookworm-bookstore](https://github.com/rav17/bookworm-bookstore) (public, verified 2026-12-03); feature directory is `specs/001-platform-foundation`

**Created**: 2026-11-28

**Status**: Approved 2026-11-28 by the workspace user (as written); specification owner and required reviewer confirmed 2026-12-03

**Amendments**: 2026-12-01, approved by the workspace user at the US4 gate: FR-011 is scoped to error responses the application produces, with Tomcat's own pre-application 400 recorded as an accepted exception (spike S-9). SC-004 was aligned with the amended FR-011 as a consequential edit, kept on 2026-12-01 after the workspace user left the choice to the recommendation ("do what you feel is best and recommended").

**Specification owner**: Ravindra (confirmed by the workspace user on 2026-12-03)

**Required reviewers**: Architect (confirmed by the workspace user on 2026-12-03; manager access to the final pull request remains required by the brief)

**Input**: User description: "F-001 Platform foundation — a runnable, secured, documented, contract-first backend service skeleton for the Book Worm e-bookstore, on which every later feature (member, catalog, cart, order, payment, shipping) can be built, tested and demonstrated. Source: `docs/solution-plan.md` §7 (F-001) and requirements DEL-02, DEL-03, DEL-04, DEL-06."

## Clarifications

### Session 2026-12-02

- Q: Which data categories should SC-008 treat as personal data in repository and test-log scans? (SC-008) → A: Automated checks cover secrets, card-like 13–19 digit values, email addresses, phone numbers, and known sentinels; manually review other personal data.
- Q: Which action should satisfy FR-009's version-control requirement for the OpenAPI contract while the repository has no commits or remote? (FR-009) → A: Keep FR-009 pending until the user approves a repository/commit policy; this clarification authorizes no commit or push.
- Q: What should “identical results” mean for SC-002's two clean-checkout verification runs? (SC-002) → A: Test counts and pass/fail/skip outcomes must match, including any approved skipped tests; elapsed times may differ, but each run must finish within five minutes.
- Q: What workload should satisfy the “thousands of health checks stay cheap” edge case? (Edge case / plan cache TTL) → A: Exercise 1,000 calls within one 2-second TTL, assert at most one database probe, and add no latency threshold.

### Session 2026-12-03: Repository publication

- The workspace user explicitly approved creating the **public** GitHub repository `rav17/bookworm-bookstore`, making local commits, and pushing `main`, with a repository-local GitHub profile/noreply author identity. This supersedes T100's earlier prohibition for this delivery.
- Publish application code, tests, the API contract, specifications, documentation, and project workflows. Exclude secrets, generated build/log/Graphify output, local IDE workspace state, and the original course slide deck. No PR, collaborator invitation, CI setup, or deployment was authorized.

## User Scenarios & Testing *(mandatory)*

The "users" of this feature are the people who build, review and run the Book Worm service. Shoppers see nothing new yet; they benefit later because every feature inherits the guarantees defined here.

### User Story 1 - Start the service and see it healthy (Priority: P1)

A developer with the documented prerequisites installed checks out the project, supplies local configuration, runs one documented command, and gets a running service that confirms it can reach its database.

**Why this priority**: Nothing else can be demonstrated, tested or reviewed until the service runs. The brief requires the application to run locally and be exercised endpoint by endpoint.

**Independent Test**: From a clean checkout, follow only the runbook; the health endpoint answers "healthy". Stop the database and the health endpoint answers "not healthy". This alone delivers a demonstrable, running service.

**Acceptance Scenarios**:

1. **Given** the prerequisites are installed and the database is reachable, **When** the developer runs the documented start command, **Then** the service starts, applies any pending schema changes, and the health endpoint reports healthy without authentication.
2. **Given** the database is unreachable at start-up, **When** the developer starts the service, **Then** it fails fast (or reports not-ready) with a message naming the connectivity problem and never prints the database password.
3. **Given** a required setting is missing or invalid, **When** the service starts, **Then** it refuses to start and names the setting without revealing any secret value.
4. **Given** the service is running and healthy, **When** the database becomes unreachable, **Then** the health endpoint reports not-ready within 30 seconds, and recovers automatically when the database returns.

---

### User Story 2 - One command proves the whole build is sound (Priority: P1)

A developer or reviewer runs one documented command that compiles the project, runs all automated checks and reports pass or fail, including checks that use a real, disposable database of the same kind used in production.

**Why this priority**: The brief requires AI-generated tests and verified behaviour. A trustworthy, repeatable verification command is the safety net for all later AI-generated code.

**Independent Test**: Run the command twice on a clean checkout; both runs pass with the same results. Introduce one deliberate failure of each kind (a failing test, a boundary violation, a contract drift) and confirm each makes the command fail.

**Acceptance Scenarios**:

1. **Given** a clean checkout and the documented prerequisites, **When** the verification command runs, **Then** it compiles, runs unit, database-backed, structural and contract checks, and exits successfully only if all pass.
2. **Given** database-backed tests, **When** they run, **Then** each uses a real, isolated, disposable database instance and leaves no data behind; in-memory substitutes are not used.
3. **Given** the container runtime needed for disposable databases is not available, **When** the command runs, **Then** it stops with a clear message saying what is missing and how to proceed, rather than silently skipping the database-backed tests.

---

### User Story 3 - The API contract is the single source of truth (Priority: P2)

A developer, reviewer or future UI developer opens one version-controlled, machine-readable API contract and a readable documentation page generated from it, and the running service behaves as the contract states.

**Why this priority**: The brief requires an OpenAPI specification and API documentation in the pull request, and the React UI will consume a client generated from the same contract.

**Independent Test**: Validate the contract (zero errors), open the generated documentation, and call the contract's endpoints on the running service; then change an endpoint without changing the contract and see the build fail.

**Acceptance Scenarios**:

1. **Given** the contract file, **When** the build validates it, **Then** validation reports zero errors, and the contract describes the health endpoint and the standard error format.
2. **Given** the service is running locally, **When** a developer opens the documentation page, **Then** it shows every contracted endpoint, request, response and error shape.
3. **Given** the implementation diverges from the contract, **When** the verification command runs, **Then** it fails and identifies the divergence.

---

### User Story 4 - Errors are uniform and access is denied by default (Priority: P2)

Anyone calling the service (a tester, a later UI, a reviewer using a REST client) receives the same predictable error format for every failure, and cannot reach any endpoint unless it was explicitly made public.

**Why this priority**: Security and error consistency are cheapest to establish before the first business endpoint exists, and retrofitting them later is how access-control gaps appear. It also protects payment-related data from the start.

**Independent Test**: Sweep every contracted endpoint without credentials; only the explicitly public ones answer. Provoke each error class and check the format.

**Acceptance Scenarios**:

1. **Given** an endpoint that is not on the public list, **When** it is called without credentials, **Then** the response is "unauthenticated" in the standard error format.
2. **Given** a caller who is authenticated but lacks permission, **When** they call a restricted endpoint (proven with a test-only fixture that does not ship), **Then** the response is "forbidden" in the standard error format.
3. **Given** a malformed, oversized, wrongly typed or unsupported request, **When** it reaches the service, **Then** the response is a client error (never a server error) in the standard format.
4. **Given** an unexpected internal failure, **When** it occurs, **Then** the response is a generic server error carrying a correlation identifier, and contains no stack trace, class name, SQL or configuration detail.
5. **Given** any response, **When** inspected, **Then** it carries the agreed security headers and does not disclose server or framework versions.

---

### User Story 5 - The database schema is versioned and reproducible (Priority: P3)

A developer can create the database schema from an empty database through ordered, versioned changes, and the service detects when the schema and the code disagree.

**Why this priority**: Reproducible schema changes are required before any business table exists. The business data model itself is the user's manual deliverable (DEL-01) and is deliberately not part of this feature.

**Independent Test**: Point the service at an empty database and start it; the schema baseline is applied. Start it again; nothing changes. Alter the schema by hand; start-up reports the mismatch.

**Acceptance Scenarios**:

1. **Given** an empty database, **When** the service starts, **Then** all versioned schema changes are applied in order and recorded, within 1 minute.
2. **Given** an already-migrated database, **When** the service starts again, **Then** no schema change is made.
3. **Given** the schema differs from what the code expects, **When** the service starts, **Then** it reports the mismatch and does not run silently against the wrong schema.
4. **Given** the baseline, **When** inspected, **Then** it contains no business tables (member, catalog, order, payment, shipping) because the data model is approved separately.

---

### User Story 6 - Later features have clear, enforced places to live (Priority: P3)

A maintainer adding a feature finds the six business areas from the architecture slide (Member, Store, Catalog, Order, Payment, Shipping) as separate, named areas with enforced boundaries, so features can be added one at a time without tangling.

**Why this priority**: Clean, extendable code is an explicit goal. Boundaries are far cheaper to enforce before code accumulates.

**Independent Test**: Add a deliberate dependency from one area onto another area's internals; the verification command fails and names the offending dependency.

**Acceptance Scenarios**:

1. **Given** the project structure, **When** a maintainer inspects it, **Then** each of the six business areas has a named home and a documented rule for how other areas may use it.
2. **Given** code in one area that reaches into another area's internals, **When** the verification command runs, **Then** it fails and names the violation.

---

### Edge Cases

- The service's port is already in use: start-up fails with a message naming the port.
- Database credentials are wrong or missing: start-up fails with a message that never echoes the credentials.
- A schema change fails halfway: the service does not start, and the failure identifies the change.
- The contract file is invalid or unreadable: the build fails before any code is compiled against it.
- The wrong runtime version is installed: the build stops with a message stating the required and found versions.
- Two developers (or two runs) use the same database at once: database-backed tests remain isolated from each other and from the developer's own data.
- A request body is empty, extremely large, or not valid text in the declared format: the response is a client error in the standard format.
- At least 1,000 health checks occur within one 2-second cache TTL: the database is probed at most once, and anonymous responses expose no internal details. This edge case adds no response-latency target.
- Logs are inspected after a failed request: they carry the correlation identifier and contain no credentials, tokens, card data or personal data.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: A developer MUST be able to start the service from a clean checkout using one documented command, requiring only documented prerequisites and configuration.
- **FR-002**: All environment-specific settings (ports, database location, credentials) MUST be supplied from outside the source code; no secret value may exist in the repository, and a secret scan MUST pass.
- **FR-003**: The service MUST refuse to start when a required setting is missing or invalid, naming the setting but never printing secret values.
- **FR-004**: The service MUST expose a public health endpoint that reports healthy only when the database is reachable and exposes no sensitive detail to anonymous callers.
- **FR-005**: Database schema changes MUST be made only through ordered, versioned, repeatable-from-empty changes; the application MUST NOT create or alter schema on its own, and MUST detect a code/schema mismatch at start-up.
- **FR-006**: The initial schema baseline MUST contain no business tables.
- **FR-007**: One documented command MUST compile the project and run unit, database-backed, structural and contract checks, and MUST exit non-zero if any check fails.
- **FR-008**: Database-backed tests MUST run against a real, isolated, disposable instance of the same database engine as production, and MUST NOT use in-memory substitutes.
- **FR-009**: The API MUST be described by a machine-readable OpenAPI contract that is version-controlled, validated in the build, and treated as the source of truth; the build MUST fail when the implementation diverges from it.
- **FR-010**: A human-readable API documentation page MUST be generated from the contract and available when the service runs locally.
- **FR-011**: Every error response the application produces (for any request the embedded web server hands to the application, including the server's error dispatch and requests rejected by the security firewall) MUST use one standard problem format with a stable machine-readable code, a human-readable summary and a correlation identifier, and MUST NOT disclose stack traces, class names, SQL or configuration. *Accepted exception (amended 2026-12-01 at the US4 gate)*: a request that the embedded web server rejects before any application code runs (an oversized request header or a malformed request line) receives the server's own plain 400 page without a correlation identifier; that page still MUST NOT disclose stack traces, class names, SQL, configuration, or the server name or version (spike S-9; runbook troubleshooting in quickstart.md section 7).
- **FR-012**: Access MUST be deny-by-default: every endpoint requires authentication unless it is on an explicit public list; the initial public list is the health endpoint and the API documentation.
- **FR-013**: The service MUST return "unauthenticated" for anonymous calls and "forbidden" for authenticated callers lacking permission, both in the standard format; the 403 path MUST be proven with a test-only fixture that does not ship.
- **FR-014**: Malformed, oversized, wrongly typed or unsupported requests MUST produce client errors, never server errors.
- **FR-015**: State-changing requests from browsers MUST be protected against cross-site request forgery, and cross-origin access MUST be denied unless an origin is explicitly allowed by configuration. The concrete login/session design is deferred to F-002.
- **FR-016**: Responses MUST include the agreed security headers and MUST NOT disclose server or framework versions.
- **FR-017**: Logs MUST be structured, carry the correlation identifier, and MUST NOT contain credentials, tokens, card numbers, security codes or personal data.
- **FR-018**: The code MUST be organised into named areas for Member, Store, Catalog, Order, Payment and Shipping, with an automated check that fails the verification command on a boundary violation.
- **FR-019**: Dependency versions MUST be managed in one place, and the verification command SHOULD report known-vulnerable dependencies.
- **FR-020**: A runbook MUST document prerequisites, configuration, start, verify, troubleshooting (including the container-runtime and port/database failure cases) and how to add a feature area.

### Key Entities

This feature introduces no business data. The concepts it defines are:

- **Service configuration**: the externally supplied settings (port, database location, credentials, allowed origins) and their validation rules.
- **API contract**: the version-controlled description of every endpoint, request, response and error; the source of truth for code, documentation and the future UI client.
- **Schema change**: one ordered, versioned, recorded step that moves the database schema forward; applied from an empty database to the latest state.
- **Error response**: the standard problem format (stable code, summary, correlation identifier).
- **Health status**: healthy / not-ready, derived from database reachability.
- **Feature area**: one of the six named business areas with an enforced boundary.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A developer with the prerequisites installed reaches a healthy running service in 10 minutes or less, following only the runbook, on a clean checkout.
- **SC-002**: The verification command passes on a clean checkout in two consecutive runs with identical test counts and pass/fail/skip outcomes, including the identity of any approved skipped tests. Each run completes in 5 minutes or less on a typical developer machine, and the command fails for each of three deliberately injected faults (failing test, boundary violation, contract drift).
- **SC-003**: 100% of contracted endpoints other than the explicit public list reject anonymous calls, proven by an automated sweep of the contract.
- **SC-004**: 100% of error responses produced in tests within FR-011's scope use the standard format, and 0 error responses (including FR-011's accepted exception) contain a stack trace, class name, SQL fragment or configuration value.
- **SC-005**: The contract validates with 0 errors, and one deliberately injected contract drift is caught by the build.
- **SC-006**: An empty database reaches the latest schema in 1 minute or less, and a second start makes 0 schema changes.
- **SC-007**: The health endpoint reflects loss of the database within 30 seconds and recovery without a restart.
- **SC-008**: A repository and captured-test-log scan MUST find no secrets, email addresses, phone numbers, or known sentinel values outside their defining test sources. Every 13–19 digit candidate MUST be reviewed and none may be confirmed as card data. A manual review MUST find no other personal data values.

## Assumptions

- **Scope boundary**: This feature delivers no shopper-visible function. Registration/login, catalog, cart, order, payment, shipping and the UI are later features (F-002 … F-009). Cloud deployment and a CI pipeline are out of scope; the initial public repository publication is authorized separately above.
- **Version-control status**: FR-009's version-control requirement passed on 2026-12-03. T101 verified the contract in initial commit `913ee814a7ea0f7f178d5c8bcfd878f1a5f4fc45` on local and remote `main` in public `rav17/bookworm-bookstore`. Publication does not imply final reviewer acceptance.
- **Data model**: The business data model (DEL-01) is a manual deliverable owned by the user (brief slide 11) and is out of scope; F-001 ships only an empty schema baseline.
- **Stack**: Technology choices are fixed by the brief and approved decisions D-1…D-9, recorded in the constitution (Principle VI) and `docs/engineering-standards.md`; this specification states outcomes, and `/speckit-plan` will map them to the stack.
- **Reviewer and owner**: The specification owner and required reviewer are recorded above. The brief's manager-access requirement for the final pull request remains a separate delivery constraint.
- **Documentation exposure** (decided 2026-11-28): API documentation is public in local development only; in any other environment it is not public (the plan sets the exact rule).
- **Authentication scope**: F-001 provides the deny-by-default posture and uniform 401/403 behaviour; the actual user login and session design (approved option: server-side session with CSRF protection) is F-002.
- **Environment**: JDK 25 and Podman are installed. The host has PostgreSQL 18.7 program files but no local data cluster, Windows service or listener on 5432. C: had 19.25 GiB free on 2026-12-03. F-001's database-backed checks use the verified Podman runtime and PostgreSQL 18.7 containers; a separate host PostgreSQL service is not required.
- **Developer environment**: Windows with PowerShell; commands in the runbook are given for PowerShell.
