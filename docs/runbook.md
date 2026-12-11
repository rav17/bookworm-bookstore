# Book Worm Backend Runbook (F-001 Platform Foundation)

How to configure, start, check and troubleshoot the backend, and how to add a feature area (FR-020). It is built from the feature's [quickstart and validation guide](../specs/001-platform-foundation/quickstart.md); the evidence for every "observed" line below is in the verification table of [tasks.md](../specs/001-platform-foundation/tasks.md).

> **Verification status (2026-12-02).** Observed: T026/T031 PostgreSQL 18.7 container tests; T037 no-override startup, health, database stop/restart, missing-URL, wrong-password redaction and port-conflict checks; T043's stopped-runtime guard failure and recovery; T073-T078 database-backed migration, checksum, Hibernate schema-validation, failed-migration and manual quickstart checks; missing-settings/refused-connection starts; T055 browser rendering; module guards; the Enforcer's Java-version message; and T089's first healthy response in 71.850 s from a clean copy with a cold Maven repository (SC-001 met). T073-T078 used isolated disposable databases; the pre-existing PostgreSQL 15 container was left untouched. T037's disposable database and original service were cleaned up. T078 used a new loopback-only PostgreSQL 18.7 container database named `bookworm`; the existing `bookstore-postgres` container and any pre-existing database were not changed. The application sets its process timezone to UTC before Spring starts, and the documented command passed without `JAVA_TOOL_OPTIONS`. The Podman API forwarder repair, Ryuk cleanup and Surefire UTC setting are recorded in [tasks.md](../specs/001-platform-foundation/tasks.md). **Not yet observed:** behavior against an unresponsive (black-holed) database address; section 6 distinguishes that from the tested connection-refused case.

All commands are Windows PowerShell, run from `backend/` unless stated otherwise.

## 1. Prerequisites

| Need | Version | Used for |
|---|---|---|
| JDK | 25 (Temurin) | building and running; Enforcer requires at least 25 (`[25,)`); only Java 25 has been verified here |
| Maven | none to install: use the committed wrapper `mvnw.cmd` (Maven 3.9.16) | every build command |
| PostgreSQL | 18 | running the service |
| Podman | current release, with a started machine | database-backed tests (Testcontainers) |
| gitleaks | 8.30.1 (optional) | the secret scan in section 8 |

If `java` is not on `PATH` in a new shell, set `JAVA_HOME` for the session before running the wrapper, for example `$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'`.

## 2. Configure

Settings come from environment variables; no credential is stored in the repository.

| Variable | Required | Meaning |
|---|---|---|
| `BOOKWORM_DB_URL` | yes | JDBC URL, for example `jdbc:postgresql://localhost:5432/bookworm?connectTimeout=3&tcpKeepAlive=true`. `connectTimeout=3` bounds a connection attempt, not total start-up time; `tcpKeepAlive=true` enables operating-system TCP keepalive, not a 30-second failure-detection guarantee |
| `BOOKWORM_DB_USER` | yes | the application role, for example `bookworm_app` |
| `BOOKWORM_DB_PASSWORD` | yes | that role's password; never printed by the service |
| `BOOKWORM_DB_MIGRATION_USER`, `BOOKWORM_DB_MIGRATION_PASSWORD` | no | a separate role for Flyway migrations; when unset, Flyway uses the application role |
| `SERVER_PORT` | no | HTTP port, default 8080 |

```powershell
$env:BOOKWORM_DB_URL      = 'jdbc:postgresql://localhost:5432/bookworm?connectTimeout=3&tcpKeepAlive=true'
$env:BOOKWORM_DB_USER     = 'bookworm_app'
$env:BOOKWORM_DB_PASSWORD = '<your local password>'
```

Variables set this way last only for the current PowerShell session.

Non-secret settings (`app.*`, validated at start-up; an invalid value stops the service and names the property):

