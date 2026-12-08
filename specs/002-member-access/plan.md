# Implementation Plan: Member & Access (F-002)

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-03 | **Spec**: [spec.md](./spec.md)

**Input**: F-002 Member & Access roadmap scope; user selected username/password with optional, unverified contact email.

## Summary

Implement customer registration, username/password authentication, server-side sessions, role/authority checks, guest-versus-protected access, and member-owned delivery addresses in the existing Spring Boot modular monolith. Extend the OpenAPI contract first, persist member and address data with a forward-only Flyway migration, and preserve the platform's problem responses, CSRF, CORS, module boundaries, and PostgreSQL-only integration testing. Optional contact email is not an authentication or recovery identifier; no email-delivery dependency is introduced.

## Technical Context

**Language/Version**: Java 25 LTS

**Primary Dependencies**: Spring Boot 4.1.3, Spring Security 7.x, Spring Data JPA, Hibernate, OpenAPI Generator 7.28.0, Spring Modulith, ArchUnit; add Bouncy Castle for Argon2id and Caffeine for bounded in-process throttling after dependency-management review.

**Storage**: PostgreSQL 18; Flyway-managed schema; server-side servlet session in the single application process (no shared session store in this feature).

**Testing**: JUnit 5, Spring MVC/security test slices, contract conformance, Spring Modulith/ArchUnit, and PostgreSQL 18 Testcontainers on Podman. No H2.

**Target Platform**: Existing local Spring Boot backend; production deployment topology is not defined.

**Project Type**: Contract-first REST API in a package-by-feature modular monolith.

**Performance Goals**: No new throughput or latency target is specified; adaptive password hashing and rate limits must be measured in the existing local environment.

**Constraints**: Preserve F-001 APIs and security behavior; use OpenAPI 3.1.0's confirmed 3.0-compatible subset; use only forward Flyway migrations; no secrets, plaintext passwords, session identifiers, or password hashes in responses/logs; no email provider or frontend in F-002.

**Scale/Scope**: One locally operated application instance for the capstone; process-local rate limiting and sessions are not horizontal-scaling controls.

## Constitution Check

