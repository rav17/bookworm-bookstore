# Implementation Plan: Platform Foundation (F-001)

**Delivery branch**: `main` in [rav17/bookworm-bookstore](https://github.com/rav17/bookworm-bookstore) (public; feature directory remains `001-platform-foundation`) | **Date**: 2026-11-28 | **Spec**: [spec.md](./spec.md) (approved 2026-11-28)

**Input**: Feature specification from `specs/001-platform-foundation/spec.md`

## Summary

Deliver the empty-but-correct backend that every later Book Worm feature builds on: a Spring Boot 4.1.3 / Java 25 service that starts from one documented command, reports database-backed health, applies a versioned PostgreSQL baseline through Flyway, and is guarded by one verification command. The OpenAPI 3.1 contract (`api/openapi.yaml`) is the source of truth: controllers implement generated interfaces, and a conformance test fails the build on drift. Cross-cutting concerns are fixed once: RFC 9457 problem responses with stable codes and a correlation id, deny-by-default security (CSRF, CORS, headers), structured logs with no secrets, fail-fast configuration, and Spring Modulith plus ArchUnit boundary checks for the six business areas. No business table, entity, login or UI ships in F-001. See [research.md](./research.md) for the decisions (R-01..R-15), the deviations from the standards, and the nine spikes (S-1..S-9) that must pass before dependent tasks proceed. Changes made after task generation are listed under "Plan changes recorded after task generation" below.

## Technical Context

**Language/Version**: Java 25 (Temurin 25.0.5.1, installed and verified); Spring Boot 4.1.3 via `spring-boot-starter-parent`; Maven Wrapper pinned to 3.9.16.

**Primary Dependencies**: `spring-boot-starter-webmvc`, `-validation`, `-security`, `-data-jpa`, `-flyway` with `flyway-database-postgresql` and the PostgreSQL driver; `openapi-generator-maven-plugin` 7.28.0; Spring Modulith 2.1.3 (`spring-modulith-api` at **compile** scope because `@ApplicationModule` is used in main-source `package-info.java` files; `spring-modulith-starter-test` at test scope) and ArchUnit 1.4.2, the core `archunit` artifact at test scope (the version Modulith resolves; not `archunit-junit5`, see research R-05 and spike S-3); `org.webjars:swagger-ui` 5.36.0 (local profile only). Versions of Flyway, Hibernate, Spring Security, Jackson, HikariCP and JUnit come from the Boot BOM and are not pinned by hand. No Actuator, no springdoc, no Lombok.

**Storage**: PostgreSQL 18 (local service or container for running; Testcontainers `postgres:18` for tests). Flyway owns the schema; Hibernate `ddl-auto=validate`; `open-in-view=false`.

**Testing**: JUnit 6, Spring Boot test slices, Testcontainers 2.0.5 on Podman (real PostgreSQL, no H2), Spring Security test, swagger-parser for contract conformance, Modulith `verify()` and ArchUnit for structure.

**Target Platform**: Developer workstation (Windows 11, PowerShell) and Linux CI-equivalent; no cloud deployment in F-001.

**Project Type**: Web service (backend module of a web application; the React UI is F-009).

**Performance Goals**: Health reflects database loss within 30 s and recovery without restart (SC-007); empty database to latest schema in 1 minute or less (SC-006); verification command in 5 minutes or less (SC-002); clean-checkout to healthy service in 10 minutes or less (SC-001). No throughput target is mandated.

**Constraints**: Secrets never in the repository, logs or error bodies; JSON request bodies bounded to 1 MiB by default; health result cached 2 s so anonymous floods stay cheap; anonymous callers see only `{"status":"UP"}` or a generic 503 problem response.

**Scale/Scope**: One service, six empty business areas plus a shared `platform` area, one contracted operation (`GET /api/v1/health`), one baseline migration with no tables.

**Environment status (updated 2026-12-02)**: the initial read-only check found 7.78 GiB free, working PostgreSQL 18.7 binaries but no configured default cluster, service or listener on 5432, and an existing rootful Podman WSL machine (client 6.1.4/server 6.0.2). T003 is satisfied without reinstalling. The approved image pulls completed. S-7 passed against PostgreSQL 18.7 after the approved Podman forwarding repair and Surefire UTC setting. T037, T043, T078 and T089 subsequently verified startup/recovery, the stopped-runtime guard, migration/checksum behavior, and clean-copy-to-health timing; T085 and T086 verified the full builds and seven injected faults; T090's runbook is complete. The pre-existing PostgreSQL files and `bookstore-postgres` container were preserved. T094 completed the Gitleaks and pattern scans: repository sources contain only the two intentional test-sentinel findings; Surefire reports and both T085 logs had no Gitleaks findings. Manual review found local Windows profile paths in generated Surefire XML, so SC-008 is not passed pending disposition/remediation of that finding. Remaining acceptance gaps are the opt-in NVD scan (T095), permission-denied unreadable-contract behavior (T097; malformed YAML and missing-file cases passed), and confirmation of specification owner/reviewers (T099). T098 now verifies that servlet error dispatch preserves 408 and 429 using additive stable codes; its focused tests passed. The 1,000-call/2-second health stress case passed (T096). FR-009 remains pending the repository/commit-policy decision (T100); no commit or push is authorized. See `tasks.md` for current outcomes; F-001 is not declared fully accepted.
**Status update (2026-12-03)**: T094's final rescan passed SC-008 after host-specific Surefire properties were excluded from XML and the retained T085 console logs were redacted. T095's opt-in Dependency-Check passed; T099 confirmed the specification owner and reviewer. T097's permission-denied unreadable-contract edge case passed in an isolated scratch copy, failing during OpenAPI generation before Java compilation. The user subsequently approved public `rav17/bookworm-bookstore`, local commits, and pushing `main`, superseding T100 for this delivery. T101 verified matching local/remote initial commit `913ee814a7ea0f7f178d5c8bcfd878f1a5f4fc45` and the committed contract, satisfying FR-009's version-control requirement. See `tasks.md` for evidence; implementation acceptance remains a separate reviewer decision.

**Subsequent S-7 finding (2026-12-02)**: approved PostgreSQL 18, Ryuk 0.14.0 and Alpine 3.17 pulls succeeded. The two initial smoke-test attempts failed at API discovery. After approval, the exact stale AF_UNIX reparse point was removed and the Podman machine restarted once; both named pipes then connected. PostgreSQL 18 rejected the host JVM's `Asia/Calcutta` timezone, so Surefire now starts tests with `-Duser.timezone=UTC`. The final smoke test passed with Ryuk enabled: two test classes used distinct PostgreSQL 18.7 databases and verified each was dropped. No task containers or changes to the pre-existing container remained. T025/T026 are complete; other database acceptance checks remain pending, and the old 248-test full-build evidence predates this smoke test.

**T085 verification (2026-12-02)**: two full `clean verify` runs, including the T026 smoke test, passed in 85.721 s and 65.927 s with matching totals: 263 tests, 0 failures/errors, 2 intentional protected-operation sweep skips. The user approved allowing exactly these two skips because F-001 has no protected operations and fixture denial is covered by T057. No test containers remained after either run; see the approval and evidence in `tasks.md`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / standard | Gate | Result (pre-research) | Result (post-design) |
|---|---|---|---|
| I Intent Before Implementation | Approved spec with testable criteria precedes code; plan holds the how | PASS: spec approved 2026-11-28; no code written | PASS: no application code exists; contracts are drafts under `specs/` |
| II Evidence-Based Brownfield | Greenfield; baseline recorded | PASS: nothing to preserve; environment state recorded in spec Assumptions | PASS |
| III Verifiable Outcomes | Each SC maps to a check; actual results recorded | PASS: SC-001..008 map to tasks in the next phase (verification table lives in `tasks.md`) | PASS: [quickstart.md](./quickstart.md) lists each runnable check; unrun items are marked unverified |
| IV Bounded Exploration | Spikes have a question, fallback and exit | PASS: S-1..S-9 in research.md each have a fallback; spikes are early tasks, not production code | PASS |
| V Explicit Review and Scope Control | Gate before tasks; no unrequested mandates | PASS: plan gate pending; deviations listed; fallback needing approval is flagged | PASS: gate to be presented with full details |
| VI Stack and standards | Standards section 10 checklist | PASS with deviations: see checklist below | PASS with deviations |

### Engineering-standards section 10 checklist (the Constitution Check for this plan)

Items are quoted from [docs/engineering-standards.md](../../docs/engineering-standards.md) section 10. "N/A" means F-001 ships nothing the item governs; the item is carried to the named feature, not dropped.

| Group | Checklist item | F-001 answer |
|---|---|---|
| Contract & structure | Traceable to a requirement id and acceptance criterion | PASS: every task will cite FR/SC ids; the verification table in `tasks.md` links them |
| Contract & structure | OpenAPI updated first; controllers implement generated interfaces | PASS: R-01; `skipDefaultInterface=true` makes an unimplemented operation a compile error |
| Contract & structure | Package-by-feature; no cross-module repository/entity access; constructor injection only | PASS: R-05; Modulith `verify()` plus ArchUnit; meta-test proves the guard fires |
| Contract & structure | No JPA entity crosses the controller boundary; explicit DTOs | PASS: ArchUnit rule (R-05); no entity ships in F-001 |
| Persistence | New Flyway migration per change; `ddl-auto=validate`; `open-in-view=false` | PASS: R-10 |
| Persistence | Money `NUMERIC` + currency / `BigDecimal`; LAZY associations; indexed FKs | N/A: no table or entity in F-001 (FR-006); carried to F-002..F-004 |
| Persistence | DB constraints back the invariants | N/A: no business invariants yet; carried to F-003/F-004 |
| Security | Deny-by-default `SecurityFilterChain`; method security with ownership checks | PASS for the chain (R-06); ownership checks N/A until F-002+ (no user-owned resource) |
| Security | Argon2id via `DelegatingPasswordEncoder`; generic auth errors; throttling | N/A: no login in F-001 (F-002). The deny-all `UserDetailsService` stops Boot creating a generated password (R-06) |
| Security | Client never supplies price, total, role, status or owner | N/A: no such field exists yet; carried to F-004/F-005 |
| Security | State machine and `Idempotency-Key` for checkout/pay | N/A: F-004/F-005 |
| Security | Atomic stock updates; row locks for balances | N/A: F-003/F-004 |
| Security | PAN/CVV/passwords/tokens/secrets never stored or logged; `PaymentGateway` port | PASS for secrets and logging (R-07, R-09; log-sentinel test, SC-008); payment port N/A until F-005 |
| Security | Problem Details without stack trace/SQL; explicit CORS origins; actuator/Swagger/SBOM off or authenticated | PASS with a recorded, user-approved exception: Swagger UI is public **only** under the `local` Spring profile (no flag that another environment could set); no Actuator exists; the SBOM is a build artefact and is not served; CORS rejections and exception logging are covered by R-03/R-06 (R-02, R-03, R-06, R-08) |
| Security | No secrets in git; dependencies BOM-managed or pinned; pass Dependency-Check | PASS for the checked delivery: T101 scanned the staged snapshot and outgoing `main` history, finding only two reviewed test-only sentinels and zero unexpected findings; managed commit/push hooks reported no secrets. T094 captured reports/logs passed SC-008. T095 Dependency-Check passed with 0 reported vulnerabilities across 56 dependency entries. |
| Quality | Tests for new behaviour: unit, slice, PostgreSQL Testcontainers, 401/403/cross-user; no H2 | PASS in design (R-11); cross-user N/A until F-002. Cannot be executed until Podman works (environment status above) |
| Quality | Time from `Clock`; no `double` for money; no commented-out code or unexplained suppressions | PASS: `Clock` bean in `platform`, used by the health cache |
| Quality | Actual commands and results recorded; unrun checks listed as not run | PASS: Principle III; see [research.md](./research.md) section E and the verification table to be created in `tasks.md` |

**Re-check after Phase 1 design (2026-11-28)**: no new violations. Design changes made during Phase 1 and after the independent plan review are reflected above and in research.md: the health endpoint's 503 is a standard problem response; the local configuration file is a single git-ignored `config/application-local.yml` seeded from a committed example (a committed file of that name would be silently ignored); the docs page lives under `/docs/**` and is served only under the `local` profile, with no flag to flip (spike S-8); unexpected exceptions are logged without messages (FR-017); CORS rejections and anonymous CSRF failures render as standard problems and 401 (FR-011, FR-013); database-backed tests get a fresh database per test class in a per-run disposable container (FR-008); the secret scan uses `gitleaks directory`.

**Known limit of SC-003 in F-001**: the contract contains one operation and it is public, so the anonymous sweep over contracted operations is vacuously true today. The mechanism is instead proven by the test-only fixture and by anonymous calls to unknown paths (401); the sweep becomes meaningful from F-002.

## Project Structure

### Documentation (this feature)

```text
specs/001-platform-foundation/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output: decisions R-01..R-15, spikes S-1..S-9
├── data-model.md        # Phase 1 output: configuration, schema baseline, error, health concepts
├── quickstart.md        # Phase 1 output: prerequisites, run, verify, fault injection, troubleshooting
├── contracts/
│   └── openapi.yaml     # Phase 1 output: draft skeleton contract (copied to api/openapi.yaml in implementation)
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
api/
└── openapi.yaml                         # source-of-truth contract (authored from contracts/openapi.yaml)

backend/
├── mvnw, mvnw.cmd, .mvn/wrapper/        # Maven Wrapper (3.9.16); `.mvn/jvm.config` only if a spike shows it is needed (T006)
├── pom.xml                              # parent spring-boot-starter-parent 4.1.3; java.version 25; enforcer (Java/Maven versions, banned in-memory databases); generator; opt-in security-scan profile
├── config/
│   └── application-local.example.yml    # committed; placeholders only. Copy to config/application-local.yml (git-ignored); it is read only when the `local` profile is active
├── src/main/resources/
│   ├── application.yml                  # placeholders without defaults; hardening settings
│   └── db/migration/V1__baseline.sql    # no business tables
├── src/main/java/com/bookworm/
│   ├── BookWormApplication.java
│   ├── platform/                        # shared kernel (not a business area)
│   │   ├── config/                      # AppProperties (validated record), PlatformConfig (Clock bean)
│   │   ├── correlation/                 # CorrelationIdFilter
│   │   ├── docs/                        # DocsResourceConfig (@Profile("local") resource handlers for /docs/**)
│   │   ├── error/                       # ProblemFactory, ApiExceptionHandler, ServiceUnavailableException, ProblemErrorController (S-9); uses the generated ErrorCode
│   │   ├── health/                      # HealthController (implements generated PlatformApi), HealthService (cached result), DatabaseProbe
│   │   ├── security/                    # SecurityConfig, CorsConfig, ProblemAuthenticationEntryPoint, ProblemAccessDeniedHandler, deny-all UserDetailsService
│   │   └── web/                         # BoundedBodyFilter, PayloadTooLargeException
│   ├── contract/                        # package-info.java only; generated interfaces (com.bookworm.contract.api) and DTOs (com.bookworm.contract.model) land in target/; package marked as an open module
│   ├── member/  package-info.java       # empty business areas, each declared with @ApplicationModule
│   ├── store/   package-info.java
│   ├── catalog/ package-info.java
│   ├── order/   package-info.java
│   ├── payment/ package-info.java
│   └── shipping/ package-info.java
└── src/test/
    ├── java/com/bookworm/
    │   ├── support/                     # ContainerRuntimeGuard, ContainerRuntimeProbe, TestImages, TestDatabases, DedicatedPostgres, DatabaseBackedTest; fixtures/ (test-only controller and security config, never component-scanned)
    │   ├── architecture/                # ModuleBoundaryTest (verify), ArchitectureRules + ArchitectureRulesTest, GuardMetaTest
    │   ├── contract/                    # ContractConformanceTest (drift + anonymous sweep), ResponseShapeTest, drift helper
    │   ├── platform/                    # slice and integration tests: health, errors, security, headers, CORS/CSRF, limits, logs, docs exposure
    │   └── persistence/                 # migration-from-empty, idempotent restart, checksum tamper, schema mismatch, failed migration
    ├── java/bookwormfixture/            # violating and mismatched fixtures, outside com.bookworm so no scan can pick them up
    └── resources/                       # test configuration and fixture migrations only; no secrets

docs/                                    # existing: solution-plan.md, engineering-standards.md; runbook content comes from quickstart.md
frontend/                                # not created in F-001 (F-009)
```

**Structure Decision**: Web application layout with the backend as a single Maven module under `backend/` and the contract at `api/openapi.yaml`, so the future React UI under `frontend/` can consume the same file. One deployable, package-by-feature modules (not Maven sub-modules), because the six areas share one database and one release; Spring Modulith and ArchUnit enforce the boundaries the build would otherwise get from separate artefacts. `platform` is the only shared package and holds no business logic. The `frontend/` directory is intentionally absent until F-009.

## Plan changes recorded after task generation

Task generation and the analysis (2026-11-28) found places where the approved tasks refine this plan. The original refinements below were recorded before implementation and did not change the specification. Approval: they were listed as review notes 1 to 3 of the tasks gate and approved with `tasks.md` as written on 2026-11-28; the reconciliation edit itself was approved at the analysis gate ("Fix HIGH and MEDIUM findings") on the same date. Later implementation findings, including the subsequently approved FR-011 amendment, are recorded separately below.

| # | Change | Why | Where |
|---|---|---|---|
| 1 | New gap G-1 and spike **S-9**: Tomcat-level errors, firewall-rejected URLs and the container `/error` dispatch may bypass the advice. Add `ProblemErrorController` and a rejected-request handler if feasible, otherwise record an accepted limitation | FR-011 and FR-014 say "every error response" | T064, T069, T070, T071; research.md S-9 |
| 2 | Enforcer `bannedDependencies` for H2, HSQLDB and Derby | FR-008 forbids in-memory substitutes; this enforces it instead of only intending it | T040 |
| 3 | The generated `com.bookworm.contract.model.ErrorCode` is used; there is no hand-written enum. The generated interface for tag `Platform` is expected to be `PlatformApi` (confirmed in S-1) | One source of truth (R-01) | T013, T022, T034 |
| 4 | `spring-modulith-api` is at **compile** scope (not test) | `@ApplicationModule` is used in main-source `package-info.java` files | T079 |
| 5 | Test fixtures live under the root package `bookwormfixture` (violating and mismatched classes) or are registered only by an explicit `@Import`; fixture paths never start with `/api/` | A fixture under `com.bookworm` would be scanned into every context | tasks.md conventions, T056, T075, T084 |
| 6 | Database test harness classes are `TestDatabases`, `DedicatedPostgres` and `DatabaseBackedTest` (plus the guard classes); the `PostgresContainerConfig (@ServiceConnection)` sketch is replaced. The per-class JDBC URL mechanism is decided in S-7 | Per-class fresh database and a dedicated pausable container (R-11) | T024, T025, T026 |
| 7 | Package names: `platform/web` (`BoundedBodyFilter`), `platform/docs` (`DocsResourceConfig`), `platform/config` (`AppProperties`, `PlatformConfig`); the docs handler is no longer in `config` | Clearer package-by-feature naming | layout above |
| 8 | `.mvn/jvm.config` is created only if a spike shows it is needed (T006 records "not needed" otherwise); the compiler `release` follows `java.version` 25 through the Boot parent | Avoid an unneeded file | T006, T007 |
| 9 | Documentation stays at `/docs/**` (an interim task draft used `/api-docs/**` and was corrected at the analysis gate); `swagger-initializer.js` lives in `src/main/resources/docs/` | R-02 and quickstart check 5 already fix `/docs` | T045, T050..T053, T055 |
| 10 | `swagger-parser` is pinned to 2.1.49; FR-019 (a SHOULD) is met in part: the vulnerability report comes only from the opt-in `-Psecurity-scan` profile with `NVD_API_KEY` | R-13 documents why the default `verify` stays fast; the verification table states it as partial | T007, T041, T088 |

### Implementation reconciliation (T091, 2026-12-02)

This records existing code and decisions, not new runtime changes. Source inspection confirmed the original refinements: generated contract types, module API scope, dependency bans, fixture layout, package names, local docs and scan profile. No `.mvn/jvm.config` was needed. The harness uses `@DynamicPropertySource`, not `@ServiceConnection`; its real database lifecycle remains unverified until S-7.

| Outcome / refinement | Rationale and rejected alternative | Evidence and decision status |
|---|---|---|
| Generator input uses `${project.baseUri}../api/openapi.yaml`; contract remains OpenAPI 3.1.0 | The raw filesystem path failed URI parsing because the workspace contains spaces; a dialect downgrade was unnecessary | S-1 / T013; existing fix within the approved generator task |
| Security handlers write via `ProblemWriter`; advice rethrows security exceptions. One customized `CorsFilter` is inserted before CSRF and the default CORS configurer is disabled | Filter-level failures bypass MVC advice; duplicate CORS filters produced a plain-text rejection. The `handlerExceptionResolver` route was not attempted, not shown to fail | S-2 / T071; planned direct-writer fallback retained, US4 gate accepted 2026-12-01 |
| `ProblemErrorController`, firewall rejection handler and ERROR-dispatch authorization added; Tomcat-only parsing errors retain bare HTML 400 | Servlet/firewall errors can be normalized; the two measured pre-application errors never enter those handlers | S-9 / T064/T069; FR-011 amendment approved at US4 gate 2026-12-01, SC-004 consequential alignment retained on the recommendation |
| `NOT_ACCEPTABLE` added to the authored contract and mapped to 406 in MVC and servlet error handling; `info.version` remains 0.1.0 | Preserve the client-error status and standard problem shape instead of uncontracted Spring pass-through | T065, `ProblemFormatTest`, `ContainerLevelErrorTest`; additive contract decision approved at US4 gate 2026-12-01 |
| Servlet error dispatch maps 408/429 to `REQUEST_TIMEOUT`/`TOO_MANY_REQUESTS` and preserves the original client statuses | Avoid turning client errors into 500 responses; no timeout or rate-limiting producer is introduced | T098; `ProblemFactoryTest` and `ContainerLevelErrorTest` passed (43 tests); user delegated the decision to project judgment on 2026-12-02 |
| `RequiredSettingsEnvironmentPostProcessor` checks the winning unresolved datasource settings before binding | Boot preserved an unresolved placeholder and emitted an unhelpful JDBC error. Names-only validation satisfies FR-003 without adding a `FailureAnalyzer` | S-5.1 / T030/T036; T090 corroborated missing-variable startup and documented early plain-text output |
| Validator dependency uses the relocated `openapi-request-validator-mockmvc` 3.0.0 artifact | Upstream relocated the old `swagger-request-validator-*` coordinates. Existing validator APIs work with the current contract; a schema-only fallback was unnecessary | S-4 / T049/T054 and T048 slice; full database-backed conformance still pending |
| ArchUnit 1.4.2 core artifact with plain JUnit Jupiter replaces `archunit-junit5`; no version override or marker types | Boot uses JUnit 6; the old JUnit 5 engine needs Platform 1.x. `archunit-junit6` starts at 1.5.x and would break convergence with Modulith's 1.4.2 | S-3 / T079-T084; deviation accepted at US6 gate 2026-12-02. Additional controller/entity, Clock and Java 25 `IO` guards and mutation evidence are recorded in T083/T084 |
| Docs-only CSP permits same-origin stylesheets and one verified Swagger UI inline style block via `style-src-elem 'self' 'sha256-RL3ie0nH+Lzz2YNqQN83mnU0J1ot4QL7b99vMdIX99w='` | Browser evidence showed a 69-byte style element generated by the Swagger bundle. The exact hash is narrower than `unsafe-inline`; API CSP and script policy remain unchanged | S-8 / T055 (2026-12-02); exact policy passed focused tests and a real browser check. Recheck the hash when upgrading Swagger UI |

T090's runbook corrections document existing configuration precedence and distinguish observed failures from target behavior; they do not change datasource settings or claim database recovery. The unresolved checks and error-status mapping follow-up are listed in [research.md section E](./research.md#e-not-verified--not-researched). T091 does not close T092 or the environment-blocked acceptance criteria.

## Complexity Tracking

No Constitution Check violations: the deviations from the engineering standards (research.md section C) are rationalised choices that remove components or consolidate tools rather than add them, and none conflicts with a constitution principle. Nothing to justify.
