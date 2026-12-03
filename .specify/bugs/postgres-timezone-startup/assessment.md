# Bug Assessment: PostgreSQL 18 Rejects the Host JVM Timezone

- **Slug**: postgres-timezone-startup
- **Created**: 2026-12-02
- **Source**: T037 runtime observation in this session; user selected the application-wide UTC remediation
- **Verdict**: valid
- **Severity**: medium

## Report (verbatim or summarized)

Starting the application against PostgreSQL 18.7 with the documented database environment variables fails before Flyway runs. The observed message is `FATAL: invalid value for parameter "TimeZone": "Asia/Calcutta"` with SQL state `22023`. Setting `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC` for the process allowed the same application and database to start successfully.

## Symptom

On this host, the documented `spring-boot:run` command cannot connect to PostgreSQL 18.7 because the JVM's default `Asia/Calcutta` timezone is rejected during PostgreSQL connection startup. The expected behavior is a successful startup without requiring a machine-specific JVM override.

## Reproduction

1. Start a disposable PostgreSQL 18.7 database named `bookworm` on loopback port `55432`.
2. Set `BOOKWORM_DB_URL`, `BOOKWORM_DB_USER`, and `BOOKWORM_DB_PASSWORD`; leave `JAVA_TOOL_OPTIONS` unset.
3. Run `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"` from `backend/`.
4. Observe exit code 1 before migration with `FATAL: invalid value for parameter "TimeZone": "Asia/Calcutta"` and SQL state `22023`.
5. Set `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC` and repeat; the app starts, Flyway applies V1, and `/api/v1/health` returns `200 {"status":"UP"}`.

## Suspected Code Paths

- `backend/src/main/java/com/bookworm/BookWormApplication.java:9` — `main(String[] args)` directly invokes `SpringApplication.run` without setting a stable JVM timezone first.
- `backend/src/main/java/com/bookworm/platform/config/PlatformConfig.java:14` — the `Clock` bean uses `Clock.systemUTC()`, but this does not change `TimeZone.getDefault()` used by JDBC.
- `backend/pom.xml:275` — Surefire sets `-Duser.timezone=UTC` for test JVMs only; the `spring-boot-maven-plugin` has no corresponding runtime configuration.

## Root Cause Hypothesis

The PostgreSQL JDBC connection startup sends the JVM's default timezone to PostgreSQL. PostgreSQL 18.7 on this machine does not accept the JVM's `Asia/Calcutta` alias, so it rejects the connection before application initialization can complete. The failure reproduces without the override and disappears with UTC, giving high confidence in this cause.

## Proposed Remediation

**Preferred**: Set the backend process default timezone to UTC at the earliest application entry point, before `SpringApplication.run` creates the datasource or Flyway connection. Add a focused test that starts with a non-UTC default and verifies the application bootstrap selects UTC, then rerun T037 with only the three database variables and no `JAVA_TOOL_OPTIONS` override.

**Alternatives**:
- Configure only the Maven `spring-boot:run` goal with UTC. This fixes the documented local command but not packaged or otherwise launched deployments.
- Keep runtime behavior unchanged and require a host-specific `JAVA_TOOL_OPTIONS` override. This leaves T037's documented startup behavior dependent on an extra setting.

**Files likely to change**:
- `backend/src/main/java/com/bookworm/BookWormApplication.java`
- A focused test under `backend/src/test/java/com/bookworm/`
- `specs/001-platform-foundation/tasks.md`, `quickstart.md`, and `docs/runbook.md` after the no-override rerun

**Tests to add or update**:
- Verify bootstrap sets the JVM timezone to UTC before application connections are created.
- Rerun T037 against PostgreSQL 18.7 with only `BOOKWORM_DB_URL`, `BOOKWORM_DB_USER`, and `BOOKWORM_DB_PASSWORD` set; verify Flyway, health, database loss/recovery, fail-fast configuration, password redaction, and port conflict.

## Risks & Considerations

- The JVM default timezone is process-wide. The backend already uses an injected UTC `Clock`, but other libraries may observe the default timezone, so this should be intentional and regression-tested.
- No API, schema, credential, or migration changes are expected.
- Preserve the host-specific failure and the successful temporary-override run as evidence; do not report the default startup as verified until the rerun passes.

## Open Questions

- None for the selected scope: the user chose application-wide UTC startup behavior over a Maven-only or documentation-only workaround.
