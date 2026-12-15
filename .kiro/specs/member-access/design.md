# Design Document

## Overview

Implement customer registration, username/password authentication, server-side sessions, role/authority checks, guest-versus-protected access, and member-owned delivery addresses in the existing Spring Boot modular monolith. Extend the OpenAPI contract first, persist member and address data with a forward-only Flyway migration, and preserve the platform's problem responses, CSRF, CORS, module boundaries, and PostgreSQL-only integration testing. Optional contact email is not an authentication or recovery identifier; no email-delivery dependency is introduced.

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-03 | **Spec**: [spec.md](requirements.md)

**Input**: F-002 Member & Access roadmap scope; user selected username/password with optional, unverified contact email.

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

## Constitution Check

*GATE: Evaluated before Phase 0; re-checked after Phase 1 design.*

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | [spec.md](requirements.md) defines user stories, testable FRs/SCs, edge cases, and explicit boundaries before any application code change. |
| II. Evidence-Based Brownfield Changes | PASS | Existing security, API, module, persistence, standards, and test patterns were inspected; the clean baseline passed. Existing health, error, CORS, CSRF, and deny-by-default behavior is preserved. |
| III. Verifiable Outcomes | Functional checks and dependency scan passed; report privacy remains open | Against the [F-001 baseline](#research), T021 initially recorded 313 passing tests, 87 in its focused run, and 1.225 seconds for registration through own-profile access (target: under 120 seconds). The convergence regression then passed all 320 tests; its focused T024–T026 suite passed 39 tests. The [Dependency-Check run](tasks.md#dependency-scan-follow-up) reported 0 vulnerabilities across 59 dependency entries. SC-008 remains open: current Surefire XML contains local-profile identifiers despite zero Gitleaks findings. |
| IV. Bounded Exploration | N/A | This is bounded delivery planning, not an exploratory prototype. |
| V. Explicit Review and Scope Control | PASS — IMPLEMENTATION APPROVED | The user approved the revised [tasks.md](tasks.md) and cross-artifact analysis for implementation and confirmed Ravindra as F-002 owner and required reviewer. This authorizes implementation only, not deployment or release. |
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

## Complexity Tracking

No constitution violations are proposed. Bouncy Castle is needed for the selected Argon2id encoder; Caffeine is limited to bounded local throttling. No additional application module, service, repository abstraction layer, or deployment platform is introduced.

## Research

### Research: Member & Access (F-002)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)
**Status**: Implementation and primary verification complete; see [tasks.md](tasks.md) for current convergence status.

#### Decisions

##### R-1: Account identifier and contact email

- **Decision**: Authenticate with a unique, case-insensitive username. Keep contact email optional and unverified; it is not a login or recovery identifier.
- **Rationale**: The user selected this model on 2026-12-03. OWASP's Authentication Cheat Sheet says email should be used as a username only when verified. The project has no email-delivery service, and email verification was explicitly outside the feature scope. A username avoids treating control of an unverified mailbox as account ownership and avoids adding an undeclared provider.
- **Alternatives considered**: Email/password with a new verification and delivery flow (better fit for common retail UX, but expands scope and adds an unavailable integration); email/password without verification (rejected because account registration could claim another person's mailbox).
- **Source**: [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html).

##### R-2: Password policy and storage

- **Decision**: Enforce 15–128 Unicode code points without composition rules, trimming, or silent truncation. Use a code-point-aware boundary validator so Java validation matches the API's Unicode string-length contract. Use a DelegatingPasswordEncoder configured to write Argon2id hashes, with OWASP's minimum 19 MiB memory, 2 iterations, and parallelism 1. Spring Security's Argon2 encoder requires Bouncy Castle. The Boot 4.1.3 BOM does not manage `bcprov-jdk18on`, so pin 1.87 (the current Maven Central release when checked); the BOM manages Caffeine at 3.2.4, so use its managed version.
- **Rationale**: There is no MFA, so OWASP recommends a minimum of 15 characters and accepting at least 64. The 128-character cap is a documented request/compute bound while still exceeding the recommended minimum accepted length. Spring recommends adaptive one-way password encoders and a delegating format to permit future algorithm upgrades. Unknown usernames must follow the generic failure path; Spring's DAO authentication provider performs a dummy password check to reduce username-timing differences.
- **Alternatives considered**: bcrypt is acceptable for legacy hashes but has a 72-byte input limit; plain text/no-op encoding is prohibited. No existing F-001 account hashes need migration.
- **Sources**: [Spring Security Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html), [Spring Security DaoAuthenticationProvider](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/dao-authentication-provider.html), [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html), [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html), [Bouncy Castle Maven Central metadata](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/maven-metadata.xml).

##### R-3: Cookie-backed authentication and CSRF

- **Decision**: Preserve the existing server-side servlet session and SPA CSRF cookie design. Add explicit session-context persistence, session-ID rotation on authentication, an explicit CSRF bootstrap response, and an authenticated POST logout that invalidates the session and clears context/CSRF state.
- **Rationale**: F-001 already configures `CsrfConfigurer::spa`, a readable `XSRF-TOKEN` cookie echoed in `X-XSRF-TOKEN`, deny-by-default authorization, and no redirect/basic/form login. The current platform tests exercise the real double-submit cookie pair. A bootstrap endpoint avoids requiring clients to make a doomed protected request merely to obtain a token. Custom JSON authentication must explicitly persist the `SecurityContext` when it is constructed outside Spring's standard authentication filter flow.
- **Session cookie**: Use HttpOnly, SameSite=Lax, and Secure outside local HTTP development. The session identifier remains an opaque cookie; it is never returned in JSON or logs.
- **Alternatives considered**: Stateless JWT (rejected; no need to introduce token refresh/revocation complexity) and form-login redirects (incompatible with the JSON API).
- **Sources**: [Spring Security Session Management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html), [Spring Security Logout](https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html), [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), [Spring Security Authorization](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html).

##### R-4: Role, authority, and ownership model

- **Decision**: Model named roles and authorities explicitly; assign CUSTOMER only in public registration. Enable method security for use-case authorization. Derive member and address ownership from the authenticated principal, never from a caller-supplied owner ID. Return the same 404 shape for absent and foreign-owned address IDs.
- **Rationale**: The engineering standards call for role groupings over fine-grained authorities and ownership checks on every user-owned resource. The existing member module is a closed Spring Modulith module and the platform/contract modules are open. This design keeps authorization in services and preserves the boundary.
- **Admin provisioning**: No public admin creation or role-change endpoint. The operational path to provision an administrator remains outside F-002 and must be documented before any real admin deployment.
- **Sources**: [Spring Security Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html), [Spring Security Authorization Architecture](https://docs.spring.io/spring-security/reference/servlet/authorization/architecture.html), [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html), [OWASP IDOR Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html).

##### R-5: Persistence and address default invariant

- **Decision**: Use a new forward-only Flyway V2 migration. Store normalized usernames with a unique constraint, use UUID IDs for member-owned addresses, index foreign keys, and enforce at most one default address per member with a PostgreSQL partial unique index.
- **Rationale**: The existing application uses Flyway only, Hibernate `ddl-auto: validate`, `open-in-view: false`, and PostgreSQL Testcontainers. Database constraints make the one-default invariant resilient to concurrent requests, while a service transaction coordinates setting the new default and clearing the old one.
- **Alternatives considered**: Editing V1, relying only on Java validation, or using a second schema mechanism are rejected. No schema rollback may delete member data.
- **Sources**: [Spring Boot Database Initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html), [PostgreSQL Constraints](https://www.postgresql.org/docs/current/ddl-constraints.html), [OWASP API1: Broken Object Level Authorization](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/).

##### R-6: Login and registration throttling

- **Decision**: Use a bounded Caffeine-backed in-process fixed-window limiter keyed by the direct peer IP. Initial defaults: 5 failed sign-ins per 15 minutes and 5 registration attempts per hour; respond with the existing `TOO_MANY_REQUESTS` Problem code and `Retry-After`. Do not trust forwarded-address headers unless a trusted proxy is explicitly configured.
- **Rationale**: The engineering standards require throttling and note that Spring Security does not provide a built-in rate limiter. Caffeine supplies bounded, expiring local state without adding an external service. Limits are explicit initial policy values and should be checked against the documented happy path and local test scenarios.
- **Limit**: This protects one local process only. It is not a distributed credential-stuffing defense; production or multi-instance deployment needs a trusted gateway or shared limiter and a reviewed proxy trust configuration.
- **Alternatives considered**: A shared Redis/gateway limiter (adds infrastructure absent from this capstone) and an unbounded in-memory map (unsafe for resource consumption).
- **Sources**: [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html), [OWASP API4: Unrestricted Resource Consumption](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/), [Caffeine](https://github.com/ben-manes/caffeine).

##### R-7: Contract-first interface

- **Decision**: Extend the canonical root `api/openapi.yaml` in the implementation phase, before controllers; draft the F-002 API in this feature's `contracts/openapi.yaml`. Reuse shared `Problem`, correlation headers, and standard response schemas, and preserve the verified OpenAPI 3.1.0 / 3.0-compatible subset.
- **Rationale**: The Maven build generates API interfaces/DTOs from the root contract and runs contract drift/conformance checks. The contract test suite rejects undocumented routes and operations without handlers.
- **Sources**: [OpenAPI Generator Spring generator](https://openapi-generator.tech/docs/generators/spring/), existing `backend/pom.xml` OpenAPI generation configuration and F-001 contract tests.

#### Brownfield Baseline

- **Command** (run from `backend/`): `.\mvnw.cmd -B -ntp -o clean verify`
- **Observed**: `BUILD SUCCESS`; 270 tests, 0 failures, 0 errors, 0 skipped; Temurin Java 25.0.5.1 and PostgreSQL 18 Testcontainers via Podman.
- **Application code changed for F-002**: No.
- **Known baseline failures**: None observed in this run.
- **Future verification**: Re-run the same full command after implementation and record exact output in `tasks.md`; also run focused contract, security/session, ownership, migration, and limiter tests. An unrun check is not a pass.

#### Existing Integration Constraints

- `SecurityConfig` has one local docs chain and one deny-by-default API chain; only `GET /api/v1/health` is public. Form login, HTTP Basic, and logout are disabled. The single `UserDetailsService` denies all accounts to prevent Boot's generated password.
- The API contract is OpenAPI 3.1.0 with a restricted 3.0-compatible subset, shared Problem responses, and `security: []` for explicitly public operations.
- `member` is already a closed Modulith module. Platform and generated contract are open modules.
- Flyway V1 is already applied in the baseline database; use V2. Hibernate validates schema and Open Session in View is off.
- F-001 architecture rules require constructor injection, no controller-to-repository/entity access, injected `Clock`, and no field injection.
- Test coverage must use PostgreSQL Testcontainers, never H2; keep the existing real CSRF-cookie helper rather than Spring's session-backed `csrf()` test shortcut.

## Data Models

### Data Model Proposal: Member & Access (F-002)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)
**Review status**: User manually reviewed and approved for task generation on 2026-12-03, then separately approved implementation after task/analysis review.

This is the required manual data-model deliverable for the capstone. The user reviewed and approved the entities, fields, ownership rules, and relationships for task generation, then separately approved implementation after the task list and cross-artifact analysis were reviewed.

#### 1. Member account

**Table**: `member_account`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Generated server-side; never accepted from registration. |
| `username` | varchar(32), not null, unique | Canonical lowercase ASCII form; input length 3–32; characters `[A-Za-z0-9._-]`; first and last characters alphanumeric. The unique constraint applies to the canonical value. |
| `contact_email` | varchar(254), nullable | Syntactically validated contact only; not unique, not verified, not usable for login/recovery. |
| `password_hash` | varchar(255), not null | DelegatingPasswordEncoder Argon2id representation only; never returned or logged. |
| `status` | enum/check: `ACTIVE`, `DISABLED` | Public registration creates `ACTIVE`; status is not client-settable. |
| `created_at` | timestamptz, not null | From injected `Clock`; UTC instant. |
| `updated_at` | timestamptz, not null | Updated by application use cases using injected `Clock`. |

**Validation and invariants**

- Registration canonicalizes username for case-insensitive uniqueness before persistence; database uniqueness is authoritative for concurrent registrations.
- Password is 15–128 Unicode code points. Preserve all supplied characters, including leading/trailing whitespace; do not silently truncate or normalize.
- Registration always assigns `CUSTOMER`; no caller-supplied role, authorities, status, owner, or hash fields are accepted.
- A contact email can be shared by multiple accounts. It cannot be treated as verified identity.

#### 2. Role and authority

**Tables**: `member_role`, `member_authority`, `member_role_authority`, `member_account_role`

| Entity/table | Fields / constraints |
|---|---|
| `member_role` | `code` primary key (`CUSTOMER`, `ADMIN`); stable role name. |
| `member_authority` | `code` primary key; the defined authorities are `member:read`, `address:manage`, and `member:admin`. |
| `member_role_authority` | Foreign keys `role_code`, `authority_code`; composite primary key. |
| `member_account_role` | Foreign keys `member_id`, `role_code`; composite primary key; index `member_id`. |

**Rules**

- Seed role/authority definitions with the forward migration. `CUSTOMER` is the only role assigned by public registration.
- Enforce permissions at service/use-case boundaries with Spring method security; HTTP route rules are an additional layer, not a replacement.
- Map `CUSTOMER` to `member:read` and `address:manage`; map `ADMIN` to those authorities plus `member:admin`.
- Require `member:read` for the authenticated member's own profile and `address:manage` for address operations. These authorities do not bypass principal-derived ownership checks.
- `member:admin` is reserved for controlled administrative capabilities; no administrative operation or public provisioning endpoint is introduced by F-002.
- No public role mutation or admin bootstrap endpoint is in scope. Administrator provisioning and audit controls remain an operational prerequisite before a real admin deployment.
- Guest is the absence of an authenticated member, not a persisted role/account.

#### 3. Delivery address

**Table**: `member_address`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Generated by server. |
| `member_id` | UUID, not null, FK to `member_account.id` | Owner always derived from authenticated principal. Index this FK. |
| `recipient_name` | varchar(120), not null | Trimmed as address data, unlike passwords. |
| `contact_phone` | varchar(32), not null | Contact value; no phone verification in scope. |
| `address_line_1` | varchar(200), not null | Primary street/building details. |
| `address_line_2` | varchar(200), nullable | Optional secondary details. |
| `locality` | varchar(120), not null | City/locality. |
| `region` | varchar(120), not null | State/province/region. |
| `postal_code` | varchar(32), not null | Internationally variable format; do not assume numeric-only. |
| `country_code` | char(2), not null | Uppercase ISO 3166-1 alpha-2 code. |
| `label` | varchar(60), nullable | Optional user-facing label. |
| `is_default` | boolean, not null, default false | At most one true row per member. |
| `created_at` | timestamptz, not null | From injected `Clock`. |
| `updated_at` | timestamptz, not null | From injected `Clock`. |

**Validation and invariants**

- Enforce at most one default using a PostgreSQL partial unique index on `member_id WHERE is_default`.
- Changing the default is one service-owned transaction: clear the prior default, set the selected owned row, and rely on the unique index for concurrent safety.
- Deleting the default does not automatically select another address. The member may have zero defaults.
- Foreign member IDs are never accepted in request bodies. A foreign-owned address is indistinguishable from an absent address at the API boundary.
- Address text has explicit maximum lengths; request schemas reject unknown properties and client-supplied ID, owner, timestamps, role, or status.
- Use LAZY associations and DTO projections; no entity crosses a web/controller boundary.

#### 4. Authentication session

No member-owned session table is proposed. Spring Security uses the server-side servlet session and an opaque `JSESSIONID` cookie; session state is invalidated on logout and expiry. The browser separately receives the readable `XSRF-TOKEN` CSRF cookie and echoes it in `X-XSRF-TOKEN` for state-changing requests.

The current deployment is one application process. Session persistence across process restarts or sharing across multiple instances is outside this feature; a future horizontal deployment must introduce a shared session store and a reviewed cookie/proxy policy.

#### 5. Relationships and migration

```text
member_account 1 ─── * member_account_role * ─── 1 member_role
member_role    1 ─── * member_role_authority * ─── 1 member_authority
member_account 1 ─── * member_address
```

- Add a new `V2__member_access.sql` after the existing immutable V1 migration.
- Use explicit PKs, FKs, `NOT NULL`, checks, and unique indexes. Keep `ddl-auto: validate`, `open-in-view: false`, and Flyway as the only schema mechanism.
- Test migration from an empty PostgreSQL database and from the F-001 V1 schema; verify a second startup is a no-op, Hibernate validation passes, and application rollback does not delete new member data.
- Implemented in `backend/src/main/resources/db/migration/V2__member_access.sql`. PostgreSQL Testcontainers verification covers migration from an empty database and the existing F-001 V1 schema, a no-op second startup, Hibernate schema validation, seeded roles/authorities, and the partial unique default-address index. See T004–T005 in [tasks.md](tasks.md) for recorded results.

## Interfaces

### specs/002-member-access/contracts/openapi.yaml

Referenced by path only: 714 lines, over the 200-line limit.

## Testing Strategy

### Quickstart and Validation Guide: Member & Access (F-002)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md) | **Contract**: [contracts/openapi.yaml](#interfaces) | **Data model**: [data-model.md](#data-models)

**Status**: The functional checks and the F-002 dependency scan passed on 2026-12-03. The generated test reports are not cleared for sharing; see the privacy result below.

#### Prerequisites

- Temurin JDK 25, the committed Maven Wrapper, and the verified Podman/Testcontainers setup described by [F-001 quickstart](../../../specs/001-platform-foundation/quickstart.md).
- PostgreSQL 18 is reached through the configured database environment variables; never put credentials in the repository or command transcript.
- Do not place database credentials or API keys in the repository or command history.

#### Start the backend

From `backend/`, set `BOOKWORM_DB_URL`, `BOOKWORM_DB_USER`, and `BOOKWORM_DB_PASSWORD` in the current PowerShell session, then run:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

**Observed**: PostgreSQL Testcontainers integration tests passed Flyway V2 migration from empty and existing V1 databases, and Hibernate validated the resulting schema. The application uses `ddl-auto: validate`; V1 is immutable and `flyway clean` is disabled.

The default session cookie is Secure, HttpOnly, and SameSite=Lax. The `local` profile disables Secure only for local HTTP; do not use that profile setting for a deployed HTTPS service.

#### End-to-end scenarios

The following paths and payloads follow the implemented contract in [contracts/openapi.yaml](#interfaces). Every unsafe request, including public registration and login, must carry the CSRF cookie/header pair.

| Scenario | Procedure | Expected result |
|---|---|---|
| Bootstrap CSRF and register (FR-001, FR-005, FR-010) | `GET /api/v1/csrf`; retain `XSRF-TOKEN`; `POST /api/v1/members` with username, 15–128 code-point password, and optional contact email | 204 with readable CSRF cookie; registration returns 201 and a member profile only. No password/hash, role, owner, or session token is returned. |
| Duplicate/case variant (FR-001) | Register the same username with different letter casing | Conflict response; one account remains. Reusing an optional contact email is allowed. |
| Login and own profile (FR-002, FR-003) | Bootstrap CSRF; `POST /api/v1/auth/session`; retain session cookie; `GET /api/v1/members/me` | Login succeeds for correct credentials and profile is the authenticated member. Unknown username and wrong password have the same generic 401 shape. |
| Logout and session invalidation (FR-002, FR-011) | Bootstrap CSRF; `POST /api/v1/auth/logout`; then call `/api/v1/members/me` with the old session | Logout returns 204; subsequent request is unauthenticated. No redirect or reusable session credential is returned. |
| Role and guest boundaries (FR-004–FR-006) | Call a protected member route anonymously; attempt to submit role/status/owner properties; exercise an authorized administrator fixture | Anonymous call is a standard 401 Problem; unknown writable properties are rejected; public registration can never assign ADMIN. |
| Address ownership and defaults (FR-007–FR-009) | As two members, create/list/update/delete addresses; select and delete a default; use one member's address ID as the other | Owners can manage their addresses; the foreign ID returns the same 404 as an absent ID; at most one default exists and deleting it leaves none. |
| CSRF and throttling (FR-011–FR-012) | Repeat unsafe requests without/mismatching the token; exceed the configured login or registration limit | CSRF failures are 403 Problems; throttled requests are 429 `TOO_MANY_REQUESTS` with `Retry-After`, without account-existence detail. |
| Persistence and compatibility (FR-013) | Start twice from an empty DB and once from an existing F-001 V1 DB; inspect migration/schema via tests | First start applies V2, second does not; the F-001 schema and health behavior remain intact. |

##### Session, CSRF, address, and admin boundaries

- Begin with `GET /api/v1/csrf` and retain the readable `XSRF-TOKEN` cookie. Send its value in `X-XSRF-TOKEN` for every POST, PATCH, PUT, or DELETE, including registration and login.
- On successful `POST /api/v1/auth/session`, retain the HttpOnly `JSESSIONID` cookie; it is not returned in JSON. Use it for `GET /api/v1/members/me` and the address operations. `POST /api/v1/auth/logout` requires CSRF and invalidates the session.
- Address routes are `GET/POST /api/v1/members/me/addresses`, `GET/PATCH/DELETE /api/v1/members/me/addresses/{addressId}`, and `PUT /api/v1/members/me/addresses/{addressId}/default`. The authenticated principal determines ownership. A foreign-owned address returns the same 404 Problem as an absent address; deleting the selected default does not choose a replacement.
- Public registration assigns CUSTOMER only. F-002 provides no public admin-creation or role-mutation route; a controlled, audited operator provisioning procedure must be separately defined before any administrator is deployed.

#### Automated verification

Run from `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Observed**: the T021 run passed 313 tests; after T024–T026, the complete `clean verify` passed **320 tests, 0 failures, 0 errors, 0 skipped**. The T021 focused integration/security suite passed 87 tests; the additional convergence-specific test command passed 39 tests. Exact commands and results are in [tasks.md](tasks.md).

The measured `MemberSessionIntegrationTest#savesAuthenticatedContextAndRotatesSessionId` flow—registration, authentication, and access to the member's own profile—took 1.225 seconds in the JUnit test case (under the 120-second SC-001 target). The enclosing Maven command took 30.999 seconds including build and test-context startup.

Dependency-Check 13.0.0 reported 0 vulnerabilities across 59 dependency entries in the [F-002 scan](tasks.md#dependency-scan-follow-up). Gitleaks 8.30.1 previously reported two `generic-api-key` matches in test-only synthetic sentinel definitions, not credentials. Gitleaks found no secrets in the fresh Surefire reports, but a separate check found local-profile identifiers there. After the convergence build, Gitleaks again exited 0 while a literal path check found local-profile identifiers in 26 XML reports. Keep reports private; F-001 SC-008 remains open.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Member & Access

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-03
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

- Username/password is the selected authentication model; optional contact email is not verified or used to sign in.
- The user manually reviewed and approved the saved-address data model and plan for task generation on 2026-12-03; implementation remains subject to its own approval gate.
- Confirm F-002's specification owner and required reviewers at the specification approval gate.

## Unmapped Content

### Design Decisions

1. **Identity**: Use a canonical, case-insensitive username as the only login identifier. Optional contact email is not unique, verified, used for authentication, or used for recovery. This avoids claiming mailbox ownership without an email-delivery/verification service.
2. **Password**: Enforce 15–128 Unicode code points with a code-point-aware boundary validator (generated DTO `@Size` alone may count UTF-16 code units), preserve supplied whitespace, and apply no composition rules. Store only an Argon2id hash through a DelegatingPasswordEncoder; target OWASP's documented minimum parameters (19 MiB memory, 2 iterations, parallelism 1). Add Bouncy Castle only after confirming the supported artifact/version and dependency convergence.
3. **Authentication**: Use Spring Security's DaoAuthenticationProvider/UserDetailsService with generic invalid-credential failures and a dummy-hash path for unknown usernames. Replace the existing deny-all user lookup without allowing Boot's generated-user auto-configuration.
4. **Session and CSRF**: Keep server-side servlet sessions and the existing SPA cookie-CSRF protection. Add a public, safe CSRF bootstrap operation so browser clients can obtain the readable CSRF cookie before login. Save the authenticated SecurityContext through an explicit SecurityContextRepository; rotate the session identifier on authentication; logout is an authenticated POST that invalidates the session and clears context/CSRF state. Cookie is HttpOnly, SameSite=Lax, and Secure outside local HTTP development.
5. **Authorization**: Enable method security. Map CUSTOMER to `member:read` and `address:manage`; map ADMIN to those authorities plus `member:admin`. Require `member:read` for the authenticated member's own profile and `address:manage` for address operations; neither authority bypasses principal-derived ownership checks. Registration assigns CUSTOMER only. `member:admin` is reserved because no administrative operation is in F-002. No public role mutation or admin-provisioning endpoint is added; operational admin provisioning remains a documented pre-deployment follow-up.
6. **Persistence**: Add a forward-only V2 migration for member, role/authority, and address tables. Use UUID resource IDs, normalized unique usernames, database foreign keys/indexes, and a PostgreSQL partial unique index enforcing at most one default address per member. Address deletion does not silently choose another default.
7. **Throttling**: Use a bounded Caffeine-backed, process-local limiter keyed by direct peer IP, with proposed defaults of 5 failed sign-ins per 15 minutes and 5 registration attempts per hour; return the shared 429 Problem response and `Retry-After`. Do not trust forwarded IP headers without an explicitly configured trusted proxy. This is a single-instance capstone control, not a distributed production limiter.
8. **Contracts and errors**: Reuse the current OpenAPI 3.1.0, 3.0-compatible subset and shared Problem schema. Add stable invalid-credentials and conflict codes; keep all new operation responses correlated. Inaccessible foreign addresses return the same not-found shape as absent addresses.
9. **Compatibility and rollback**: V2 is additive; never edit V1. Verify fresh and existing F-001 databases, restart/idempotent migration behavior, and schema validation. Roll back application code by redeploying the prior version; do not drop member data or run Flyway clean. A data-destructive rollback would require a separately reviewed migration and backup plan.

### Implementation Sequence

1. Finalize and validate OpenAPI operations/schemas and stable error codes in canonical `api/openapi.yaml` before schema or application implementation.
2. Add V2 schema and constraints; verify migration, Hibernate validation, and upgrade from the current F-001 schema on disposable PostgreSQL 18.
3. Write and run the registration/profile, session, and throttling acceptance tests; implement member registration, canonical username lookup, password encoding, role/authority loading, profile read, and session integration against those tests.
4. Write and run access-boundary tests; enable method security, protect the real profile use case with `member:read`, and verify CUSTOMER/ADMIN authority assignment without introducing an admin endpoint.
5. Write and run address acceptance tests; implement address CRUD/default selection with `address:manage`, principal-derived ownership, recipient-name trimming, and database-backed uniqueness.
6. Run focused tests and the complete existing `.\mvnw.cmd -B -ntp -o clean verify`; complete contract-conformance, security/CSRF/session, cross-member, concurrency/default, rate-limit, migration, and module-boundary verification; run the configured security scan when dependencies/network permit; and record the actual duration of the SC-001 happy-path demonstration.
7. Update the quickstart and directly related runbook/API documentation using the observed verification results; record exact commands, outcomes, failures, and checks not run, and compare regression results to the passing baseline.

### Open Operational Risks (not blockers to this design)

- The application has no multi-node session store or distributed rate limiter; horizontal deployment requires a shared store or trusted gateway before launch.
- No production admin provisioning workflow is defined; the feature creates no public admin path.
