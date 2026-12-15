# Implementation Plan

## Phase 1: Setup

- [x] T001 Confirm the F-002 specification owner and required reviewers with the project stakeholders, then record only confirmed names and confirmation details in `specs/002-member-access/spec.md`; do not infer that F-001 reviewers apply. Confirmed by the user in this conversation: Ravindra is both owner and required reviewer.
- [x] T002 [P] Add Bouncy Castle for Spring Security Argon2id and Caffeine for bounded in-process throttling in `backend/pom.xml`; use Boot-managed versions where available, explicitly review/pin otherwise, and verify Maven dependency convergence. Boot 4.1.3 manages Caffeine; Bouncy Castle 1.87 is explicitly pinned.
- [x] T003 [P] Extend and validate the complete F-002 API contract in `api/openapi.yaml` before schema or application implementation: session-cookie scheme; `GET /api/v1/csrf`; `POST /api/v1/members`; `POST /api/v1/auth/session`; `POST /api/v1/auth/logout`; `GET /api/v1/members/me`; `GET`/`POST /api/v1/members/me/addresses`; `GET`/`PATCH`/`DELETE /api/v1/members/me/addresses/{addressId}`; and `PUT /api/v1/members/me/addresses/{addressId}/default`. Define explicit address DTO schemas and stable `INVALID_CREDENTIALS`/`RESOURCE_CONFLICT` error codes. Declare explicitly public operations with `security: []`, retain shared Problem/correlation responses, reject unknown/client-owned fields, document CSRF on unsafe requests, and update the public-operation sweeps in `ContractConformanceTest.java` and `ContractConformanceSliceTest.java`. Validated by `ContractValidityTest`, response-shape tests, and public-operation contract assertions.

## Phase 2: Foundational

- [x] T004 Add the forward-only `V2__member_access.sql` migration in `backend/src/main/resources/db/migration/V2__member_access.sql`. Implement `member_account.id` as UUID primary key; `username` as varchar(32), not null, unique, canonical lowercase ASCII, 3–32 characters from `[A-Za-z0-9._-]`, beginning and ending alphanumeric; `contact_email` as varchar(254), nullable, non-unique; `password_hash` as varchar(255), not null; `status` as `ACTIVE` or `DISABLED`; and `created_at`/`updated_at` as timestamptz, not null. Create the four role/authority tables and composite keys from [data-model.md](./data-model.md). Create `member_address` with UUID ID; UUID `member_id` FK; required `recipient_name` varchar(120), `contact_phone` varchar(32), `address_line_1` varchar(200), `locality` varchar(120), `region` varchar(120), `postal_code` varchar(32), and uppercase two-character ISO country code; nullable `address_line_2` varchar(200) and `label` varchar(60); `is_default` boolean not null default false; and non-null timestamptz creation/update fields. Index the member FK and add a PostgreSQL partial unique index on `member_id WHERE is_default`. Seed CUSTOMER with `member:read` and `address:manage`, and ADMIN with those authorities plus `member:admin`; registration must not create ADMIN membership.
- [x] T005 Extend the empty-database regression in `backend/src/test/java/com/bookworm/persistence/MigrationFromEmptyTest.java` and add PostgreSQL Testcontainers coverage in `backend/src/test/java/com/bookworm/persistence/MemberAccessMigrationTest.java` for an existing F-001 V1 database; verify V2 applies once, a second startup is a no-op, Hibernate schema validation succeeds, role/authority seeds and the partial unique default index exist, and no existing V1 migration is modified. Verified with the PostgreSQL 18.7 Testcontainers run: all 3 migration tests passed.

**Checkpoint**: Do not begin implementation until T001 is resolved and the user approves these tasks plus the analysis. After that gate, complete T003–T005 before starting user-story implementation.

## Phase 3: User Story 1 - Register and manage a member account (Priority: P1) - MVP

**Goal**: Register a customer, authenticate with username/password, read the authenticated member's own profile, and invalidate authentication on logout.

**Independent Test**: Register one valid username, sign in, read the member's own profile, sign out, then verify the old session no longer accesses the protected profile. Verify duplicate/case-variant usernames fail, unknown username and wrong password have the same generic response, CSRF is required, and no password/hash/session credential is returned or logged.

### Tests for User Story 1

