# Quickstart and Validation Guide: Platform Foundation (F-001)

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Contract**: [contracts/openapi.yaml](./contracts/openapi.yaml) | **Data model**: [data-model.md](./data-model.md)

> **Scan update (2026-12-03):** The opt-in dependency scan passed (T095). The final T094 rescan passed SC-008 after Surefire stopped writing host properties into reports and the retained build logs were captured with profile paths redacted. See section 6 and [tasks.md](./tasks.md) for evidence.

> **Status (2026-12-03; implementation and publication verified, reviewer acceptance separate).** The final two consecutive `.\mvnw.cmd -B -ntp -o clean verify` runs passed in 54.909 s and 53.586 s: each had 270 tests, 0 failures, 0 errors and 0 skips, including database-backed checks. Their retained logs have host-profile paths redacted; details are in [tasks.md](./tasks.md). T026/T031 and T037/T043 verified the PostgreSQL 18.7 Testcontainers path, health and recovery behavior, missing/wrong settings, and stopped-runtime guard. T072 manually verified quickstart checks 2–4; T073–T078 verified migrations, schema validation and checksum handling. T086's seven build fault injections failed for their expected reasons. T089 reached the first health `HTTP 200` from a clean copy in 71.850 s, including cold dependency resolution. The pre-existing PostgreSQL files and containers were preserved; the backend sets its process timezone to UTC before Spring starts. The Swagger UI browser check passed under `local`; without that profile the docs URL returns 401. T096's 1,000-call/2-second health check passed. T094's final scans passed SC-008; T095's opt-in Dependency-Check reported 0 vulnerabilities across 56 dependency entries. T097 verified malformed YAML, missing-contract and permission-denied failures before Java compilation. T101 verified the committed contract and public `rav17/bookworm-bookstore` remote on `main`, satisfying FR-009. Final reviewer acceptance is not implied by publication. The operator [runbook](../../docs/runbook.md) distinguishes observed behavior from remaining follow-ups.

All commands are Windows PowerShell, run from the `backend/` folder unless stated.

## 1. Prerequisites

| Need | Version | Status on this machine (updated 2026-12-02) |
|---|---|---|
| JDK | 25 (Temurin) | Installed: `openjdk version "25.0.5.1" 2026-11-17 LTS`; `JAVA_HOME` set |
| Maven | none; the Maven Wrapper (`mvnw.cmd`, pins 3.9.16) is committed | Created (T006, 2026-11-28): `.\mvnw.cmd -v` prints Apache Maven 3.9.16 |
| PostgreSQL | 18, to run the service | PostgreSQL 18.7 containers run through verified Podman for database-backed checks. No host service, default cluster or listener on 5432; a separate host install is not required for F-001. Existing program files preserved. |
| Container runtime | Podman, for database-backed tests (Testcontainers) | Verified 2026-12-03 on the replacement rootful WSL machine (Podman 6.1.4): both Windows API pipes answered `GET /_ping` with `200 OK`, and both PostgreSQL 18 isolation tests passed with Ryuk enabled. |
| gitleaks | 8.30.1, for the secret scan (SC-008) | **Installed and verified 2026-12-02** (T004, user scope); restart existing terminals/VS Code if the command is not found |
| Free disk on C: | roughly 6 GB for PostgreSQL 18 plus a Podman machine (estimate, not measured) | **19.25 GiB free** (2026-12-03); host PostgreSQL reinstall not needed |

Each missing install needs your explicit approval before I run it.

## 2. Configure

1. Create a local database and role (once), using your own password:
   - database `bookworm`; role `bookworm_app` with `LOGIN` and your chosen password; the role owns the database for now (a separate DML-only role is optional and only matters for production-like setups).
2. No local file is needed for the environment-variable setup below. If you copy `config/application-local.example.yml` to `config/application-local.yml`, remove its `spring.datasource` entries or replace their literal values with the matching `${BOOKWORM_DB_*}` placeholders. Otherwise the local literals override the packaged datasource placeholders while Flyway still uses the environment variables. The copy is git-ignored; never commit it. It is read only when the `local` profile is active, and that profile is also what turns the API docs on (there is no separate docs setting).
3. Set the environment variables for the session (values are yours; none is stored in the repository):