| Property | Default | Rule |
|---|---|---|
| `app.cors.allowed-origins` | empty (no cross-origin access) | plain origins such as `http://localhost:5173`; no wildcard, path or trailing slash |
| `app.http.max-body-bytes` | `1048576` (1 MiB) | positive; larger JSON bodies get `413 PAYLOAD_TOO_LARGE` |
| `app.health.cache-ttl` | `2s` | above zero and at most `10s`; the health probe hits the database at most once per interval |

**Local profile.** `local` turns on the API documentation at `/docs/index.html`; there is no separate docs switch. No local file is needed for the environment-variable setup above. If you copy [application-local.example.yml](../backend/config/application-local.example.yml) to `config/application-local.yml`, remove its `spring.datasource` entries to keep using that setup, or replace their literal values with `${BOOKWORM_DB_URL}`, `${BOOKWORM_DB_USER}` and `${BOOKWORM_DB_PASSWORD}` respectively. The example's literal datasource values otherwise override the placeholders in the packaged configuration, while Flyway still reads the environment variables. The copy is git-ignored and must never be committed; the example must never hold a real credential.

**Database (once).** Create the database `bookworm` and a role `bookworm_app` with `LOGIN` and your own password; the role owns the database for now.

## 3. Start

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

The quotes are required in PowerShell. After logging configuration loads, logs are structured JSON (ECS) on the console. Early start-up failures can be plain text, as observed for missing settings. The application sets the process timezone to UTC before `SpringApplication.run`; T037 confirmed that this command starts with only the three database variables and no JVM override, applies Flyway `V1`, and returns health 200. T089 measured the first `HTTP 200` health response in 71.850 s from a clean copy with a cold Maven repository, including dependency resolution; PostgreSQL 18.7 was loopback-bound on port 55432 for that run.

## 4. Check a running service

T037 manually checked no-override startup, health and database recovery against a disposable PostgreSQL 18.7 container. T055 verified that Swagger UI renders under the `local` profile; without it, the docs URL returns 401.

| Check | Command | Expected | Automated coverage today |
|---|---|---|---|
| Health | `curl.exe -i http://localhost:8080/api/v1/health` | `200`, body `{"status":"UP"}`, an `X-Correlation-Id` header, no `Server` header | `HealthControllerTest`, `HealthServiceTest`, T031; manually observed in T037 with UTC JVM override |
| Deny by default | `curl.exe -i http://localhost:8080/api/v1/anything` | `401`, `application/problem+json`, `code` `AUTHENTICATION_REQUIRED`, a `correlationId` | `SecurityDenyByDefaultTest` |
| Own correlation id | `curl.exe -i -H "X-Correlation-Id: demo-12345678" http://localhost:8080/api/v1/health` | the response carries `demo-12345678`; an invalid value is replaced by a generated one | `CorrelationIdFilterTest` |
| Docs (local only) | open `http://localhost:8080/docs/index.html` | with `local`: Swagger UI lists `GET /api/v1/health`; without it: `401` | `DocsExposureTest`; T055 browser check passed |
| Database loss | stop PostgreSQL, poll health, start it again | `503` `SERVICE_UNAVAILABLE` within 30 s; `200` again without restarting the service | T031 and T037 pass; T037 observed 3,301 ms to 503 and 1,191 ms to 200 after PostgreSQL restart, with the same application PID |

## 5. Build and test with one command

```powershell
.\mvnw.cmd clean verify
```

Exit code 0 means the checks currently wired into the build passed, subject to any reported skips; it does not prove the still-pending checks below. A non-zero result names the failing step. Observed on 2026-12-02: `BUILD SUCCESS`, 30 test classes, 248 tests, 0 failures, 0 errors, 1 skipped (the anonymous sweep, which has nothing to check until a non-public endpoint exists). The build also runs the Enforcer (Java, Maven, plugin versions, dependency convergence, a ban on in-memory databases), contract generation and the module guards.