- [x] T006 [P] [US1] Write registration and profile acceptance tests in `backend/src/test/java/com/bookworm/member/MemberRegistrationIntegrationTest.java` before implementation; cover case-insensitive username uniqueness, optional non-unique contact email, invalid username/email, 15–128 Unicode code points, preserved leading/trailing password whitespace, server-assigned CUSTOMER role, rejected/ineffective client role/owner fields, and response/log secret exclusion. Ran with implementation absent; all 10 assertions failed at the expected protected/unimplemented registration route (401).
  _Requirements: 1_
- [x] T007 [P] [US1] Write session and authentication tests in `backend/src/test/java/com/bookworm/member/MemberSessionIntegrationTest.java` before implementation; cover correct login, identical generic responses for unknown username/wrong password, a saved server-side SecurityContext, session-ID rotation, CSRF on login/logout, logout invalidation, expiry behavior, and no redirects or session secrets in JSON/logs. Ran with implementation absent; all 6 tests failed at the expected protected/unimplemented routes (401).
  _Requirements: 1_
- [x] T008 [P] [US1] Write throttling tests in `backend/src/test/java/com/bookworm/member/MemberAuthenticationRateLimitTest.java` before implementation; cover 5 failed sign-ins per 15-minute window and 5 registration attempts per hour per direct peer IP, `429 TOO_MANY_REQUESTS`, `Retry-After`, reset/expiry, bounded cache behavior, and no trust in forwarded-address headers by default. Ran all 3 tests before implementation; they failed at the expected missing allowlisted routes, limiter responses, and cache bean.
  _Requirements: 1_

### Implementation for User Story 1

- [x] T009 [US1] Implement account/role/authority persistence types under `backend/src/main/java/com/bookworm/member/account/`. Preserve the data-model constraints: `id` UUID primary key; `username` varchar(32), not null, unique and canonical lowercase ASCII with 3–32 valid characters; nullable, non-unique `contact_email` varchar(254); non-null Argon2id `password_hash` varchar(255); `status` limited to `ACTIVE`/`DISABLED`; and non-null `created_at`/`updated_at` timestamptz. Model `member_role.code` and `member_authority.code` as primary keys; both join tables use their declared foreign keys and composite primary keys; index the `member_id` foreign key. Verified entity/table mappings via `MemberAccessMigrationTest` on PostgreSQL 18.7 with Hibernate schema validation enabled.
  _Requirements: 1_
- [x] T010 [US1] Implement the member repository, canonical username lookup, code-point-aware password boundary validation, Argon2id DelegatingPasswordEncoder, and persisted-authority UserDetailsService in `backend/src/main/java/com/bookworm/member/account/`. Preserve all password characters; enforce 15–128 Unicode code points without composition rules or truncation; use the approved Argon2id minimum of 19 MiB memory, 2 iterations, and parallelism 1; keep Boot's generated-user auto-configuration disabled; and use the same dummy-hash failure path for unknown usernames. Verified via `MemberPasswordConfigurationTest`, `MemberAccountUserDetailsServiceTest`, and PostgreSQL Hibernate validation; 5 tests passed.
  _Requirements: 1_
- [x] T011 [US1] Implement registration and current-member profile use cases in `backend/src/main/java/com/bookworm/member/account/MemberRegistrationService.java` and `backend/src/main/java/com/bookworm/member/account/MemberProfileService.java`, then implement their generated API operations in `backend/src/main/java/com/bookworm/member/web/MemberController.java`. Map duplicate usernames to a safe `ResourceConflictException` handled by `backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java`; add fixed `INVALID_CREDENTIALS`/`RESOURCE_CONFLICT` status and title mappings in `backend/src/main/java/com/bookworm/platform/error/ProblemFactory.java` and verify them in `backend/src/test/java/com/bookworm/platform/error/ProblemFactoryTest.java`. Assign CUSTOMER only on the server, handle concurrent duplicate usernames through the database constraint, derive the profile identity from the authenticated principal, and never return hashes, roles writable by the client, or secrets. Verified by `MemberRegistrationIntegrationTest` (10 tests) and `ProblemFactoryTest` (38 tests).
  _Requirements: 1_
