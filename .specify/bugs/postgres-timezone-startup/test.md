# Bug Verification: PostgreSQL 18 Timezone Startup Failure

- **Slug**: postgres-timezone-startup
- **Tested**: 2026-12-02
- **Assessment**: ./assessment.md
- **Fix**: ./fix.md
- **Result**: verified

## Summary

The original PostgreSQL 18.7 startup failure no longer reproduces. The documented launch passed with only the three database variables set, no JVM timezone overrides, and the default server port; Flyway applied V1, health returned 200, and database outage/recovery worked without restarting the application.

## Checks Performed

| Check | Command / Action | Result | Notes |
|-------|------------------|--------|-------|
| Reproduction (post-fix) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"` with a disposable PostgreSQL 18.7 database, only the three `BOOKWORM_DB_*` variables, and no JVM timezone overrides or `SERVER_PORT` | pass | Flyway version 1; anonymous health returned 200; stopping and restarting PostgreSQL returned 503 and then 200 with the same application PID. The original `Asia/Calcutta` rejection did not occur. |
| New / updated tests | `.\mvnw.cmd -B -ntp test '-Dtest=BookWormApplicationTest,StartupFailureTest'` | pass | 5 tests, 0 failures, 0 errors, 0 skipped. |
| Regression suite | Same focused Maven command | pass | `StartupFailureTest`: 4 tests, 0 failures, 0 errors, 0 skipped. |
| Failure-path regression | Direct Maven starts with URL unset, a wrong password, and port 8080 occupied | pass | Each exited 1; failures named the missing setting, authentication failure, or occupied port; the generated password sentinel was absent. |
| Lint / type-check | N/A | not-run | No separate linter/type-check was run; Maven compiled the changed production and test code. |

## Output Excerpts

```text
PostgreSQL: PostgreSQL 18.7 (Debian 18.7-1.pgdg13+5) on x86_64-pc-linux-gnu
Startup: health HTTP 200 {"status":"UP"}; Flyway version 1
Database outage: HTTP 503 after 3301 ms; code SERVICE_UNAVAILABLE.
Database recovery: HTTP 200 after 1191 ms; same application PID 26656.
Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
ExitCode=1
java.lang.IllegalStateException: Required settings are missing or blank: BOOKWORM_DB_URL. Provide them as environment variables; values are never printed.
Wrong password: exit 1; authentication failure reported; generated sentinel absent from logs.
Port conflict: exit 1; Web server failed to start. Port 8080 was already in use.
```

## Residual Risks

- Verification covers this Windows/Podman/PostgreSQL 18.7 environment; it does not replace the remaining F-001 migration, browser, full-build, or delivery checks.
- The default timezone is process-wide, as intended by the approved remediation.

## Recommendation

Close the bug as verified. Continue the outstanding F-001 acceptance checks independently.