```powershell
$env:BOOKWORM_DB_URL      = 'jdbc:postgresql://localhost:5432/bookworm?connectTimeout=3&tcpKeepAlive=true'
$env:BOOKWORM_DB_USER     = 'bookworm_app'
$env:BOOKWORM_DB_PASSWORD = '<your local password>'
```

Optional: `SERVER_PORT` (default 8080), `app.cors.allowed-origins` in the local file (default none), and `BOOKWORM_DB_MIGRATION_USER` / `BOOKWORM_DB_MIGRATION_PASSWORD` for a separate Flyway role (when unset, Flyway uses the application role).

## 3. Start the service (FR-001, SC-001)

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

The quotes are required in PowerShell. **Expected**: Flyway applies `V1` on an empty database and the log shows the service started on the configured port, as structured JSON lines. A second start applies nothing (SC-006). Target: a healthy service within 10 minutes of a clean checkout with prerequisites installed (SC-001).

**Observed on this host (2026-12-02):** [BookWormApplication.java](../../backend/src/main/java/com/bookworm/BookWormApplication.java) sets the process timezone to UTC before `SpringApplication.run`. T037 confirmed that this command starts with only the three `BOOKWORM_DB_*` variables and no `JAVA_TOOL_OPTIONS` override; Flyway applied V1 and health returned 200.

## 4. Verify behaviour

| # | Check (maps to) | Command | Expected |
|---|---|---|---|
| 1 | Health (US1, FR-004) | `curl.exe -i http://localhost:8080/api/v1/health` | `HTTP/1.1 200`, body `{"status":"UP"}`, header `X-Correlation-Id`, no `Server` version header, no stack or version in body |
| 2 | Deny by default (US4, FR-012/013) | `curl.exe -i http://localhost:8080/api/v1/anything` | `401`, `Content-Type: application/problem+json`, body with `code` `AUTHENTICATION_REQUIRED` and a `correlationId`. **Observed 2026-12-02 (T072):** `HTTP/1.1 401`; `X-Correlation-Id: 2f957b5f-a766-4268-8ef8-f259adfa036d`; `X-Content-Type-Options: nosniff`; `X-Frame-Options: DENY`; `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`; body code `AUTHENTICATION_REQUIRED`; no `Server` header. |
| 3 | Own correlation id (R-07) | `curl.exe -i -H "X-Correlation-Id: demo-12345678" http://localhost:8080/api/v1/health` | response header and (for errors) body carry `demo-12345678`; an invalid value is replaced by a generated one. **Observed 2026-12-02 (T072):** accepted id echoed as `X-Correlation-Id: demo-12345678`; body `{"status":"UP"}`. Both `bad id` and the length-valid invalid header `invalid id` (10 characters including a space) were replaced by generated ids; for the latter, `X-Correlation-Id: 36d11527-89d1-4df8-8fa6-76a835e9108c`. |
| 4 | Malformed input is a client error (FR-014) | `curl.exe -i -X POST -H "Content-Type: application/json" -d "{bad" http://localhost:8080/api/v1/anything` | anonymous and no CSRF token, so `401` `AUTHENTICATION_REQUIRED` problem (not 403, not 500); malformed (400), oversized (413), wrong type (415) and wrong method (405) are covered by the automated tests against test-only fixtures, and an authenticated call without a CSRF token gives `403` `ACCESS_DENIED`. **Observed 2026-12-02 (T072):** `HTTP/1.1 401`; `Content-Type: application/problem+json`; body code `AUTHENTICATION_REQUIRED`, `correlationId` `4df85e6b-242a-4039-b600-a4817a4bba69` (not 403 or 500). |
| 5 | Docs, local only (US3, FR-010) | open `http://localhost:8080/docs/index.html` | **Observed 2026-12-02:** with `local`, Swagger UI lists `GET /api/v1/health` with no console CSP error; without `local`, the same URL returns 401 `AUTHENTICATION_REQUIRED` |
| 6 | Schema reproducible (US5, SC-006) | start twice against a fresh empty `bookworm` database; run checksum tampering only against a separate scratch database | First start applies `V1`; second start logs `Schema "public" is up to date. No migration necessary.`; `flyway_schema_history` has one successful row. **Observed 2026-12-02 (T078):** PostgreSQL 18.7, health `HTTP 200`, history `1|true|V1__baseline.sql|587587671` (one total/successful row); second start preserved the row; tampered scratch checksum stopped startup with `Migration checksum mismatch for migration version 1`. A new disposable loopback container was used because no server was listening on `localhost:5432`; no existing database was dropped or changed. |
| 7 | Database loss and recovery (SC-007) | stop PostgreSQL (`Stop-Service` for the Windows service, or `podman stop <container>`), poll the health URL, then start it again | within 30 s health returns `503` problem with `code` `SERVICE_UNAVAILABLE`; after restart it returns `200` again without restarting the service |
| 8 | Fail-fast configuration (US1, FR-003) | unset `BOOKWORM_DB_PASSWORD` and start | start-up aborts and names the missing variable; no value is printed. **Observed 2026-12-02** with all three variables unset: `java.lang.IllegalStateException: Required settings are missing or blank: BOOKWORM_DB_URL, BOOKWORM_DB_USER, BOOKWORM_DB_PASSWORD. Provide them as environment variables; values are never printed.` |
| 9 | Port in use (edge case) | start a second instance on the same port | start-up fails and names the port |