- [x] T012 [US1] Implement CSRF bootstrap, JSON login, and logout in `backend/src/main/java/com/bookworm/member/web/AuthenticationController.java` and integrate them in `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java`. Persist the SecurityContext explicitly, rotate the session ID on login, preserve `CsrfConfigurer::spa`, require CSRF on all unsafe operations, return generic credential failures, and make logout invalidate the session and clear context/CSRF state. Set the session cookie HttpOnly and SameSite=Lax, Secure outside local HTTP, without adding form-login or HTTP Basic redirects. Verified by `MemberSessionIntegrationTest` (6 tests) and `SecurityDenyByDefaultTest` (13 tests).
  _Requirements: 1_
- [x] T013 [US1] Implement the bounded Caffeine-backed login/registration limiter in `backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java`. Apply the tested per-IP limits from T008 using the direct peer address, injected time/ticker behavior, bounded cache, and the existing Problem writer; return `Retry-After`, do not log usernames/passwords/tokens, and do not trust forwarded IP headers without configured proxy trust. Verified by `MemberAuthenticationRateLimitTest` (3 tests), including expiry, Retry-After, direct peer handling, and cache bound.
  _Requirements: 1_

**Checkpoint**: User Story 1 can be demonstrated without address management or catalog behavior.

## Phase 4: User Story 2 - Browse as a guest and enforce access roles (Priority: P1)

**Goal**: Keep public operations explicitly allowlisted, deny anonymous access to member data, and enforce assigned roles/authorities without public privilege escalation.

**Independent Test**: Exercise health, CSRF bootstrap, registration, and login anonymously; verify anonymous profile/address requests receive the standard 401 Problem. Verify a CUSTOMER cannot satisfy an ADMIN-only test policy, an authorized ADMIN fixture can, and public registration never grants ADMIN.

- [x] T014 [US2] Write access-boundary tests in `backend/src/test/java/com/bookworm/member/MemberAccessControlTest.java` before the authorization implementation; verify the exact public allowlist, anonymous denial/no redirect, that `MemberProfileService.getCurrentMember()` rejects a principal without `member:read`, and that a test-only secured probe rejects CUSTOMER but accepts ADMIN for the reserved `member:admin` authority. Verify role/status/owner fields cannot grant privilege. Ran before authorization: 4 tests, with the two method-security assertions failing as expected; after T015 all 4 passed.
  _Requirements: 2_
- [x] T015 [US2] Enable method security and implement the member authorization policy in `backend/src/main/java/com/bookworm/member/security/MemberAuthorizationConfiguration.java`; apply `member:read` to `MemberProfileService.getCurrentMember()` and use the role-to-authority mapping in [data-model.md](./data-model.md). `member:admin` remains reserved because F-002 adds no administrative operation. Do not add a public admin-provisioning or role-mutation endpoint. Verified with `MemberAccessControlTest` (4 passed) and `MemberSessionIntegrationTest` (6 passed).
  _Requirements: 2_

**Checkpoint**: Guest/public behavior and authority checks pass without granting cross-member access.

## Phase 5: User Story 3 - Save and manage delivery addresses (Priority: P2)

**Goal**: Let a signed-in member manage multiple addresses, select at most one default, and never view or change another member's address.

**Independent Test**: As two distinct members, create/list/update/delete addresses, select and delete a default, and attempt cross-member reads/updates/deletes. The foreign address ID must return the same 404 shape as an absent ID; deleting a default leaves no default unless the member selects another.

- [x] T016 [US3] Add address-specific contract conformance assertions to `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` before address implementation; verify the generated operations and canonical contract for owner-scoped address CRUD/default selection, `additionalProperties: false`, rejected client-owned fields, CSRF/auth requirements, correlated RFC 9457 responses, and identical 404 shapes for absent and foreign-owned addresses. Targeted `ContractConformanceTest#addressContractEnforcesOwnershipBoundaries` passed.
  _Requirements: 3_
- [x] T017 [US3] Write address MVC and PostgreSQL integration tests in `backend/src/test/java/com/bookworm/member/MemberAddressIntegrationTest.java` before implementation; cover owner-scoped CRUD, identical 404 for foreign/absent IDs, at least five addresses, default selection and deletion behavior, required/optional validation, forbidden client fields, trimming `recipient_name` while preserving password whitespace, and concurrent default changes against the unique index. Expected-red run compiled and executed all four test methods; each failed because the not-yet-implemented address POST route returned 404.
  _Requirements: 3_