T085 now includes the `PostgresHarnessSmokeTest`: two full `clean verify` runs passed in 85.721 s and 65.927 s, each with 263 tests, 0 failures/errors and the two approved intentional skips for the protected-operation sweeps (there are no protected operations in F-001). The user approved allowing exactly these skips. T086's seven full-build fault-injection cases also failed for their expected reasons; secret/dependency scans and other remaining acceptance checks are tracked separately in [tasks.md](../specs/001-platform-foundation/tasks.md).

Focused module-boundary check, no container needed:

```powershell
.\mvnw.cmd test "-Dtest=ModuleBoundaryTest,ArchitectureRulesTest,GuardMetaTest"
```

## 6. Troubleshooting

| Symptom | Cause | Action |
|---|---|---|
| Start-up stops with `Application run failed` and `java.lang.IllegalStateException: Required settings are missing or blank: BOOKWORM_DB_URL, BOOKWORM_DB_USER, BOOKWORM_DB_PASSWORD. Provide them as environment variables; values are never printed.` (observed 2026-12-02; only the missing names are listed) | one or more `BOOKWORM_DB_*` variables are not set in this session, or are blank | set them (section 2); a new PowerShell window starts without them |
| Start-up stops with `Application run failed`; the log's error text contains `Unable to obtain connection from database: Connection to localhost:5432 refused. Check that the hostname and port are correct and that the postmaster is accepting TCP/IP connections.` and `SQL State  : 08001` (observed 2026-12-02 with nothing listening on 5432; the password did not appear anywhere in the output) | PostgreSQL is not running, or the host or port in `BOOKWORM_DB_URL` is wrong | start PostgreSQL or correct the URL. `connectTimeout=3` limits a connection attempt; retries and other start-up work can take longer. An unresponsive host has not yet been tested |
| Start-up fails with `password authentication failed` (observed 2026-12-02, T037; generated sentinel was absent from the log) | wrong `BOOKWORM_DB_USER` or `BOOKWORM_DB_PASSWORD` | check the role and password without pasting either into shared logs |
| Flyway migration failure: `Migration of schema "public" to version "2 - failing fixture" failed! Changes successfully rolled back.` and `Failed to execute script V2__failing_fixture.sql` (observed with the disposable PostgreSQL database in T076); checksum mismatch: `Migration checksum mismatch for migration version 1` (observed in T074 and manually against the isolated scratch database in T078; startup exited 1) | a migration SQL statement failed, or an applied migration file was changed | inspect `flyway_schema_history` before recovery. Correct a failed migration that has not been applied elsewhere and retry; if it was applied in any environment, add a forward migration instead. Never edit an applied migration or use `clean()` to recover. Recreate only a disposable scratch database |
| Start-up reports `Web server failed to start. Port 8080 was already in use.` (observed 2026-12-02, T037) | another process holds the port | stop it, or set `SERVER_PORT` |
| With Podman stopped, a database-backed test fails with `No container runtime is reachable, so database-backed tests cannot run (they are failed, never skipped). Install Podman if it is missing, then run 'podman machine start' and re-run the build.` (observed 2026-12-02, T043; the build failed rather than skipping these tests, and the follow-up passed after `podman machine start`) | Podman is absent/stopped, or its Docker-compatible API cannot be reached even though CLI access works | check `podman info`, `podman machine inspect` and a direct connection to `npipe:////./pipe/docker_engine`; do not treat startup logs alone as proof of readiness, or disable the guard |
| Podman CLI works, but Testcontainers cannot connect to either Windows API pipe | Windows API forwarding failed. On this machine, restart events showed an AF_UNIX bind conflict on `podman-machine-default-api.sock`; a verified targeted removal and one restart restored both pipes | if the same bind conflict recurs, verify the exact AF_UNIX endpoint and confirm no containers are running; obtain approval before removing only that endpoint and restarting the machine. Do not expose an unauthenticated network socket or repeatedly restart a shared machine |
| PostgreSQL reports an invalid timezone during a test connection | tests launched outside the normal Maven Surefire configuration may inherit a host timezone alias | run tests through Maven Surefire, which sets `-Duser.timezone=UTC`; the application entry point also sets UTC before Spring starts |
| The build stops in the Enforcer with `... is version 25.0.5-1 which is not in the allowed range ...` (observed in a negative control with the range set to `[26,)`) | the JDK on `PATH`/`JAVA_HOME` is not the required version | run `java -version` and select JDK 25 |
| `java -version` prints in red | Java writes its version to stderr | harmless; read the text |
| `401` on `/docs/index.html` | the `local` profile is not active | start with `"-Dspring-boot.run.profiles=local"` |
| `400` with an HTML page `HTTP Status 400 – Bad Request` and no `X-Correlation-Id` (observed) | Tomcat rejected the request before the application saw it: headers over 8 KB or a malformed request line. Accepted exception to FR-011; the page names no server or version | fix the client. Application-handled errors, including firewall rejections and servlet error dispatches, use `application/problem+json` |
| `ModuleBoundaryTest` fails with `Violations - Module 'store' depends on non-exposed type com.bookworm.member.internal.MemberSecret within module 'member'!` (observed in a deliberate violation) | code in one area uses a type inside another area's sub-package | use the other area's root-package API, or move the type into that root package if it is meant to be shared |
| `ArchitectureRulesTest` fails with a rule that `was violated (1 times)` (observed in a deliberate `Instant.now()` call); the rule text ends with its reason, for example `time comes from the Clock bean so tests can fix it` | a structural rule was broken (section 7) | follow the reason in the message; each violation line names the class, the call and the source line |