Checks 1 to 5 and 8 to 9 need only the service and PostgreSQL; 6 and 7 need PostgreSQL control.

**T037 manual observations (2026-12-02):** with only the three database variables set, no JVM timezone overrides and no `SERVER_PORT`, PostgreSQL 18.7 applied Flyway version 1 and health returned `HTTP 200 {"status":"UP"}`. Stopping PostgreSQL produced `503 SERVICE_UNAVAILABLE` after 3,301 ms; restarting it restored `200` after 1,191 ms without restarting the application. An unset `BOOKWORM_DB_URL` failed with exit 1 and named the variable; a wrong password failed with exit 1 and its generated sentinel was absent from the log; a second instance failed with exit 1 and `Web server failed to start. Port 8080 was already in use.` The container and temporary files were removed. Full evidence is in the verification table in [tasks.md](./tasks.md).

## 5. One command proves the build (US2, FR-007, SC-002)

```powershell
.\mvnw.cmd clean verify
```

**Expected**: compiles, then runs unit, database-backed (real PostgreSQL 18 in a disposable container), structural (module boundaries), contract-conformance and security tests; exits 0. Two consecutive runs give identical results in 5 minutes or less. If the container runtime is missing or unreachable the run **fails** with a message naming what is missing, and does not silently skip (US2 scenario 3).

### Fault injection (SC-002, SC-005): the build must fail for each

Do each on a scratch copy or revert afterwards. Record the actual failing output.

| Fault | How | Expected failure |
|---|---|---|
| Failing test | change an assertion in any test, or add `fail()` | `clean verify` exits non-zero and names the test |
| Boundary violation | add a class in `com.bookworm.order` that imports a class from `com.bookworm.member`'s internal package | module-boundary test fails naming the dependency (FR-018) |
| Contract drift | add a path to `api/openapi.yaml` without a controller, or delete the health operation | build fails: compile error (generated interface) or conformance test (SC-005) |
| Invalid contract | break indentation or a `$ref` in `api/openapi.yaml` | build fails during generation, before compilation (edge case) |
| Wrong Java | run with a JDK below 25 | Enforcer stops the build stating required and found versions (edge case) |

## 6. Security and supply-chain scans (FR-019, SC-008)

| Scan | Command | Status |
|---|---|---|
| Dependency vulnerabilities | `.\mvnw.cmd verify -Psecurity-scan` with `NVD_API_KEY` set in the environment (never in a file) | **Passed 2026-12-03 (T095)**: exit 0; HTML and JSON reports under `backend/target/`; no reported vulnerabilities across 56 dependency entries. Do not pass `-X` (debug logging can expose keys). Check free disk before the initial NVD download. |
| Secret scan of the working tree and delivery history | Scan a password-free copy with `gitleaks directory <copy>`; scan outgoing `main` with `gitleaks git --log-opts=main .`. `gitleaks git .` includes all local refs, including tool checkpoints. Never include the real local password file in a publication copy | T094's reports and all four retained T085 logs had zero findings. T101's exact staged snapshot and outgoing `main` history each had only two reviewed synthetic test-sentinel findings (exit 1), with zero unexpected findings. The managed commit/push hooks reported no secrets. |
| Secrets and personal data in captured reports/logs | automated sentinel test inside `clean verify`; Gitleaks and pattern scans in T094 | The 78 latest Surefire reports and all four retained T085 logs had 0 Gitleaks findings, 0 profile paths, 0 email/phone candidates and 0 sentinel occurrences. The 29 working-tree digit candidates and report/log fragments from a Testcontainers container ID and correlation UUID were reviewed; none was card data. The user-confirmed specification-owner name is intentional governance metadata; no other personal data was found. SC-008 passed. |