- [x] T018 [US3] Implement the address entity and repository in `backend/src/main/java/com/bookworm/member/address/`. Preserve the data-model fields exactly: UUID `id`; non-null UUID `member_id` FK; non-null `recipient_name` varchar(120), `contact_phone` varchar(32), `address_line_1` varchar(200), `locality` varchar(120), `region` varchar(120), `postal_code` varchar(32), and uppercase ISO 3166-1 alpha-2 `country_code` char(2); nullable `address_line_2` varchar(200) and `label` varchar(60); non-null `is_default` boolean default false; and non-null `created_at`/`updated_at` timestamptz. Use LAZY associations, index the FK, and do not expose entities to web code. Hibernate schema validation and address integration tests passed.
  _Requirements: 3_
- [x] T019 [US3] Implement transactional address use cases in `backend/src/main/java/com/bookworm/member/address/MemberAddressService.java`; require `address:manage`, derive `member_id` from the authenticated principal, scope every query and mutation by that owner, trim `recipient_name` as specified in [data-model.md](./data-model.md), return not-found for absent or foreign IDs, clear/set defaults atomically under the partial unique index, allow zero defaults, and do not auto-select a replacement when the default is deleted. Use injected Clock for timestamps. Owner-isolation, deletion, and concurrent-default integration scenarios passed.
  _Requirements: 3_
- [x] T020 [US3] Implement the generated address API operations in `backend/src/main/java/com/bookworm/member/web/MemberAddressController.java`, mapping explicit DTOs to service calls and preserving validation/Problem behavior. Reject writes to ID, owner, default, role, status, and timestamp fields; keep controller code free of repository/entity access. Contract conformance and architecture checks passed.
  _Requirements: 3_

**Checkpoint**: All address acceptance scenarios pass for owners and cross-member attempts.

## Phase 6: Polish and Cross-Cutting Verification

- [x] T021 Run focused member/security/migration tests and `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`; run the configured dependency/secret scans when prerequisites permit; execute the documented SC-001 flow with a timer and record the actual duration; run `graphify update .` after code changes; record exact commands, results, failures, and checks not run in this file's verification table and re-run any failed checks. Full verification passed (313 tests); targeted integration/security suite passed (87 tests); migration tests passed; the registration-to-profile JUnit flow took 1.225 seconds; source Gitleaks found two reviewed test-only sentinels and the Surefire-report scan found none. Dependency-Check was not rerun because `NVD_API_KEY` was absent from the environment.
- [x] T022 Updated `specs/002-member-access/quickstart.md` and `docs/runbook.md` with the implemented endpoint flow, CSRF/session handling, safe local configuration, migration behavior, admin-provisioning limitation, and observed SC-001 duration and T021 verification outcomes. At T022 the dependency scan was still pending and one Surefire XML contained two local-profile identifier occurrences. `git diff --check` passed. See the [subsequent scan](#dependency-scan-follow-up) for current evidence.

## Phase 7: Convergence

- [x] T023 Reconciled [the plan's Constitution Check](./plan.md#constitution-check) with T021 evidence, then refreshed its evidence after the convergence regression and F-002 dependency scan. SC-008 remains explicitly open.

## Phase 8: Convergence

- [x] T024 Narrowed registration conflict translation to the named `uq_member_account_username` database constraint and removed the global `DataIntegrityViolationException`-to-409 mapping. Concurrent case-variant registration produced one account, one success and one safe conflict; focused service tests cover the username-constraint race and propagation of unrelated constraints. Problem-format and sanitized-log tests confirm unrelated integrity errors return the standard generic 500. FR-013 / T011.
- [x] T025 Address writes now validate country codes against the assigned ISO alpha-2 codes provided by `Locale.getISOCountries()`. PostgreSQL integration coverage accepts `US`, rejects unassigned `ZZ` on create and patch, and verifies a rejected patch leaves the existing address unchanged. FR-009 / T018.
- [x] T026 Added a real HTTP integration test proving the same authenticated session can access its profile before inactivity and receives the standard 401 afterward, without logout. A test-only fixture sets that session's inactive interval to one second; the existing logout test remains separate. FR-011 / T007.

## Phase 9: Convergence

- [x] T027 Reconciled the data model's stale implementation-status note with the delivered V2 migration and PostgreSQL verification per the plan's persistence decision. Updated the research status to match implementation progress; confirmed the migration and PostgreSQL verification details against T004–T005 (partial).