## 7. Add or fill a feature area (FR-018)

The backend has six business areas (Member, Store, Catalog, Order, Payment, Shipping), each a top-level package under `com.bookworm`, plus two open modules: `platform` (security, errors, health, correlation, configuration, the `Clock` bean) and `contract` (types generated from `api/openapi.yaml`). Spring Modulith treats every direct sub-package of `com.bookworm` as a module.

**Rules the build enforces**

- Another area may use a closed business area only through the types in its root package; sub-packages such as `com.bookworm.member.internal` are private to that area. The open `platform` and `contract` modules also expose their sub-packages. No cycles between modules.
- Controllers (anything in a `web` package, any `@Controller`, any implementation of a generated `*Api` interface) never use JPA, a repository package or an entity; no entity lives in a `web` package.
- Constructor injection only; no `@Autowired` field.
- The current time comes from the `Clock` bean, never from `Instant.now()`, `LocalDateTime.now()`, `LocalDate.now()`, `OffsetDateTime.now()`, `ZonedDateTime.now()` or `System.currentTimeMillis()`.
- Logging goes through the logger; no `System.out`, `System.err` or `java.lang.IO`.

**Fill an existing area**

1. Change `api/openapi.yaml` first and rebuild; the generator produces the interface and DTOs under `com.bookworm.contract`.
2. Implement the generated interface in a controller inside the area; services and repositories stay in the area's packages.
3. Add schema changes as the next `V<n>__description.sql` migration; never edit an applied one.
4. Run the focused check (section 5), then `.\mvnw.cmd clean verify`.

**Add a new area**

The six existing closed-module examples use the same annotation pattern:

| Area | Existing `package-info.java` | `displayName` |
|---|---|---|
| Member | [member](../backend/src/main/java/com/bookworm/member/package-info.java) | `Member` |
| Store | [store](../backend/src/main/java/com/bookworm/store/package-info.java) | `Store` |
| Catalog | [catalog](../backend/src/main/java/com/bookworm/catalog/package-info.java) | `Catalog` |
| Order | [order](../backend/src/main/java/com/bookworm/order/package-info.java) | `Order` |
| Payment | [payment](../backend/src/main/java/com/bookworm/payment/package-info.java) | `Payment` |
| Shipping | [shipping](../backend/src/main/java/com/bookworm/shipping/package-info.java) | `Shipping` |