*GATE: Evaluated before Phase 0; re-checked after Phase 1 design.*

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | [spec.md](./spec.md) defines user stories, testable FRs/SCs, edge cases, and explicit boundaries before any application code change. |
| II. Evidence-Based Brownfield Changes | PASS | Existing security, API, module, persistence, standards, and test patterns were inspected; the clean baseline passed. Existing health, error, CORS, CSRF, and deny-by-default behavior is preserved. |
| III. Verifiable Outcomes | Functional checks and dependency scan passed; report privacy remains open | Against the [F-001 baseline](./research.md), T021 initially recorded 313 passing tests, 87 in its focused run, and 1.225 seconds for registration through own-profile access (target: under 120 seconds). The convergence regression then passed all 320 tests; its focused T024–T026 suite passed 39 tests. The [Dependency-Check run](./tasks.md#dependency-scan-follow-up) reported 0 vulnerabilities across 59 dependency entries. SC-008 remains open: current Surefire XML contains local-profile identifiers despite zero Gitleaks findings. |
| IV. Bounded Exploration | N/A | This is bounded delivery planning, not an exploratory prototype. |
| V. Explicit Review and Scope Control | PASS — IMPLEMENTATION APPROVED | The user approved the revised [tasks.md](./tasks.md) and cross-artifact analysis for implementation and confirmed Ravindra as F-002 owner and required reviewer. This authorizes implementation only, not deployment or release. |
| VI. Capstone Stack and Engineering Standards | PASS | Java 25, Boot 4.1.3, PostgreSQL 18, OpenAPI 3.1, Maven Wrapper and the §10 checklist are applied below. No PAN/CVV, client-set authority/owner, or committed secrets are introduced. |

### AI-codegen checklist (engineering-standards.md §10)

| Checklist obligation | Plan disposition |
|---|---|
| Trace work to spec requirements and acceptance criteria | Map every implementation task and test to FRs, SCs, or a story scenario. |
| OpenAPI first; generated interfaces implemented by controllers | Extend the root `api/openapi.yaml` before backend implementation; retain generated interface conformance. |
| Package-by-feature, constructor injection, no cross-module internals | Put business code under `com.bookworm.member`; use constructor injection; enforce existing Modulith boundaries. |
| DTOs at HTTP boundary; no JPA entities in controllers | Define explicit request/response schemas and keep persistence entities internal. |
| Forward Flyway migration; Hibernate validate; open-in-view off | Add the next migration only; preserve `ddl-auto: validate` and `open-in-view: false`. |
| Money, lazy associations, indexed foreign keys | Money/state-machine items are N/A; address/member relationships are LAZY and FK-indexed. |
| Database constraints enforce invariants | Unique normalized username, foreign keys, and a partial unique default-address index; validate constraints in PostgreSQL tests. |
| Deny-by-default security, method security, ownership checks | Keep explicit public allowlist; enable method security and derive member ownership from the authenticated principal. |
| Argon2id, generic authentication failures, throttling | Use DelegatingPasswordEncoder with Argon2id, generic invalid-credential response, and bounded in-process login/registration throttling. |
| Client cannot set role, status, or owner | Exclude these fields from public request schemas; assign `CUSTOMER` server-side and resolve owner from the principal. |
| Order/payment idempotency and stock concurrency | N/A to F-002. |
| Never log/store PAN, CVV, passwords, tokens, or secrets | No payment fields exist; password hashes and session credentials are excluded from DTOs and logs. |
| Problem Details, explicit CORS, protected operational endpoints | Reuse shared problem handlers; preserve explicit CORS configuration and existing docs/actuator exposure policy. |
| Dependency/supply-chain checks and no committed secrets | Review new dependencies against Boot dependency management; run the existing security scan when feasible; keep credentials external. |
| Unit/slice/PostgreSQL tests; no H2 | Add focused unit, MVC, contract, architecture, and Testcontainers tests; no in-memory database. |
| Injected Clock, no float money, clean code | Use injected Clock for lifecycle timestamps and rate-window tests; no money fields; no commented-out code or unexplained suppressions. |
| Record actual validation, failures, and checks not run | Record exact commands and observed results in feature tasks after implementation; do not mark planned quickstart checks as passed. |

## Project Structure

### Documentation (this feature)

```text
specs/002-member-access/
├── plan.md
├── research.md
├── data-model.md
├── contracts/openapi.yaml
├── quickstart.md
└── tasks.md             # Produced only after plan approval and /speckit-tasks
```

### Source Code (repository root)

```text
backend/
├── src/main/java/com/bookworm/member/
│   ├── account/             # account aggregate, repository, registration/auth use cases
│   ├── address/             # address aggregate, repository, ownership use cases
│   └── web/                 # generated API implementations and HTTP-only mapping
├── src/main/java/com/bookworm/platform/security/  # shared chain/authentication/session integration
├── src/main/resources/db/migration/V2__member_access.sql
└── src/test/java/com/bookworm/member/             # unit, MVC, and PostgreSQL integration tests
api/openapi.yaml             # canonical, contract-first API
```

**Structure Decision**: Extend the existing closed `member` business module; do not add a new module or frontend. Keep persistence and domain types out of generated `contract` and web packages. Controllers implement generated interfaces and delegate to member use cases. Modify the shared security configuration only for authentication/session integration and explicit public routes.

## Design Decisions

1. **Identity**: Use a canonical, case-insensitive username as the only login identifier. Optional contact email is not unique, verified, used for authentication, or used for recovery. This avoids claiming mailbox ownership without an email-delivery/verification service.
2. **Password**: Enforce 15–128 Unicode code points with a code-point-aware boundary validator (generated DTO `@Size` alone may count UTF-16 code units), preserve supplied whitespace, and apply no composition rules. Store only an Argon2id hash through a DelegatingPasswordEncoder; target OWASP's documented minimum parameters (19 MiB memory, 2 iterations, parallelism 1). Add Bouncy Castle only after confirming the supported artifact/version and dependency convergence.
3. **Authentication**: Use Spring Security's DaoAuthenticationProvider/UserDetailsService with generic invalid-credential failures and a dummy-hash path for unknown usernames. Replace the existing deny-all user lookup without allowing Boot's generated-user auto-configuration.
4. **Session and CSRF**: Keep server-side servlet sessions and the existing SPA cookie-CSRF protection. Add a public, safe CSRF bootstrap operation so browser clients can obtain the readable CSRF cookie before login. Save the authenticated SecurityContext through an explicit SecurityContextRepository; rotate the session identifier on authentication; logout is an authenticated POST that invalidates the session and clears context/CSRF state. Cookie is HttpOnly, SameSite=Lax, and Secure outside local HTTP development.
5. **Authorization**: Enable method security. Map CUSTOMER to `member:read` and `address:manage`; map ADMIN to those authorities plus `member:admin`. Require `member:read` for the authenticated member's own profile and `address:manage` for address operations; neither authority bypasses principal-derived ownership checks. Registration assigns CUSTOMER only. `member:admin` is reserved because no administrative operation is in F-002. No public role mutation or admin-provisioning endpoint is added; operational admin provisioning remains a documented pre-deployment follow-up.
6. **Persistence**: Add a forward-only V2 migration for member, role/authority, and address tables. Use UUID resource IDs, normalized unique usernames, database foreign keys/indexes, and a PostgreSQL partial unique index enforcing at most one default address per member. Address deletion does not silently choose another default.
7. **Throttling**: Use a bounded Caffeine-backed, process-local limiter keyed by direct peer IP, with proposed defaults of 5 failed sign-ins per 15 minutes and 5 registration attempts per hour; return the shared 429 Problem response and `Retry-After`. Do not trust forwarded IP headers without an explicitly configured trusted proxy. This is a single-instance capstone control, not a distributed production limiter.
8. **Contracts and errors**: Reuse the current OpenAPI 3.1.0, 3.0-compatible subset and shared Problem schema. Add stable invalid-credentials and conflict codes; keep all new operation responses correlated. Inaccessible foreign addresses return the same not-found shape as absent addresses.
9. **Compatibility and rollback**: V2 is additive; never edit V1. Verify fresh and existing F-001 databases, restart/idempotent migration behavior, and schema validation. Roll back application code by redeploying the prior version; do not drop member data or run Flyway clean. A data-destructive rollback would require a separately reviewed migration and backup plan.

## Implementation Sequence

1. Finalize and validate OpenAPI operations/schemas and stable error codes in canonical `api/openapi.yaml` before schema or application implementation.
2. Add V2 schema and constraints; verify migration, Hibernate validation, and upgrade from the current F-001 schema on disposable PostgreSQL 18.
3. Write and run the registration/profile, session, and throttling acceptance tests; implement member registration, canonical username lookup, password encoding, role/authority loading, profile read, and session integration against those tests.
4. Write and run access-boundary tests; enable method security, protect the real profile use case with `member:read`, and verify CUSTOMER/ADMIN authority assignment without introducing an admin endpoint.
5. Write and run address acceptance tests; implement address CRUD/default selection with `address:manage`, principal-derived ownership, recipient-name trimming, and database-backed uniqueness.
6. Run focused tests and the complete existing `.\mvnw.cmd -B -ntp -o clean verify`; complete contract-conformance, security/CSRF/session, cross-member, concurrency/default, rate-limit, migration, and module-boundary verification; run the configured security scan when dependencies/network permit; and record the actual duration of the SC-001 happy-path demonstration.
7. Update the quickstart and directly related runbook/API documentation using the observed verification results; record exact commands, outcomes, failures, and checks not run, and compare regression results to the passing baseline.

## Open Operational Risks (not blockers to this design)

- The application has no multi-node session store or distributed rate limiter; horizontal deployment requires a shared store or trusted gateway before launch.
- No production admin provisioning workflow is defined; the feature creates no public admin path.

## Complexity Tracking

No constitution violations are proposed. Bouncy Castle is needed for the selected Argon2id encoder; Caffeine is limited to bounded local throttling. No additional application module, service, repository abstraction layer, or deployment platform is introduced.
