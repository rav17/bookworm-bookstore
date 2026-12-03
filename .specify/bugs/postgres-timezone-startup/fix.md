# Bug Fix: PostgreSQL 18 Timezone Startup Failure

- **Slug**: postgres-timezone-startup
- **Fixed**: 2026-12-02
- **Assessment**: ./assessment.md
- **Status**: applied

## Summary

The backend now sets its process-default timezone to UTC before starting Spring, preventing PostgreSQL 18 from rejecting the host's `Asia/Calcutta` timezone alias. A focused regression test covers the UTC selection, and T037 passed against PostgreSQL 18.7 without a JVM timezone override.

## Changes

| File | Change | Notes |
|------|--------|-------|
| `backend/src/main/java/com/bookworm/BookWormApplication.java` | modified | Configure UTC before `SpringApplication.run`. |
| `backend/src/test/java/com/bookworm/BookWormApplicationTest.java` | added | Assert a non-UTC default is changed to UTC; restore the original default after the test. |
| `specs/001-platform-foundation/tasks.md` | modified | Mark T037 complete and update acceptance evidence with the no-override results. |
| `specs/001-platform-foundation/quickstart.md` | modified | Document the UTC bootstrap and T037 verification results. |
| `docs/runbook.md` | modified | Remove the obsolete workaround and record the passing default startup. |
| `specs/001-platform-foundation/research.md` | modified | Close the runtime-timezone finding and retain remaining S-6 work. |
| `docs/solution-plan.md` | modified | Reconcile the verified database recovery and startup status. |

## Tests Added or Updated

- `backend/src/test/java/com/bookworm/BookWormApplicationTest.java::configuresUtcTimezoneBeforeStartingSpring` — starts from `Asia/Calcutta`, invokes the bootstrap timezone configuration, asserts UTC, then restores the original timezone.

## Local Verification

- Commands run: `.\mvnw.cmd -B -ntp test '-Dtest=BookWormApplicationTest,StartupFailureTest'` → BUILD SUCCESS; 5 tests, 0 failures, 0 errors, 0 skipped.
- Manual T037: PostgreSQL 18.7; the documented `spring-boot:run` command started with only the three `BOOKWORM_DB_*` variables and no JVM timezone override. Flyway reached version 1; health returned `HTTP 200 {"status":"UP"}`.
- Database stop/restart: with only the three database variables set, no JVM timezone overrides and no `SERVER_PORT`, health returned `503 SERVICE_UNAVAILABLE` after 3,301 ms and recovered to `200` after 1,191 ms without changing the application PID.
- Missing `BOOKWORM_DB_URL`: Maven exited 1 and reported the required variable by name.
- Wrong password: Maven exited 1 with an authentication failure; the generated sentinel was absent from the log.
- Port conflict: the second instance exited 1 and reported `Web server failed to start. Port 8080 was already in use.`
- Cleanup: the disposable PostgreSQL container, generated credentials, and temporary logs were removed; the pre-existing PostgreSQL 15 container was left unchanged.

## Deviations from Assessment

None.

## Follow-ups

- Independent verification is recorded in [test.md](./test.md) with result `verified`.
- Continue the remaining F-001 migration, browser, and delivery checks; T037 does not complete those items.