1. Create `backend/src/main/java/com/bookworm/<area>/package-info.java`, following the existing ones:

   ```java
   // Member area: empty until the feature that owns it adds code (data-model section 6).
   @ApplicationModule(displayName = "Member")
   package com.bookworm.member;

   import org.springframework.modulith.ApplicationModule;
   ```

   `platform` and `contract` are the agreed open-module exceptions. Do not make a business area open to bypass a boundary failure. The existing `platform` declaration is:

   ```java
   @ApplicationModule(displayName = "Platform", type = ApplicationModule.Type.OPEN)
   package com.bookworm.platform;

   import org.springframework.modulith.ApplicationModule;
   ```

2. Add the new identifier and display name to `BUSINESS_AREAS` and to the exact list in `detectedModulesAreTheAgreedAreas` in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java`. The test lists the modules exactly, so a new or misspelled package fails it until the list is updated.
3. Record the area in the feature's plan and in the data model's feature-area table.

## 8. Security scans (FR-019, SC-008)

| Scan | Command | Status |
|---|---|---|
| Dependency vulnerabilities (opt-in) | set `$env:NVD_API_KEY` in the session (never in a file), then `.\mvnw.cmd verify -Psecurity-scan`. The build fails on any finding with CVSS 7 or above; HTML and JSON reports are written under `backend/target/`. Never add `-X`: debug logging can expose the key. The first run downloads the NVD database; check free disk space first | Passed 2026-12-03: exit 0, both reports generated, 0 reported vulnerabilities across 56 dependency entries ([T095 evidence](../specs/001-platform-foundation/tasks.md)). |
| Secrets in the working tree and delivery history | Scan a password-free copy with `gitleaks directory <copy>`; scan outgoing `main` with `gitleaks git --log-opts=main .`. `gitleaks git .` includes all local refs, including tool checkpoints. Never include the real local password file in a publication copy | T094: 0 findings in the latest 78 Surefire reports and all four retained T085 logs. T101: Gitleaks 8.30.1 found exactly two reviewed synthetic test-sentinel matches in both the staged snapshot and outgoing `main` history (exit 1), with zero unexpected findings. Managed commit/push hooks reported no secrets. |
| Captured reports and personal-data review | `gitleaks directory backend\target\surefire-reports` plus the final T085 logs; run card/email/phone/sentinel pattern checks | Gitleaks found no secrets in the latest Surefire reports, but the [F-002 privacy check](../specs/002-member-access/tasks.md#dependency-scan-follow-up) still found local-profile identifiers. SC-008 remains open; do not share raw reports. Earlier T094 pattern checks found no email/phone candidates; see [F-001 tasks](../specs/001-platform-foundation/tasks.md) for that evidence. |

## 9. Member accounts and saved addresses (F-002)

Set `BOOKWORM_DB_URL`, `BOOKWORM_DB_USER`, and `BOOKWORM_DB_PASSWORD` in the current PowerShell session as described in section 2; never commit a real `application-local.yml` or put credentials in command history. Start the backend with the local profile only for local HTTP development:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

### Browser/API flow

1. `GET /api/v1/csrf`; retain the `XSRF-TOKEN` cookie.
2. For every unsafe request, send the cookie and echo its value in `X-XSRF-TOKEN`. This applies to public registration and login as well as protected address writes.
3. `POST /api/v1/members` creates a CUSTOMER account. The body cannot assign roles, authorities, owner IDs, status, or password hashes.
4. `POST /api/v1/auth/session` authenticates the member. Retain the HttpOnly `JSESSIONID` cookie; session credentials are never JSON fields. `GET /api/v1/members/me` reads the authenticated member's own profile.
5. `POST /api/v1/auth/logout` requires the CSRF pair and invalidates the session. Subsequent protected calls using it are unauthenticated.
6. Address operations use `/api/v1/members/me/addresses` and its `{addressId}` and `{addressId}/default` routes. Ownership is derived from the authenticated principal, not the request body. Foreign and absent IDs share a 404 Problem shape. Selecting a default is serialized per member and the PostgreSQL partial unique index enforces at most one; deleting a default does not select a replacement.

The `local` profile disables the session cookie's Secure flag for local HTTP only. The default configuration uses Secure, HttpOnly, and SameSite=Lax; keep Secure enabled for HTTPS deployments. Flyway applies the forward-only V2 member/address migration on startup; Hibernate validates the schema, V1 is not edited, and `flyway clean` is disabled.

Public registration creates customers only. There is no public admin bootstrap or role-mutation operation, and no supported production admin-provisioning procedure is included; define a controlled and audited operator workflow before deploying administrator accounts.

### F-002 verification record (2026-12-03)

- `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`: **BUILD SUCCESS**, 320 tests, 0 failures, 0 errors, 0 skipped after convergence tasks T024–T026. Migration-from-empty, V1 upgrade, migration failure, and schema-mismatch tests passed. The initial T021 full run contained 313 tests.
- Focused member/address/security/contract/architecture regression run: **BUILD SUCCESS**, 87 tests.
- Convergence-specific command: `.\mvnw.cmd -B -ntp "-Dtest=MemberRegistrationIntegrationTest,MemberRegistrationServiceTest,MemberAddressIntegrationTest,MemberSessionExpiryIntegrationTest,ProblemFormatTest,UnexpectedErrorLoggingTest" test` from `backend/`: **BUILD SUCCESS**, 39 tests, 0 failures, 0 errors, 0 skipped.
- SC-001 timed registration → authentication → own-profile JUnit flow: **1.225 seconds**; the enclosing Maven invocation, including build and context startup, took 30.999 seconds.
- Gitleaks 8.30.1 source scan: exit 1 for two reviewed `generic-api-key` matches in test-only synthetic sentinel definitions. The fresh Surefire-report scan exited 0 with no findings, but a separate local-profile identifier check found 80 literal matches in 26 report files; SC-008 remains open.
- F-002 Dependency-Check: `.\mvnw.cmd -B -ntp verify -Psecurity-scan` exited 0. Both reports were generated; the JSON contained 59 dependency entries and no reported vulnerabilities. See the [scan evidence](../specs/002-member-access/tasks.md#dependency-scan-follow-up); the 56-entry T095 result in section 8 is the earlier F-001 baseline.
- `graphify update .` completed and rebuilt 2,259 nodes and 5,711 edges. SQL AST extraction remains unavailable because `tree_sitter_sql` is not installed; no SQL graph extraction is claimed.

## 10. Shipping estimates and returns (F-007)

Shipping estimates and return intake require operator-owned values; do not copy sample zones, postal prefixes, delivery bands, or intake addresses from development or test data into a production deployment.

- `bookworm.shipping.estimate-days-by-pin-prefix` is an optional map from an Indian PIN prefix of 3-6 digits (first digit 1-9) to a coarse estimate of 1-30 days. The default map is empty, so physical checkout quotes show no estimate until an operator supplies applicable zones. The policy matches valid six-digit Indian PINs and prefers the longest configured prefix.
- `bookworm.shipping.return-instructions` is the operator-approved shopper-facing intake guidance, limited to 2,000 characters. It is unset by default; return requests fail closed until it is configured.

Configure these values in the deployment's protected application configuration, for example:

```yaml
bookworm:
  shipping:
    estimate-days-by-pin-prefix:
      <operator-supplied-prefix>: <integer-from-1-through-30>
    return-instructions: "<operator-approved instructions>"
