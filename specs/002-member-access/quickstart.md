# Quickstart and Validation Guide: Member & Access (F-002)

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Contract**: [contracts/openapi.yaml](./contracts/openapi.yaml) | **Data model**: [data-model.md](./data-model.md)

**Status**: The functional checks and the F-002 dependency scan passed on 2026-12-03. The generated test reports are not cleared for sharing; see the privacy result below.

## Prerequisites

- Temurin JDK 25, the committed Maven Wrapper, and the verified Podman/Testcontainers setup described by [F-001 quickstart](../001-platform-foundation/quickstart.md).
- PostgreSQL 18 is reached through the configured database environment variables; never put credentials in the repository or command transcript.
- Do not place database credentials or API keys in the repository or command history.

## Start the backend

From `backend/`, set `BOOKWORM_DB_URL`, `BOOKWORM_DB_USER`, and `BOOKWORM_DB_PASSWORD` in the current PowerShell session, then run:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

**Observed**: PostgreSQL Testcontainers integration tests passed Flyway V2 migration from empty and existing V1 databases, and Hibernate validated the resulting schema. The application uses `ddl-auto: validate`; V1 is immutable and `flyway clean` is disabled.

The default session cookie is Secure, HttpOnly, and SameSite=Lax. The `local` profile disables Secure only for local HTTP; do not use that profile setting for a deployed HTTPS service.

## End-to-end scenarios

The following paths and payloads follow the implemented contract in [contracts/openapi.yaml](./contracts/openapi.yaml). Every unsafe request, including public registration and login, must carry the CSRF cookie/header pair.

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

### Session, CSRF, address, and admin boundaries

- Begin with `GET /api/v1/csrf` and retain the readable `XSRF-TOKEN` cookie. Send its value in `X-XSRF-TOKEN` for every POST, PATCH, PUT, or DELETE, including registration and login.
- On successful `POST /api/v1/auth/session`, retain the HttpOnly `JSESSIONID` cookie; it is not returned in JSON. Use it for `GET /api/v1/members/me` and the address operations. `POST /api/v1/auth/logout` requires CSRF and invalidates the session.
- Address routes are `GET/POST /api/v1/members/me/addresses`, `GET/PATCH/DELETE /api/v1/members/me/addresses/{addressId}`, and `PUT /api/v1/members/me/addresses/{addressId}/default`. The authenticated principal determines ownership. A foreign-owned address returns the same 404 Problem as an absent address; deleting the selected default does not choose a replacement.
- Public registration assigns CUSTOMER only. F-002 provides no public admin-creation or role-mutation route; a controlled, audited operator provisioning procedure must be separately defined before any administrator is deployed.

## Automated verification

Run from `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Observed**: the T021 run passed 313 tests; after T024–T026, the complete `clean verify` passed **320 tests, 0 failures, 0 errors, 0 skipped**. The T021 focused integration/security suite passed 87 tests; the additional convergence-specific test command passed 39 tests. Exact commands and results are in [tasks.md](./tasks.md).

The measured `MemberSessionIntegrationTest#savesAuthenticatedContextAndRotatesSessionId` flow—registration, authentication, and access to the member's own profile—took 1.225 seconds in the JUnit test case (under the 120-second SC-001 target). The enclosing Maven command took 30.999 seconds including build and test-context startup.

Dependency-Check 13.0.0 reported 0 vulnerabilities across 59 dependency entries in the [F-002 scan](./tasks.md#dependency-scan-follow-up). Gitleaks 8.30.1 previously reported two `generic-api-key` matches in test-only synthetic sentinel definitions, not credentials. Gitleaks found no secrets in the fresh Surefire reports, but a separate check found local-profile identifiers there. After the convergence build, Gitleaks again exited 0 while a literal path check found local-profile identifiers in 26 XML reports. Keep reports private; F-001 SC-008 remains open.