## 7. Troubleshooting (FR-020)

| Symptom | Likely cause | Action |
|---|---|---|
| `Could not find a valid Docker environment` or container tests fail fast with a guard message | Podman not running, or Testcontainers cannot reach it | Start the Podman machine; use `DOCKER_HOST=npipe:////./pipe/docker_engine` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`; keep Ryuk enabled. Verify `GET /_ping` on the Windows pipe, then run `.\mvnw.cmd -B -ntp -o test "-Dtest=TestDatabaseIsolationTest"`. A running machine or working Podman CLI alone does not verify the Docker-compatible API. |
| Podman CLI works, but Testcontainers cannot connect to either Windows pipe | Windows API forwarding failed. On this machine, restart logs showed an AF_UNIX bind conflict on `podman-machine-default-api.sock`; after verifying the exact AF_UNIX endpoint and no running containers, its removal followed by one machine restart restored both pipes | Verify `podman machine inspect`, direct pipe connectivity and the exact endpoint identity first. If the same bind conflict recurs, obtain approval before removing that one endpoint and restarting. Do not disable the test guard or expose an unauthenticated network socket |
| Start-up: `Web server failed to start. Port 8080 was already in use.` (observed 2026-12-02, T037) | another process on the port | stop it or set `SERVER_PORT` |
| Start-up names a missing `BOOKWORM_DB_*` variable | variable not set in this PowerShell session | set it (section 2); each new session starts without it |
| Start-up: `Unable to obtain connection from database: Connection to localhost:5432 refused. ...` with `SQL State  : 08001` (observed 2026-12-02; the password did not appear in the output) | PostgreSQL not running, or wrong host or port in `BOOKWORM_DB_URL` | start PostgreSQL or correct the URL |
| Start-up: password authentication failed (observed 2026-12-02, T037; generated sentinel absent from output) | wrong role or password | check against your own record without sharing the credential |
| Start-up names a migration version | a migration failed or was edited after being applied | fix forward with a new version; never edit an applied migration; for a scratch database, recreate it |
| Build stops at the Enforcer | wrong JDK on `PATH`/`JAVA_HOME` | run `java -version`; install or select JDK 25 |
| `java -version` shows a red error in PowerShell | Java writes its version to stderr | harmless; check the text and exit code |
| 401 on the docs page | the `local` profile is not active | start with `"-Dspring-boot.run.profiles=local"` |
| `400` with an HTML page `HTTP Status 400 – Bad Request` instead of `application/problem+json`, and no `X-Correlation-Id` | Tomcat rejected the request before the application saw it: a header block over `server.max-http-request-header-size` (8KB) or a malformed request line. Accepted exception to FR-011 (spike S-9, approved 2026-12-01 at the US4 gate); the page names no server and no version | fix the client (smaller headers, valid request line). There is no correlation id to search the logs for. Every request that reaches the application, including firewall-rejected URLs, gets the standard problem |

## 8. Add or fill a feature area (US6, FR-018)

1. Put the code in the area's package under `com.bookworm.<area>`. Business areas are closed modules: sub-packages are internal, and other areas may use only types in the area's root package. The agreed open `platform` and `contract` modules also expose their sub-packages.
2. Update `api/openapi.yaml` first, rebuild, then implement the generated interface in a controller inside that area; controllers never use repositories directly and no JPA entity appears in a web package.
3. Add the schema change as the next `V<n>__description.sql` migration; never edit an applied one.
4. Run `.\mvnw.cmd clean verify`; the boundary, conformance and anonymous-sweep tests tell you what you broke.
5. A genuinely new area needs a `package-info.java` with `@ApplicationModule`, its identifier added to the exact module list in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java`, and an entry in the plan and data model. Worked examples are in [docs/runbook.md](../../docs/runbook.md) section 7.