```

Replace both placeholders with reviewed operational values before deployment; the example is not valid application configuration as written. Validate the resulting configuration at startup. Manual outbound and return-shipment progress and goods decisions require an authenticated `ADMIN` with `shipping:manage`; establish a controlled, audited administrator-provisioning process before enabling these operations.

## 11. F-010 delivery evidence

F-010 adds test-coverage reporting and local delivery evidence; it does not
change the product API or establish a production deployment. The exact
commands, measurements, limitations, and linked reports are in the
[F-010 verification report](../specs/010-delivery-evidence/verification-report.md).

### Verification commands and observed results

From `backend/`:

```powershell
.\mvnw.cmd -B -ntp clean verify
```

Final result: **589 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.
JaCoCo: 63.25% instructions, 43.85% branches, 66.16% lines, 61.76% methods,
95.25% classes, and 49.69% complexity. The earlier pre-implementation run
had one intermittent PostgreSQL connection reset; the final full run passed.

From `frontend/`:

```powershell
npm run test:coverage
npm run typecheck
npm run lint
npm run build
npm audit
```

`test:coverage` passed 85 tests across 15 files: 85.58% statements, 79.89%
branches, 86.43% functions, and 85.71% lines. Typecheck, lint, and build
passed; `npm audit` reported 0 vulnerabilities. No coverage threshold is set.

### Local API collection

The Insomnia v5 collection and placeholder-only environment are under
`api/insomnia/.insomnia/`. Inso CLI 13.5.0 was verified and used from a
temporary executable location; a permanent install could not be completed
because the executable was about 348 MB and available disk space was about
103 MB. To rerun, install Inso locally, then from the repository root:

```powershell
$runId = [guid]::NewGuid().ToString('N')
powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action start -RunId $runId
if ($LASTEXITCODE -ne 0) { throw 'Isolated environment startup failed.' }
try {
    inso --version
    if ($LASTEXITCODE -ne 0) { throw 'Inso CLI version check failed.' }
    inso run collection "Book Worm API" --env "Local" --workingDir "api\insomnia\.insomnia\bookworm-api.yaml"
    if ($LASTEXITCODE -ne 0) { throw "Inso collection failed with exit code $LASTEXITCODE." }
    # Complete any read-only database-effect checks here, before cleanup.
}
finally {
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File frontend\e2e\environment.ps1 -Action stop
    if ($LASTEXITCODE -ne 0) { throw 'Isolated environment cleanup failed.' }
}
```

Point `--workingDir` at `bookworm-api.yaml`; the `.insomnia` directory form
did not load the collection. All 47 OpenAPI operations are represented. The
recorded execution was 21 passed, 3 blocked (no authorized
`ADMIN`/`shipping:manage` identity), and 23 not run (required operation
fixtures or request sequences were not exercised). Read-only checks confirmed
registration and address create/delete effects; read groups had no observed
database mutation. Detailed per-operation results are in
[endpoint-results.md](../specs/010-delivery-evidence/endpoint-results.md).
The `Local` environment contains placeholders only; do not put credentials,
cookies, or tokens in the tracked collection.

For a rerun, perform database-effect queries inside the `try` block while the
run-owned container is available. After cleanup, verify the state and listener:

```powershell
Test-Path frontend\e2e\.state\run.json
Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
podman ps -a --filter name=bw-e2e-$runId
```

### Security and handoff status

`npm audit` passed with no findings. Gitleaks 8.30.1 reported five reviewed
heuristic false positives in both a password-free working-tree copy and
outgoing `main` history; no live credential was identified. Maven
Dependency-Check was **not run** because `NVD_API_KEY` was absent from the
shell; the prior F-001 scan is not current F-010 evidence. See the
[scoped security review](../specs/010-delivery-evidence/security-review.md).

The 22-second synthetic shopping demo was reviewed and remains in local
session storage; its script and video are linked from the verification report.
See the [F-010 handoff status](../specs/010-delivery-evidence/tasks.md#phase-7-convergence)
for the pull request. PR publication does not grant reviewer access, share
the video, or authorize deployment.
