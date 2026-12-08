# Research: Member & Access (F-002)

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)
**Status**: Implementation and primary verification complete; see [tasks.md](./tasks.md) for current convergence status.

## Decisions

### R-1: Account identifier and contact email

- **Decision**: Authenticate with a unique, case-insensitive username. Keep contact email optional and unverified; it is not a login or recovery identifier.
- **Rationale**: The user selected this model on 2026-12-03. OWASP's Authentication Cheat Sheet says email should be used as a username only when verified. The project has no email-delivery service, and email verification was explicitly outside the feature scope. A username avoids treating control of an unverified mailbox as account ownership and avoids adding an undeclared provider.
- **Alternatives considered**: Email/password with a new verification and delivery flow (better fit for common retail UX, but expands scope and adds an unavailable integration); email/password without verification (rejected because account registration could claim another person's mailbox).
- **Source**: [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html).

### R-2: Password policy and storage

- **Decision**: Enforce 15–128 Unicode code points without composition rules, trimming, or silent truncation. Use a code-point-aware boundary validator so Java validation matches the API's Unicode string-length contract. Use a DelegatingPasswordEncoder configured to write Argon2id hashes, with OWASP's minimum 19 MiB memory, 2 iterations, and parallelism 1. Spring Security's Argon2 encoder requires Bouncy Castle. The Boot 4.1.3 BOM does not manage `bcprov-jdk18on`, so pin 1.87 (the current Maven Central release when checked); the BOM manages Caffeine at 3.2.4, so use its managed version.
- **Rationale**: There is no MFA, so OWASP recommends a minimum of 15 characters and accepting at least 64. The 128-character cap is a documented request/compute bound while still exceeding the recommended minimum accepted length. Spring recommends adaptive one-way password encoders and a delegating format to permit future algorithm upgrades. Unknown usernames must follow the generic failure path; Spring's DAO authentication provider performs a dummy password check to reduce username-timing differences.
- **Alternatives considered**: bcrypt is acceptable for legacy hashes but has a 72-byte input limit; plain text/no-op encoding is prohibited. No existing F-001 account hashes need migration.
- **Sources**: [Spring Security Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html), [Spring Security DaoAuthenticationProvider](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/dao-authentication-provider.html), [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html), [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html), [Bouncy Castle Maven Central metadata](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/maven-metadata.xml).

### R-3: Cookie-backed authentication and CSRF

- **Decision**: Preserve the existing server-side servlet session and SPA CSRF cookie design. Add explicit session-context persistence, session-ID rotation on authentication, an explicit CSRF bootstrap response, and an authenticated POST logout that invalidates the session and clears context/CSRF state.
- **Rationale**: F-001 already configures `CsrfConfigurer::spa`, a readable `XSRF-TOKEN` cookie echoed in `X-XSRF-TOKEN`, deny-by-default authorization, and no redirect/basic/form login. The current platform tests exercise the real double-submit cookie pair. A bootstrap endpoint avoids requiring clients to make a doomed protected request merely to obtain a token. Custom JSON authentication must explicitly persist the `SecurityContext` when it is constructed outside Spring's standard authentication filter flow.
- **Session cookie**: Use HttpOnly, SameSite=Lax, and Secure outside local HTTP development. The session identifier remains an opaque cookie; it is never returned in JSON or logs.
- **Alternatives considered**: Stateless JWT (rejected; no need to introduce token refresh/revocation complexity) and form-login redirects (incompatible with the JSON API).
- **Sources**: [Spring Security Session Management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html), [Spring Security Logout](https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html), [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), [Spring Security Authorization](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html).

### R-4: Role, authority, and ownership model

- **Decision**: Model named roles and authorities explicitly; assign CUSTOMER only in public registration. Enable method security for use-case authorization. Derive member and address ownership from the authenticated principal, never from a caller-supplied owner ID. Return the same 404 shape for absent and foreign-owned address IDs.
- **Rationale**: The engineering standards call for role groupings over fine-grained authorities and ownership checks on every user-owned resource. The existing member module is a closed Spring Modulith module and the platform/contract modules are open. This design keeps authorization in services and preserves the boundary.
- **Admin provisioning**: No public admin creation or role-change endpoint. The operational path to provision an administrator remains outside F-002 and must be documented before any real admin deployment.
- **Sources**: [Spring Security Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html), [Spring Security Authorization Architecture](https://docs.spring.io/spring-security/reference/servlet/authorization/architecture.html), [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html), [OWASP IDOR Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html).

### R-5: Persistence and address default invariant

- **Decision**: Use a new forward-only Flyway V2 migration. Store normalized usernames with a unique constraint, use UUID IDs for member-owned addresses, index foreign keys, and enforce at most one default address per member with a PostgreSQL partial unique index.
- **Rationale**: The existing application uses Flyway only, Hibernate `ddl-auto: validate`, `open-in-view: false`, and PostgreSQL Testcontainers. Database constraints make the one-default invariant resilient to concurrent requests, while a service transaction coordinates setting the new default and clearing the old one.
- **Alternatives considered**: Editing V1, relying only on Java validation, or using a second schema mechanism are rejected. No schema rollback may delete member data.
- **Sources**: [Spring Boot Database Initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html), [PostgreSQL Constraints](https://www.postgresql.org/docs/current/ddl-constraints.html), [OWASP API1: Broken Object Level Authorization](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/).

### R-6: Login and registration throttling

- **Decision**: Use a bounded Caffeine-backed in-process fixed-window limiter keyed by the direct peer IP. Initial defaults: 5 failed sign-ins per 15 minutes and 5 registration attempts per hour; respond with the existing `TOO_MANY_REQUESTS` Problem code and `Retry-After`. Do not trust forwarded-address headers unless a trusted proxy is explicitly configured.
- **Rationale**: The engineering standards require throttling and note that Spring Security does not provide a built-in rate limiter. Caffeine supplies bounded, expiring local state without adding an external service. Limits are explicit initial policy values and should be checked against the documented happy path and local test scenarios.
- **Limit**: This protects one local process only. It is not a distributed credential-stuffing defense; production or multi-instance deployment needs a trusted gateway or shared limiter and a reviewed proxy trust configuration.
- **Alternatives considered**: A shared Redis/gateway limiter (adds infrastructure absent from this capstone) and an unbounded in-memory map (unsafe for resource consumption).
- **Sources**: [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html), [OWASP API4: Unrestricted Resource Consumption](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/), [Caffeine](https://github.com/ben-manes/caffeine).

### R-7: Contract-first interface

- **Decision**: Extend the canonical root `api/openapi.yaml` in the implementation phase, before controllers; draft the F-002 API in this feature's `contracts/openapi.yaml`. Reuse shared `Problem`, correlation headers, and standard response schemas, and preserve the verified OpenAPI 3.1.0 / 3.0-compatible subset.
- **Rationale**: The Maven build generates API interfaces/DTOs from the root contract and runs contract drift/conformance checks. The contract test suite rejects undocumented routes and operations without handlers.
- **Sources**: [OpenAPI Generator Spring generator](https://openapi-generator.tech/docs/generators/spring/), existing `backend/pom.xml` OpenAPI generation configuration and F-001 contract tests.

## Brownfield Baseline

- **Command** (run from `backend/`): `.\mvnw.cmd -B -ntp -o clean verify`
- **Observed**: `BUILD SUCCESS`; 270 tests, 0 failures, 0 errors, 0 skipped; Temurin Java 25.0.5.1 and PostgreSQL 18 Testcontainers via Podman.
- **Application code changed for F-002**: No.
- **Known baseline failures**: None observed in this run.
- **Future verification**: Re-run the same full command after implementation and record exact output in `tasks.md`; also run focused contract, security/session, ownership, migration, and limiter tests. An unrun check is not a pass.

## Existing Integration Constraints

- `SecurityConfig` has one local docs chain and one deny-by-default API chain; only `GET /api/v1/health` is public. Form login, HTTP Basic, and logout are disabled. The single `UserDetailsService` denies all accounts to prevent Boot's generated password.
- The API contract is OpenAPI 3.1.0 with a restricted 3.0-compatible subset, shared Problem responses, and `security: []` for explicitly public operations.
- `member` is already a closed Modulith module. Platform and generated contract are open modules.
- Flyway V1 is already applied in the baseline database; use V2. Hibernate validates schema and Open Session in View is off.
- F-001 architecture rules require constructor injection, no controller-to-repository/entity access, injected `Clock`, and no field injection.
- Test coverage must use PostgreSQL Testcontainers, never H2; keep the existing real CSRF-cookie helper rather than Spring's session-backed `csrf()` test shortcut.
