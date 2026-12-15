# Design Document

## Overview

Deliver the empty-but-correct backend that every later Book Worm feature builds on: a Spring Boot 4.1.3 / Java 25 service that starts from one documented command, reports database-backed health, applies a versioned PostgreSQL baseline through Flyway, and is guarded by one verification command. The OpenAPI 3.1 contract (`api/openapi.yaml`) is the source of truth: controllers implement generated interfaces, and a conformance test fails the build on drift. Cross-cutting concerns are fixed once: RFC 9457 problem responses with stable codes and a correlation id, deny-by-default security (CSRF, CORS, headers), structured logs with no secrets, fail-fast configuration, and Spring Modulith plus ArchUnit boundary checks for the six business areas. No business table, entity, login or UI ships in F-001. See [research.md](#research) for the decisions (R-01..R-15), the deviations from the standards, and the nine spikes (S-1..S-9) that must pass before dependent tasks proceed. Changes made after task generation are listed under "Plan changes recorded after task generation" below.

**Delivery branch**: `main` in [rav17/bookworm-bookstore](https://github.com/rav17/bookworm-bookstore) (public; feature directory remains `001-platform-foundation`) | **Date**: 2026-11-28 | **Spec**: [spec.md](requirements.md) (approved 2026-11-28)

**Input**: Feature specification from `specs/001-platform-foundation/spec.md`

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

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / standard | Gate | Result (pre-research) | Result (post-design) |
|---|---|---|---|
| I Intent Before Implementation | Approved spec with testable criteria precedes code; plan holds the how | PASS: spec approved 2026-11-28; no code written | PASS: no application code exists; contracts are drafts under `specs/` |
| II Evidence-Based Brownfield | Greenfield; baseline recorded | PASS: nothing to preserve; environment state recorded in spec Assumptions | PASS |
| III Verifiable Outcomes | Each SC maps to a check; actual results recorded | PASS: SC-001..008 map to tasks in the next phase (verification table lives in `tasks.md`) | PASS: [quickstart.md](#testing-strategy) lists each runnable check; unrun items are marked unverified |
| IV Bounded Exploration | Spikes have a question, fallback and exit | PASS: S-1..S-9 in research.md each have a fallback; spikes are early tasks, not production code | PASS |
| V Explicit Review and Scope Control | Gate before tasks; no unrequested mandates | PASS: plan gate pending; deviations listed; fallback needing approval is flagged | PASS: gate to be presented with full details |
| VI Stack and standards | Standards section 10 checklist | PASS with deviations: see checklist below | PASS with deviations |

### Engineering-standards section 10 checklist (the Constitution Check for this plan)

Items are quoted from [docs/engineering-standards.md](../../../docs/engineering-standards.md) section 10. "N/A" means F-001 ships nothing the item governs; the item is carried to the named feature, not dropped.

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
| Quality | Actual commands and results recorded; unrun checks listed as not run | PASS: Principle III; see [research.md](#research) section E and the verification table to be created in `tasks.md` |

**Re-check after Phase 1 design (2026-11-28)**: no new violations. Design changes made during Phase 1 and after the independent plan review are reflected above and in research.md: the health endpoint's 503 is a standard problem response; the local configuration file is a single git-ignored `config/application-local.yml` seeded from a committed example (a committed file of that name would be silently ignored); the docs page lives under `/docs/**` and is served only under the `local` profile, with no flag to flip (spike S-8); unexpected exceptions are logged without messages (FR-017); CORS rejections and anonymous CSRF failures render as standard problems and 401 (FR-011, FR-013); database-backed tests get a fresh database per test class in a per-run disposable container (FR-008); the secret scan uses `gitleaks directory`.

**Known limit of SC-003 in F-001**: the contract contains one operation and it is public, so the anonymous sweep over contracted operations is vacuously true today. The mechanism is instead proven by the test-only fixture and by anonymous calls to unknown paths (401); the sweep becomes meaningful from F-002.

## Complexity Tracking

No Constitution Check violations: the deviations from the engineering standards (research.md section C) are rationalised choices that remove components or consolidate tools rather than add them, and none conflicts with a constitution principle. Nothing to justify.

## Research

### Phase 0 Research: Platform Foundation (F-001)

**Date**: 2026-11-28 | **Spec**: [spec.md](requirements.md) | **Standards**: [docs/engineering-standards.md](../../../docs/engineering-standards.md)

Evidence tags: **[V]** verified against a primary source during research (Maven Central metadata/POMs, the Spring Boot 4.1.3 BOM, official docs/release notes); **[I]** inferred or recalled unless a later result explicitly resolves it; **[S-n]** identifies the spike required before relying on that item. The initial research predates application code. Implementation now exists: dated results in sections B2, D and E supersede the original hypotheses without erasing them. Last reconciled: 2026-12-02 (T091).

#### A. Verified version baseline

| Item | Decision | Evidence |
|---|---|---|
| Java | 25 (Temurin 25.0.5.1, installed) | `java -version` output "25.0.5.1 2026-11-17 LTS" [V] |
| Spring Boot | **4.1.3** via `spring-boot-starter-parent` | Newest 4.1.x on Central [V]; the parent sets `java.version` to 17, so override it to 25 [V] |
| Maven | Maven Wrapper pinned to **3.9.16** (newest 3.9.x; Maven 4 is only an RC on Central) | Central metadata [V] |
| Managed by the 4.1.3 BOM | Flyway 12.4.0, Testcontainers 2.0.5, Hibernate 7.4.15.Final, Spring Security 7.1.3, Spring Framework 7.0.11, Jackson 3.1.8, PostgreSQL driver 42.7.14, JUnit 6.0.3, Mockito 5.23.0, HikariCP 7.0.2, Tomcat 11.0.27, Micrometer 1.17.3 | `spring-boot-dependencies-4.1.3.pom` [V]. Do not pin these by hand |
| Not BOM-managed (pin) | openapi-generator-maven-plugin **7.28.0**; maven-enforcer-plugin **3.7.0**; dependency-check-maven **13.0.0**; cyclonedx-maven-plugin **2.9.3** (config already in the Boot parent); Spring Modulith **2.1.3**; `org.webjars:swagger-ui` **5.36.0** | Central metadata [V]. Modulith 2.2.0 is newest but targets Boot 4.2; 2.1.3 depends on Boot 4.1.3 + ArchUnit 1.4.2 [V] |
| PostgreSQL | 18 (image `postgres:18`) | Decision D-4; Flyway 12 lists PostgreSQL 12-18 [V] (standards §1) |

At the research date Boot 4.2.0 was the newest GA, but D-4 chose 4.1.3. A later upgrade needs compatibility review of Modulith, generator flags, test starters and managed libraries; changing only the parent is not verified as sufficient.

#### B. Decisions

Each decision lists the rationale and the alternative rejected. IDs are referenced from [plan.md](design.md).

##### R-01 Contract-first with `openapi-generator` (spring generator), interfaces only
- **Decision**: `api/openapi.yaml` is the source of truth. `openapi-generator-maven-plugin` 7.28.0, `generatorName=spring`, `interfaceOnly=true`, `skipDefaultInterface=true` (an unimplemented operation fails to compile), `useTags=true`, `useBeanValidation=true`, `useSpringBoot4=true`, `useJackson3=true`, `useJakartaEe=true`, `openApiNullable=false`, `documentationProvider=none`, `annotationLibrary=none`, `generateSupportingFiles=false`, `hideGenerationTimestamp=true`. Output stays in `target/generated-sources/openapi`.
- **Evidence**: the `spring` generator is stable and documents `useSpringBoot4`/`useJackson3`, with `useJackson3` allowed only together with `useSpringBoot4` [V] (<https://openapi-generator.tech/docs/generators/spring/>, via the research agent).
- **Contract dialect**: declare `openapi: 3.1.0` but stay inside the 3.0-compatible subset (no type arrays such as `[string, "null"]`, no `webhooks`, no `$ref` siblings, no `oneOf`/`anyOf`/`not`, no cookie parameters, no callbacks) because generator support for 3.1 is beta and its feature table may be stale. **[S-1]** proves that generation compiles; fallback is `openapi: 3.0.3`.
- **Validation**: the plugin has no standalone `validate` goal [I]; the `generate` goal parses the contract and fails on errors when `skipValidateSpec=false` (default) [I]. Spec-level validation is additionally covered by the conformance test (R-04), which parses the file with swagger-parser. No Node tooling is needed.
- **Draft validated (actual run, 2026-11-28)**: [contracts/openapi.yaml](#interfaces) passed `openapi-spec-validator` 0.9.0 (`...openapi.yaml: OK`, exit 0), and a copy with an unresolvable `$ref` failed it (exit 2), so the check does discriminate. This proves only that the file is valid OpenAPI 3.1; it says nothing about the Java generator (S-1) or swagger-parser. The tool ran in a throw-away venv that was deleted afterwards.
- **S-1 result (actual run, 2026-11-28)**: **PASS**, no fallback. Generator 7.28.0 with `useSpringBoot4` and `useJackson3` generated and compiled the 3.1.0 contract on Java 25 (`PlatformApi`, `HealthStatus`, `Problem`, `FieldError`, `ErrorCode`); the contract stays `openapi: 3.1.0`. One build detail: `inputSpec` must be `${project.baseUri}../api/openapi.yaml`, because the generator parses `inputSpec` as a URI and rejects a raw path containing a space (`Illegal character in path at index 37`). Evidence in [spikes.md](../../../specs/001-platform-foundation/spikes.md).
- **Rejected**: code-first springdoc (lets the spec drift; second source of truth); delegate pattern (extra indirection with no benefit yet).

##### R-02 Human-readable docs: Swagger UI webjar pointed at the contract file
- **Decision**: serve `org.webjars:swagger-ui:5.36.0` and the contract copied unchanged from `api/openapi.yaml` into the classpath at build time, only when the Spring profile `local` is active. There is deliberately **no `app.docs.*` property**: a flag that any environment variable could flip would let a non-local deployment publish the docs, contradicting the 2026-11-28 decision (docs public in local development only). A `WebMvcConfigurer` annotated `@Profile("local")` registers the resource handlers, and `SecurityConfig` adds the docs paths to the public list only when `Environment.acceptsProfiles(Profiles.of("local"))` is true. In any other profile the paths are not served and not public (FR-010, FR-012). Review finding 3 (2026-11-28) prompted this change.
- **Rationale**: no second, generated spec; no dependency whose Boot 4.1 compatibility is unproven (springdoc 3.2.1 says it supports Boot 4 but 4.1.x was not verified [V for version, S for compat]).
- **Note**: `spring.web.resources.add-mappings=false` also turns off the `/webjars/**` mapping, so the docs handler must be registered explicitly rather than relying on Boot's default.
- **Paths**: the UI is served at `/docs/index.html` and the contract at `/docs/openapi.yaml`. The handler maps `/docs/**` to our own `classpath:/docs/` first and then to the webjar's `META-INF/resources/webjars/swagger-ui/5.36.0/`, so our own `swagger-initializer.js` (pointing at `/docs/openapi.yaml`, kept in `backend/src/main/resources/docs/`, the same classpath folder that receives the contract copy at build time) overrides the webjar's sample-spec default. Whether Swagger UI 5.36.0 honours a `?url=` query parameter was not verified, which is why an own initializer is used. **[S-8]** proves the page renders the contract under the docs-only CSP.
- **S-8 result (T055, 2026-12-02)**: integrated Chromium confirmed Swagger UI 5.36.0 injects one inline style block (69 bytes, SHA-256 `RL3ie0nH+Lzz2YNqQN83mnU0J1ot4QL7b99vMdIX99w=`). The docs-only policy uses `style-src-elem 'self' 'sha256-...'`: same-origin CSS and only that exact block are permitted; arbitrary inline styles and scripts remain blocked. The local-profile page loaded all seven resources, listed `GET /api/v1/health`, and had no console CSP errors. Without `local`, `/docs/index.html` returned 401 `AUTHENTICATION_REQUIRED`. Attempts with `style-src-attr` and a hash-only `style-src-elem` showed why the final directive must include both `'self'` and the hash; see [spikes.md](../../../specs/001-platform-foundation/spikes.md).
- **Rejected**: springdoc-openapi-starter-webmvc-ui (generates a competing spec, extra autoconfiguration surface).

##### R-03 Standard error model: RFC 9457 Problem Details with stable `code` and `correlationId`
- **Decision**: one `@RestControllerAdvice` extending `ResponseEntityExceptionHandler` produces `application/problem+json` with the standard fields plus two extension members: `code` (stable enum, listed in the contract) and `correlationId`. Do **not** also set `spring.mvc.problemdetails.enabled`, to avoid two competing handlers [I]. Stable codes: `AUTHENTICATION_REQUIRED`, `ACCESS_DENIED`, `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `UNSUPPORTED_MEDIA_TYPE`, `METHOD_NOT_ALLOWED`, `NOT_FOUND`, `PAYLOAD_TOO_LARGE`, `SERVICE_UNAVAILABLE` (database not reachable, used by the health endpoint), `INTERNAL_ERROR`, `NOT_ACCEPTABLE` (406, added additively on 2026-12-01 at the US4 gate, T065), `REQUEST_TIMEOUT` (408), and `TOO_MANY_REQUESTS` (429, added with T098 on 2026-12-02).
- **Rationale**: the base class already maps the standard MVC exceptions (415, 400, 405, 404, `HandlerMethodValidationException`) to `ProblemDetail` [I, from framework knowledge; confirmed behaviour by test in F-001]. A catch-all `@ExceptionHandler(Exception.class)` returns a generic 500 with no internals. **Logging of unexpected exceptions is sanitised (FR-017)**: exception messages can carry credentials, JDBC URLs or personal data (for example a driver message or a bound value), so the log entry carries the correlation id, the exception class names along the cause chain and the stack frames, but **not** `getMessage()` of any exception in the chain. A test throws exceptions whose messages contain secret, card-like and email sentinels and asserts none reaches the log. Validation errors list field names and reasons but never rejected values.
- **Security-chain errors**: exceptions raised inside the filter chain do not reach `@ControllerAdvice` by themselves. The `AuthenticationEntryPoint` (401) and `AccessDeniedHandler` (403) delegate to the `handlerExceptionResolver` bean so the same advice renders them; `@ExceptionHandler` methods for `AuthenticationException` and `AccessDeniedException` live in the advice. **[S-2]** proves the 401/403 bodies and media type. **S-2 result (2026-11-29)**: the planned fallback was taken instead: `ProblemAuthenticationEntryPoint` and `ProblemAccessDeniedHandler` write the problem directly through `ProblemWriter`, and the advice re-throws `AuthenticationException` and `AccessDeniedException` so `ExceptionTranslationFilter` answers them. The direct route also covers filter-level failures that never reach MVC (see [spikes.md](../../../specs/001-platform-foundation/spikes.md) S-2).
- **Anonymous CSRF failures are 401, not 403 (FR-013)**: Spring Security's `CsrfFilter` runs before authorization and calls the `AccessDeniedHandler` directly, so an anonymous state-changing call without a token would otherwise get 403. Our single `AccessDeniedHandler` therefore checks the caller: anonymous (or no authentication) renders `AUTHENTICATION_REQUIRED` 401, authenticated renders `ACCESS_DENIED` 403 (including a missing or bad CSRF token). CSRF protection stays enabled for authenticated callers. Tests cover both cases. Review finding 5 prompted this.
- **CORS rejections are problems too (FR-011)**: verified in Spring Framework 7.0.11 source that `DefaultCorsProcessor.rejectRequest` sets 403 and writes the plain text `Invalid CORS request`, bypassing the advice. Design: supply a `CorsFilter` bean whose `CorsProcessor` is a `DefaultCorsProcessor` subclass overriding `rejectRequest` to emit the standard `ACCESS_DENIED` problem with `correlationId` (Spring Security uses a `CorsFilter` bean named `corsFilter` when present [I]). Tests: disallowed origin, disallowed method and disallowed preflight headers all return `application/problem+json`. Part of **[S-2]**; fallback is a small own filter placed after the correlation filter that performs the origin check itself. Review finding 2 prompted this.

##### R-04 Drift detection in three layers
1. **Compile time**: controllers implement generated interfaces; missing or changed signatures fail the build.
2. **`ContractConformanceTest`** (no extra libraries beyond swagger-parser, test scope): parse `api/openapi.yaml`, enumerate (method, path) pairs, compare with Spring's `RequestMappingHandlerMapping`; fail on any contracted operation without a handler and on any `/api/**` handler not in the contract. The same test sweeps every contracted operation anonymously and asserts 401 except the explicit public list (SC-003).
3. **Response-shape validation**: `com.atlassian.oai:swagger-request-validator-mockmvc` 3.0.0 on the health and error responses. Its compatibility with Boot 4/Jackson 3 could not be confirmed from its POM **[S-4]**; fallback is schema assertions through swagger-parser plus JSON-path assertions.
- **Rejected**: openapi-diff (compares contract versions, not implementation); `/v3/api-docs` comparison (needs springdoc, see R-02).

##### R-05 Module boundaries: Spring Modulith 2.1.3 `verify()` plus a few ArchUnit rules
- **Decision**: base package `com.bookworm`; modules are top-level packages: `member`, `store`, `catalog`, `order` (cart will live here, decided in F-004), `payment`, `shipping`; shared kernel `platform` (security, errors, health, config, correlation, `Clock`); generated contract code in `contract` (marked open). `ApplicationModules.of(BookWormApplication.class).verify()` fails the build on cycles and internal-access violations. Added ArchUnit rules: controllers do not depend on repositories; nothing in a `web` package exposes a JPA entity (relevant from F-002).
- **Evidence**: Modulith 2.1.3 targets Boot 4.1.3 and ArchUnit 1.4.2 [V]. ArchUnit 1.5.0 added Java 27 class files and 1.5.1 builds and tests on JDK 25 [V, release notes]; whether 1.4.2 reads Java 25 class files is **[S-3]**. If it does not, override `archunit.version` to 1.5.1. **Result (S-3, 2026-12-02)**: 1.4.2 reads the Java 25 classes (major version 69; ArchUnit's 1.4.1 release notes list Java 25 support), so no override. The core `com.tngtech.archunit:archunit` artifact is used with plain JUnit Jupiter tests instead of `archunit-junit5`, because Boot 4.1 runs JUnit 6 and the JUnit 5 engine of 1.4.2 needs JUnit Platform 1.14.2; `archunit-junit6` exists only from 1.5.x, which would break `DependencyConvergence` against Modulith's 1.4.2. Rejected: `archunit-junit5` 1.4.2; `archunit-junit6` 1.5.1 with a managed override of Modulith's ArchUnit.
- **Empty modules**: a package becomes a module only if it contains classes. Each module gets a `package-info.java` with `@ApplicationModule(displayName=...)`; whether Modulith detects a module that has only `package-info` is **[S-3]**; fallback is a small package-visible marker type per module. **Result (S-3)**: detected; no marker types.
- **Proof the guard works**: a meta-test runs `verify()` against a deliberately violating fixture under `src/test` and expects a failure (SC-002, FR-018).
- **Rejected**: ArchUnit alone (no module model, no later event/listener support); Modulith 2.2.0 (targets Boot 4.2).

##### R-06 Security baseline (no login yet)
- Deny by default: `authorizeHttpRequests`: permit `GET /api/v1/health`; permit the docs paths only when the `local` profile is active (R-02); `anyRequest().authenticated()`. `formLogin` and `httpBasic` are not enabled. No `WebSecurityConfigurerAdapter`.
- **Trap to avoid**: without a `UserDetailsService`/`AuthenticationManager` bean Boot's autoconfiguration creates an in-memory user with a **generated password printed to the log** [I, long-standing Boot behaviour]. Define a `UserDetailsService` that always throws `UsernameNotFoundException` so the autoconfiguration backs off and no credential is ever logged; a test asserts no "Using generated security password" line.
- CSRF stays enabled with `csrf.spa()` (cookie repository plus SPA request handler; `CsrfConfigurer.spa()` exists from Security 7.0 [I, S-2]); the actual login/session design is F-002.
- CORS: `CorsConfigurationSource` bean from `app.cors.allowed-origins` (default empty list means no cross-origin access); never `*` with credentials; allowed headers `Content-Type`, `X-XSRF-TOKEN`, `X-Correlation-Id`; expose `X-Correlation-Id`.
- Headers: keep Spring Security defaults (nosniff, frame options, cache control, HSTS on HTTPS); add `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` for API responses. The docs handler relaxes CSP for its own paths (Swagger UI needs scripts and styles) only under the `local` profile. `server.server-header` empty; `spring.web.error.include-*=never` (`include-exception=false`, a boolean) and `spring.web.error.whitelabel.enabled=false` (Boot 4 moved these from `server.error.*`; the old keys are deprecated at level `error` since 4.0.0, checked in the 4.1.3 configuration metadata on 2026-11-28).
- The 403 path is proven with a **test-only** controller and `@WithMockUser` under `src/test`; it never ships (FR-013).
- Boot 4 test support: `spring-boot-starter-webmvc-test` and `spring-boot-starter-security-test` exist at 4.2.0 on Central [V]; whether they have 4.1.3 builds is checked in S-2 (versions are BOM-managed). `@WebMvcTest` lives in `org.springframework.boot.webmvc.test.autoconfigure` in Boot 4 [I, standards §9].

##### R-07 Correlation id and structured logging
- **Decision**: a `OncePerRequestFilter` at highest precedence (so 401s carry it): accept an inbound `X-Correlation-Id` only if it matches `^[A-Za-z0-9._-]{8,64}$`, otherwise generate a UUID; put it in the MDC, echo it in the response header, remove it in `finally`; the advice copies it into the problem body. `logging.structured.format.console=ecs` emits MDC entries as fields [I, S-5]. No request or response bodies are logged; SQL logging stays off.
- **Rationale**: a client-supplied id is needed for support; Micrometer Tracing is more machinery (bridge, propagation) than F-001 needs and can be added later without changing the contract.
- **Secret hygiene**: a test starts the app with a sentinel secret value, exercises error paths, captures log output and asserts the sentinel, any card-like number and any email-like value never appear (SC-008). Unexpected exceptions are logged without their messages (R-03), and the test includes an exception whose message holds each sentinel, so a raw `log.error("...", ex)` regression fails the build.

##### R-08 Health endpoint: own controller, **no Actuator in F-001**
- **Decision**: `GET /api/v1/health` is a contracted operation implemented by a controller using a `DatabaseProbe` (`DataSource.getConnection().isValid(2)`). Healthy returns 200 `{"status":"UP"}`. Database unreachable returns 503 as a **standard problem response** (`code=SERVICE_UNAVAILABLE`, generic title, no detail), so FR-011 and SC-004 hold for every non-2xx response with no special case. Neither response carries internals. The result is cached for 2 seconds using the injected `Clock`, so repeated calls stay cheap (edge case) while loss is still detected well within 30 s (SC-007).
- **Why not Actuator**: Boot creates an endpoint bean only when it is both permitted and exposed [V, <https://docs.spring.io/spring-boot/reference/actuator/endpoints.html>], so "bean present, web off" is fragile; a contract-first endpoint keeps the OpenAPI document honest; with a custom `SecurityFilterChain` the default actuator lockdown backs off [V, standards §6]. **Deviation from standards §6 (expose health,info)**; revisit with a separate management port when metrics are wanted.
- **Detection time**: `spring.datasource.hikari.connection-timeout=3000`, `validation-timeout=2000`, `keepalive-time=30000`; JDBC URL options `connectTimeout=3&tcpKeepAlive=true` documented in the runbook. A blanket `socketTimeout` is deliberately **not** set because it would kill legitimate long queries later. Defaults of Hikari were not verified here [I]. **[S-5]** proves "database lost, health returns 503 within 30 s, and recovers" using a paused/stopped test container.

##### R-09 Configuration and fail-fast
- Secrets and environment-specific values come from placeholders **without defaults** in `application.yml`: `${BOOKWORM_DB_URL}`, `${BOOKWORM_DB_USER}`, `${BOOKWORM_DB_PASSWORD}`; Flyway uses `${BOOKWORM_DB_MIGRATION_USER:${BOOKWORM_DB_USER}}` and the matching password so local dev can use one role while production uses two. An unresolved placeholder aborts start-up naming the variable, not a value [I, S-5].
- The Boot parent filters `application*.yml` with `@` as delimiter [V]; therefore `${...}` placeholders are left for Spring, and `@` must not appear in those files.
- Non-secret settings (`app.cors.allowed-origins`, `app.http.max-body-bytes`, `app.health.cache-ttl`) are bound to a `@Validated @ConfigurationProperties("app")` record. **Never put a secret in a `@ConfigurationProperties` class**: Boot's binding failure report echoes the offending value [I]. **Observed (T016, 2026-11-28)**: the report echoes the value, as expected (`Property: app.health.cacheTtl` / `Value: "PT0S"`), and names the property in camelCase Java form rather than the kebab-case key.
- Local secrets live in `backend/config/application-local.yml` (loaded from `./config/` when running from `backend/`), which is git-ignored by the existing `application-local.yml` pattern; a committed `application-local.example.yml` shows the keys with placeholders only. Because that pattern matches at any depth, no committed file may use the name `application-local.yml`. Test harness secrets are generated per run.
- Actuator is absent, so `/env` and `/configprops` do not exist (nothing to sanitise).

##### R-10 Database and migrations
- Dependencies: `spring-boot-starter-flyway` plus `org.flywaydb:flyway-database-postgresql` plus the PostgreSQL driver; the bare `flyway-core` is insufficient in Boot 4 [V, standards §1, migration guide].
- `V1__baseline.sql` contains **no business tables** (FR-006). It holds only a documented schema hardening statement (`REVOKE CREATE ON SCHEMA public FROM PUBLIC;`), which is idempotent on PostgreSQL 18.
- `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.open-in-view=false`, `spring.flyway.clean-disabled=true`, `validate-on-migrate=true`.
- **Mismatch detection (FR-005)**: with no entities, `validate` compares nothing [I]. F-001 therefore proves detection two ways: (a) tampering with an applied migration's checksum makes Flyway refuse to start; (b) a **test-only** entity with no table makes Hibernate schema validation fail the context [I, S-6]. Real entity coverage begins in F-002.
- Roles: migration owner via `spring.flyway.user`/`password`; DML-only app role via `spring.datasource.*`. Creating the DML role is a runbook step for the local database; Testcontainers use one role.
- JPA is included now so the validation wiring and defaults exist before the first entity; no entity ships in F-001.

##### R-11 Test harness: Testcontainers 2.0.5 on Podman
- Coordinates [V]: `org.testcontainers:testcontainers-postgresql:2.0.5` and `org.testcontainers:testcontainers-junit-jupiter:2.0.5` (2.x modules carry the `testcontainers-` prefix; the old `postgresql` artifact name is gone); `org.springframework.boot:spring-boot-testcontainers`. Class and package: `org.testcontainers.postgresql.PostgreSQLContainer`, non-generic, constructor takes the image string `new PostgreSQLContainer("postgres:18")` [I, S-7]. Wire through a `@TestConfiguration(proxyBeanMethods = false)` bean with `@ServiceConnection`; one shared container constant for the image tag.
- Podman on Windows has no official Testcontainers page (the official page documents macOS/Linux only and says alternative runtimes are "not actively tested" [V, <https://java.testcontainers.org/supported_docker_environment/>]). Working hypothesis, **[S-7]**: start the Podman machine (WSL2) rootful (`podman machine init --rootful`), set `DOCKER_HOST=npipe:////./pipe/podman-machine-default` (confirm via `podman machine inspect --format "{{.ConnectionInfo.PodmanPipe.Path}}"`), `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`, and `TESTCONTAINERS_RYUK_DISABLED=true` only if Ryuk fails (disabling leaks containers if the JVM is killed).
- A `ContainerRuntimeGuard` runs before database-backed tests and **fails** (does not skip) with a message naming what is missing and the runbook section (US2 scenario 3).
- **Isolation (spec US2 scenario 2, FR-008)**: one disposable container per test run (random name and port, destroyed at the end, so two runs or two developers never share it and it never touches the developer's own database), plus a **fresh empty database per database-backed test class** created with a random name by a test support class and dropped afterwards; migrations run into it as the test needs. Tests that stop or pause the database (SC-007) get their **own dedicated container**, because pausing the shared one would break other classes. Within a class tests must not depend on each other's data. No H2. Interpretation to confirm at the gate: "each test" is applied per test class, because per-method databases would force a new Spring context for every method. Review finding 4 prompted this.
- **Fallback (needs your approval, not designed in detail)**: an opt-in `BOOKWORM_TEST_DB_URL` pointing at a local PostgreSQL 18 test database if Podman cannot be made to work.
- **Environment update (2026-12-02; initial snapshot)**: 7.78 GiB was free on C:. An existing rootful WSL Podman machine answered `podman info` (client 6.1.4, server 6.0.2); PostgreSQL 18.7 binaries existed but no default cluster/service was configured. At that point the cached PostgreSQL image was 15-alpine, not 18. Subsequent approved pulls cached PostgreSQL 18, Ryuk 0.14.0 and Alpine 3.17; 7.73 GiB remained free.
- **S-7 attempts 1 and 2; repair and pass**: attempt 1 used `DOCKER_HOST=npipe:////./pipe/podman-machine-default`; attempt 2 used `npipe:////./pipe/docker_engine`. Both failed API discovery. Restart events recorded both pipe listeners, then an AF_UNIX bind conflict on `$env:LOCALAPPDATA\Temp\podman\podman-machine-default-api.sock`. After approval, the exact AF_UNIX reparse point (tag `0x80000023`, timestamp unchanged) was removed and the machine restarted once. Podman reported `API forwarding listening on: npipe:////./pipe/docker_engine`; direct connections to both named pipes then succeeded. Attempt 3 reached PostgreSQL 18 but its JDBC startup failed on `TimeZone=Asia/Calcutta`. Attempts 4 and 5 passed after UTC was set for tests; `backend/pom.xml` now configures Surefire's JVM with `-Duser.timezone=UTC`. Attempt 5 passed both per-class database creation/context refresh/drop assertions with Ryuk enabled; only the pre-existing PostgreSQL 15 container remained afterward. No external database or network socket fallback was used. See T026 and S-7 for details.

##### R-12 Request hardening
- Header size: `server.max-http-request-header-size` (explicit 8 KB). Form-post limits do not bound JSON bodies [I]. A `BoundedBodyFilter` rejects a declared `Content-Length` above `app.http.max-body-bytes` (default 1 MiB) with 413 and wraps the stream to enforce the limit for chunked bodies; 413 renders as `PAYLOAD_TOO_LARGE`. No Boot property for a JSON body limit was confirmed [I, S-5].
- Unknown paths: authenticated callers get 404 problem; anonymous callers get 401 (deny-by-default avoids path enumeration).
- Malformed JSON, wrong types, unsupported media type and wrong method give 400/415/405 problems, never 500.

##### R-13 Supply chain and secrets
- **Maven Enforcer 3.7.0**: `requireJavaVersion [25,)`, `requireMavenVersion [3.9.9,)`, `banDuplicatePomDependencyVersions`, `requirePluginVersions`; `dependencyConvergence` added only if it passes cleanly with the Boot BOM [I].
- **OWASP Dependency-Check 13.0.0** in an opt-in profile `-Psecurity-scan` with `failBuildOnCVSS=7`; it needs an NVD API key in the `NVD_API_KEY` environment variable for acceptable runtime (3.5 s vs 8 s per-request delay [V via research agent]); the plugin's configuration page documents the parameter `nvdApiKey` (a bearer token) and warns that `-X` prints it [V, <https://dependency-check.github.io/DependencyCheck/dependency-check-maven/configuration.html>, checked 2026-11-28], so the profile passes `${env.NVD_API_KEY}` and is never run with `-X`. It is **not** in the default `verify` because without a key the first run is very slow. This satisfies FR-019 (SHOULD) only in part, with a documented command; the default build stays fast (SC-002, 5 minutes) and the verification table reports the default as partial.
- **SBOM**: CycloneDX 2.9.3; the Boot parent already supplies the execution and output location (`META-INF/sbom/application.cdx.json`) [V].
- **Secret scanner**: `gitleaks` 8.30.1 was installed through winget `Gitleaks.Gitleaks` after explicit approval on 2026-12-02 (T004). T094 ran `gitleaks directory` on a password-free working-tree copy, the 78 Surefire reports and both T085 logs. The report/log scans had zero findings; the working-tree scan found only the two expected T030 test password sentinels in their defining test sources. The synthetic AWS-key negative control was detected by the default `aws-access-token` rule; regex controls detected the fake card, email and phone values. The review found no email, phone or card data, but did find local Windows profile paths in generated Surefire XML (16,087 occurrences across 39 reports, predominantly system-property paths) and generalized the repository documentation paths. SC-008 remains not passed until the generated-report personal-data finding is resolved or dispositioned. **Command correction**: in gitleaks 8.30.1 `detect` is deprecated and, without `--no-git`, scans git history only, so with no commits it would scan nothing [V, `cmd/detect.go` in the v8.30.1 source, which maps the old `detect --no-git` to `gitleaks directory`]. Use `gitleaks directory <path>` for the working tree and `gitleaks git <path>` for history once commits exist. `directory` does not honour `.gitignore` [I], so the git-ignored local config file may be reported; that file holds the developer's real local password by design. Run the scan from a password-free copy and record exclusions.

##### R-14 Build, run and developer ergonomics
- Maven Wrapper generated with `mvn wrapper:wrapper`: the wrapper plugin 3.3.4 pins Maven 3.9.16; no system Maven is installed. **Decision (analysis gate, 2026-11-28): Method B**: download the official Maven 3.9.16 binary zip to a temporary folder, verify it against the published SHA-512 checksum, run `mvn wrapper:wrapper -Dmaven=3.9.16`, delete the temporary folder; Spring Initializr (keep only the wrapper files) is the fallback if B fails. The exact download command is shown for approval first (T006).
- Commands (PowerShell): `.\mvnw.cmd clean verify` (verification); `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"` (run) because PowerShell splits `-D` arguments containing dots without quotes [I]. Alternatively set `$env:SPRING_PROFILES_ACTIVE='local'`.
- Surefire runs unit/slice tests; database-backed tests are normal JUnit tests under `verify` (no separate Failsafe phase in F-001, to keep one command; revisit if the suite grows).
- `.mvn/jvm.config` only if a spike shows it is needed (T006 records "not needed" otherwise); the compiler `release` follows `java.version` 25 through the Boot parent; `-parameters` is already on via the parent [V].

##### R-15 Repository layout
Backend lives under `backend/`, the contract under `api/`, the frontend later under `frontend/` (F-009), documentation under `docs/`. `api/openapi.yaml` is **authored in F-001** (starting from the draft in [contracts/openapi.yaml](#interfaces)), and copied unchanged into the build.

#### B2. Refinements recorded after task generation (2026-11-28)

These change or extend the decisions above. They were listed at the tasks gate (review notes 1 to 3) and approved with `tasks.md` as written; they are mirrored in [plan.md](design.md) ("Plan changes recorded after task generation"). T091 checked them against the implementation on 2026-12-02, before S-7 had exercised the harness with PostgreSQL. Subsequent T026 evidence verifies the `@DynamicPropertySource` per-class connection settings and refresh/drop lifecycle against PostgreSQL 18.7. Later implementation refinements and their existing approvals are recorded in the plan's reconciliation table; none is newly authorized merely by this documentation update.

- **R-01 / R-03 (single source of truth for codes)**: the advice and handlers use the generated `com.bookworm.contract.model.ErrorCode`; no hand-written duplicate enum. The generated interface for tag `Platform` is expected to be `PlatformApi`; the real names are recorded by spike S-1 (T013).
- **R-03 (container-level errors, gap G-1 / S-9)**: the advice and the security handlers cover errors raised inside Spring MVC and the security chain. Tomcat-level failures, firewall-rejected URLs and the `/error` dispatch are tested (T064); if they are not standard problems, `ProblemErrorController` and a rejected-request handler are added (T069), otherwise the limitation is recorded.
- **R-05 (module API scope)**: `spring-modulith-api` is at compile scope because `@ApplicationModule` appears in main-source `package-info.java`; `spring-modulith-starter-test` and ArchUnit stay at test scope. If Modulith detects test support packages as modules, they are excluded or moved and the choice recorded (T081). **Result (T081/S-3, 2026-12-02)**: compile scope confirmed as required; test packages are never detected (`ApplicationModules.of(Class)` skips test classes), so nothing was excluded or moved.
- **R-04 (response-shape tooling)**: `swagger-parser` is pinned to 2.1.49 (newest on Central, 2026-11-28).
- **R-11 (harness shape)**: `TestDatabases` (one shared disposable container per run, a random-named empty database per test class), `DedicatedPostgres` (own container for pause tests) and `DatabaseBackedTest` replace the earlier `@ServiceConnection` sketch; the per-class JDBC URL mechanism is decided in S-7 (T026). Test fixtures live under the root package `bookwormfixture` or are `@Import`ed explicitly, so no scan reaches them.
- **R-13 (build-time enforcement)**: the Enforcer also bans `com.h2database:h2`, `org.hsqldb:hsqldb` and `org.apache.derby:*` so FR-008's ban on in-memory substitutes fails the build instead of relying on review (T040). This adds a rule; it does not conflict with a standard.

#### C. Deviations from the engineering standards (recorded for the approval gate)

| Standard | F-001 choice | Why |
|---|---|---|
| §6 Actuator exposes `health,info` | No Actuator; contract-first `GET /api/v1/health` | R-08 |
| §4.2 springdoc for UI/drift checks | Swagger UI webjar + conformance test; no springdoc | R-02, R-04 |
| §4.3 `spring.mvc.problemdetails.enabled=true` | Own advice only; property unset | R-03 |
| §2.2 "Spring Modulith **or** ArchUnit" | Modulith 2.1.3 plus ArchUnit rules | R-05 |

#### D. Spikes that must pass before dependent tasks proceed

These were the uncertainties the plan depended on. Each has an early task whose pass/fail and fallback are recorded. The status column mirrors [spikes.md](../../../specs/001-platform-foundation/spikes.md), which holds the commands and evidence; T091 reconciled the statuses on 2026-12-02 without running additional spikes.

| ID | Question | Fallback if it fails | Status |
|---|---|---|---|
| S-1 | Generator 7.28.0 with `useSpringBoot4`/`useJackson3` compiles the 3.1.0 health + problem contract on Java 25 | Contract `openapi: 3.0.3`; `openApiNullable` stays false | **PASS** (T013; no fallback, contract stays 3.1.0) |
| S-2 | 401/403 render as `application/problem+json` through `handlerExceptionResolver`; anonymous CSRF failure gives 401; a rejected CORS origin/method/preflight gives a problem via a `CorsFilter` bean with a custom processor; `csrf.spa()` and the test starters resolve for 4.1.3 | Write the JSON with a Jackson 3 `JsonMapper` in the handlers; own origin-check filter for CORS; manual `CookieCsrfTokenRepository` setup | **PASS** (T071): fallback taken for 401/403 (direct `ProblemWriter` handlers); one customised `CorsFilter` with the default configurer disabled; `csrf.spa()` and the 4.1.3 test starters work |
| S-3 | Modulith 2.1.3 on ArchUnit 1.4.2 reads Java 25 classes; `package-info`-only modules are detected | Override `archunit.version` to 1.5.1; marker type per module | **PASS** (T082; no fallback: ArchUnit 1.4.2 core artifact, `package-info`-only modules detected, test packages never modules) |
| S-4 | swagger-request-validator 3.0.0 works with Boot 4.1 / Jackson 3 | Schema assertions via swagger-parser | **PASS** (T049, T048 slice; artifacts relocated to `openapi-request-validator-*`) |
| S-5 | Unresolved placeholder message names the variable only; ECS logs carry MDC `correlationId`; `BoundedBodyFilter` yields 413 for declared and chunked bodies; DB-loss detected < 30 s and recovery | Adjust properties/filter; custom FailureAnalyzer if a value is echoed | S-5.1 **PASS after fix** (T036); S-5.2 **PASS** (T071); S-5.3 **PASS** (T071); S-5.4 **PASS** (T031: PostgreSQL 18.7 pause detection 4,975 ms; recovery 936 ms) |
| S-6 | Flyway 12.4.0 with PostgreSQL supports safe versioned migration behavior, including `clean-disabled`; Hibernate `validate` and Flyway reject migration/schema mismatches | Document that entity-level detection starts with F-002 and keep the Flyway checks | **PASS** (T077; T073..T076, 2026-12-02; no fallback) |
| S-7 | Testcontainers 2.0.5 runs `postgres:18` on Podman (WSL2) on this machine | Opt-in external local PostgreSQL 18 test database (not needed) | **PASS** (2026-12-02; T026): approved targeted endpoint cleanup and one restart restored API forwarding; Surefire UTC setting resolves PostgreSQL's rejection of the host timezone; two distinct databases were created and dropped |
| S-8 | Swagger UI 5.36.0 renders `/docs/openapi.yaml` through the own initializer, with the docs-only CSP relaxation, only under the `local` profile (and `/docs/**` is 401 and unmapped otherwise) | Exact-hash `style-src-elem` relaxation on the docs-only chain | **Fallback taken; browser verified (T055, 2026-12-02)** |
| S-9 | Tomcat-level errors (oversized header, malformed request line), firewall-rejected URLs and the container `/error` dispatch render as the standard problem (gap G-1, tasks T064, T069) | Add `ProblemErrorController` and a rejected-request handler; where only Tomcat answers, record "bare 400" as an accepted limitation and scope FR-011 to requests that reach the dispatcher or the security chain | **PASS** for firewall rejections and the `/error` dispatch (T069 added); **accepted limitation** for Tomcat's own HTML 400 on an oversized header or malformed request line (no correlation id, no server name or version); FR-011 was amended on 2026-12-01 at the US4 gate to record it as an accepted exception (SC-004 aligned and kept on the recommendation) |

#### E. Not verified / not researched

##### Resolved by recorded runs

The detailed commands, mutation controls and results remain in [spikes.md](../../../specs/001-platform-foundation/spikes.md) and the [task verification table](tasks.md#verification-table), rather than a second independent acceptance table here.

- **S-1:** generator 7.28.0 produces and compiles the current OpenAPI 3.1.0 contract on Java 25 with `useSpringBoot4`/`useJackson3`. `${project.baseUri}` fixes the workspace-with-spaces input URI. No dialect or Java fallback was taken.
- **S-2:** Boot 4.1.3 test starters and `csrf.spa()` resolve and run; direct `ProblemWriter` handlers produce 401/403 problems. The resolver route was not attempted. A single customized Spring CORS filter passes the rejection tests after removing the duplicate default filter.
- **S-3:** ArchUnit 1.4.2 reads class version 69; Modulith detects package-declaration-only modules and excludes test classes. The compile-scoped module API and core ArchUnit artifact are the retained choices.
- **S-4:** the relocated `openapi-request-validator-*` 3.0.0 artifacts work for schema and MockMvc response checks. This does not establish support for OpenAPI 3.1-only constructs or request bodies/parameters absent from the current health operation.
- **S-5.1/S-5.2/S-5.3/S-5.4:** missing-setting names after the environment post-processor fix, correlated sanitized ECS request-error logs, declared/streamed body limits, and full-app PostgreSQL 18.7 loss/recovery passed their checks. T031 verified empty-database startup through Flyway. T037 manually verified no-override startup, Flyway V1, health, loss/recovery, missing URL, wrong-password redaction and port conflict against a disposable PostgreSQL 18.7 container. `BookWormApplication.main` now sets the process timezone to UTC before Spring starts.
- **S-6:** Flyway PostgreSQL and core modules resolve to 12.4.0. On PostgreSQL 18, the migration test proves `clean-disabled` rejects `Flyway.clean()` without changing history or schema; V1's history row includes the expected version, description, SQL script, checksum, installer, timestamp, execution-time and success fields. T074-T076 verify checksum/missing-migration failures, Hibernate missing-table validation, and transactional V2 rollback with successful retry and V1 history preserved. Exact observed failure wording and the retry result are in [spikes.md](../../../specs/001-platform-foundation/spikes.md) and the [runbook](../../../docs/runbook.md).
- **S-7:** Testcontainers 2.0.5 ran PostgreSQL 18.7 through Podman on Windows. The smoke test verified distinct per-class databases, Spring context refresh, and drop-after-class with Ryuk enabled. The harness requires the project's Surefire UTC timezone setting.
- **S-8:** Swagger UI 5.36.0 rendered the source contract under `local` with all resources loaded and no CSP console errors. The docs-only policy allows same-origin stylesheets and one verified inline style block hash; without `local` the URL returned 401. The hash must be rechecked when upgrading Swagger UI.
- **S-9 and servlet status mappings:** firewall and servlet-dispatch problems passed socket tests; Tomcat's pre-application HTML 400 is the accepted FR-011/SC-004 exception. `NOT_ACCEPTABLE` is exercised for MVC negotiation and servlet error dispatch. T098 adds contract codes `REQUEST_TIMEOUT` and `TOO_MANY_REQUESTS`; focused tests verified that servlet dispatch preserves 408/429 and returns standard problems. No timeout or rate-limiting producer was introduced.

##### Still unresolved or outside those checks

- **Delivery checks:** T085/T086 paired timed builds and full-build fault injection, T087 secret/personal-data scans and negative controls, T088 dependency scan, T089 first-health timing, the remaining T090 troubleshooting messages, and T092 final drift/acceptance review. The current successful build and intentional sweep skip do not close them.
- **Research-only details:** Hikari defaults not explicitly configured here; exact `openapiNormalizer` syntax (not used in the current POM); official Boot Maven-plugin guidance on Windows quoting. The quoted run command was actually executed in T090, which is narrower evidence than verifying every PowerShell invocation.
- **Remaining unmapped statuses:** T098 resolves the reviewed 408/429 cases. Other statuses not explicitly mapped by `ProblemErrorController.codeFor` continue to use the generic `INTERNAL_ERROR` fallback; F-001 adds no general-purpose dynamic error code or new status producer.
- **Ownership and approvals:** specification owner and required reviewers are still unconfirmed. Documentation reconciliation is not final feature acceptance, publication approval or evidence of convergence.

## Data Models

### Data Model: Platform Foundation (F-001)

**Spec**: [spec.md](requirements.md) | **Research**: [research.md](#research)

F-001 introduces **no business data** (FR-006): there is no entity, table or repository. This document defines the six concepts the spec names under Key Entities, with their fields, validation rules and lifecycle. The Member, Store, Catalog, Order, Payment and Shipping data model is a separate manual deliverable (DEL-01, owned by you) and is out of scope here.

#### 1. Service configuration

Externally supplied settings; nothing here is a secret except where marked.

| Key | Kind | Source | Rule |
|---|---|---|---|
| `BOOKWORM_DB_URL` | required, not secret | environment | JDBC URL for PostgreSQL; unresolved placeholder aborts start-up naming the variable (FR-003) |
| `BOOKWORM_DB_USER` | required, **secret-adjacent** | environment | present; never printed |
| `BOOKWORM_DB_PASSWORD` | required, **secret** | environment | present; never printed, never bound to `@ConfigurationProperties` |
| `BOOKWORM_DB_MIGRATION_USER` / `_PASSWORD` | optional | environment | defaults to the application user; lets production use a separate schema-owner role |
| `server.port` | optional | environment / profile | default 8080; a port in use aborts start-up and names the port |
| `app.cors.allowed-origins` | optional list | properties | each item an absolute `http(s)` origin without wildcard; default empty = no cross-origin access |
| `app.http.max-body-bytes` | optional | properties | positive integer; default 1 048 576 |
| `app.health.cache-ttl` | optional duration | properties | default 2 s; must be positive and no more than 10 s (so SC-007's 30 s bound holds) |

API docs have **no configuration key**: they are served only when the Spring profile `local` is active (research R-02).

**Validation**: a `@Validated @ConfigurationProperties("app")` record holds the **non-secret** `app.*` values; the database credentials are consumed only by Spring's own datasource and Flyway placeholders. A violated constraint stops start-up with a message naming the key. Whether the failure report echoes a rejected value is verified in spike S-5; the `app.*` keys are non-secret by design so an echo is harmless.

**Lifecycle**: read once at start-up; changing a value requires a restart.

#### 2. API contract

`api/openapi.yaml`, OpenAPI 3.1.0 restricted to the 3.0-compatible subset (research R-01). Draft: [contracts/openapi.yaml](#interfaces).

| Part | Content in F-001 |
|---|---|
| Operation | `GET /api/v1/health` (tag `Platform`, `security: []` = explicitly public) |
| Schemas | `HealthStatus`, `Problem`, `FieldError`, `ErrorCode` |
| Shared responses | `Unauthorized` (401), `Forbidden` (403), `BadRequest` (400), `ServiceUnavailable` (503) and the other standard problems reused by every later operation |
| Security scheme | none declared yet; F-002 adds the session-cookie scheme. Until then, non-public operations do not exist, which is why the anonymous sweep (SC-003) asserts "every contracted operation outside the public list returns 401" over an empty set plus the test-only fixture proving the mechanism |

**Rules**: path prefix `/api/v1`; every operation lists its error responses using the shared `Problem` schema; no operation may be added without a handler (build fails) and no `/api/**` handler may exist without an operation (conformance test fails).

#### 3. Schema change (migration)

| Field | Rule |
|---|---|
| Location | `backend/src/main/resources/db/migration` |
| Name | `V<integer>__<snake_case_description>.sql`, ordered, never edited after being applied |
| Applied-history record | Flyway's `flyway_schema_history` table (version, description, checksum, success, timestamp) |
| F-001 content | `V1__baseline.sql`: documented schema hardening only (`REVOKE CREATE ON SCHEMA public FROM PUBLIC;`), **no business tables** |

**State**: `pending` → `applied` (checksum recorded) → immutable. A failed migration leaves the service stopped and names the version (edge case). An edited applied migration or a missing one fails validation at start-up (FR-005). From an empty database the latest state is reached in one run; a second start applies nothing (SC-006).

**Safeguards**: `clean-disabled=true`; `ddl-auto=validate`; destructive changes later need a documented rollback (constitution Principle II).

#### 4. Error response (problem)

RFC 9457 `application/problem+json`, produced by one `@RestControllerAdvice` plus the security entry point and access-denied handler (research R-03).

| Field | Type | Rule |
|---|---|---|
| `type` | URI | `about:blank` in F-001 (no per-error documentation pages yet) |
| `title` | string | short fixed summary per code; no dynamic content |
| `status` | integer | the HTTP status |
| `detail` | string, optional | human-readable, safe text; never a stack trace, class name, SQL or configuration value |
| `instance` | string, optional | request path only |
| `code` | enum `ErrorCode` | stable machine-readable value, listed below |
| `correlationId` | string | the request's correlation id (`^[A-Za-z0-9._-]{8,64}$`) |
| `errors` | array of `FieldError`, optional | `{field, reason}` for validation failures; rejected **values are never included** |

| `code` | HTTP | Raised when |
|---|---|---|
| `AUTHENTICATION_REQUIRED` | 401 | anonymous caller reaches a non-public endpoint (including unknown paths), **including an anonymous state-changing call that lacks a CSRF token** |
| `ACCESS_DENIED` | 403 | authenticated caller lacks permission or fails the CSRF check; a disallowed CORS origin, method or preflight |
| `VALIDATION_FAILED` | 400 | well-formed request fails constraints |
| `MALFORMED_REQUEST` | 400 | empty, truncated or invalid JSON; wrong value types |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | content type not supported |
| `METHOD_NOT_ALLOWED` | 405 | verb not supported on a known path |
| `NOT_ACCEPTABLE` | 406 | the endpoint cannot produce any representation the client's `Accept` header allows (added 2026-12-01 at the US4 gate, T065) |
| `REQUEST_TIMEOUT` | 408 | the servlet error dispatch reports a request timeout |
| `NOT_FOUND` | 404 | authenticated caller requests an unknown path or resource |
| `PAYLOAD_TOO_LARGE` | 413 | body exceeds `app.http.max-body-bytes` |
| `SERVICE_UNAVAILABLE` | 503 | health check cannot reach the database |
| `TOO_MANY_REQUESTS` | 429 | a servlet error dispatch reports that the caller is rate limited |
| `INTERNAL_ERROR` | 500 | unexpected failure; generic message only, details go to the log with the correlation id |

Codes are an additive, versioned set: a code is never reused or renamed.

#### 5. Health status

| Field | Rule |
|---|---|
| Derived from | `DatabaseProbe`: obtain a pooled connection and call `isValid(2)` |
| Healthy | HTTP 200, body `{"status":"UP"}` |
| Not ready | HTTP 503, standard problem with `code=SERVICE_UNAVAILABLE`, no detail |
| Caching | last result reused for `app.health.cache-ttl` (default 2 s) using the injected `Clock` |
| Exposure | public; no versions, hostnames, driver messages or pool statistics |

**Transitions**: `UP` → `not ready` when a probe fails (connect timeout 3 s, validation timeout 2 s, so detected within the cache TTL plus about 5 s, well inside SC-007's 30 s); `not ready` → `UP` on the first successful probe after the TTL, with no restart.

#### 6. Feature area (business module)

| Area | Package | Status in F-001 |
|---|---|---|
| Member | `com.bookworm.member` | empty; `package-info.java` with `@ApplicationModule` |
| Store | `com.bookworm.store` | empty; same |
| Catalog | `com.bookworm.catalog` | empty; same |
| Order | `com.bookworm.order` | empty; same (cart is decided in F-004) |
| Payment | `com.bookworm.payment` | empty; same |
| Shipping | `com.bookworm.shipping` | empty; same |
| Platform (shared kernel, not a business area) | `com.bookworm.platform` | security, errors, health, correlation, config; open to all areas |
| Contract (generated) | `com.bookworm.contract` | generated interfaces and DTOs; open module |

**Rules**: another area may use an area only through its root package (public API); sub-packages are internal; no cycles; controllers do not touch repositories; no entity appears in a web package. A violation fails the verification command and names the offending dependency (FR-018). That the guard fires is proven by a meta-test against a deliberately violating fixture. How to add a seventh area or fill an existing one is documented in [quickstart.md](#testing-strategy).

#### Relationships

```text
Service configuration --(feeds)--> Health status, Problem handling, Docs exposure, CORS, Body limit
API contract ----(generates)----> controller interfaces + DTOs --(implemented by)--> Feature areas / platform
Schema change --(applied by Flyway at start-up)--> PostgreSQL ---(probed by)---> Health status
Problem  <--(rendered for every non-2xx by)--  platform.error (+ security handlers)
```

## Interfaces

### specs/001-platform-foundation/contracts/openapi.yaml

Referenced by path only: 217 lines, over the 200-line limit.

## Testing Strategy

### Quickstart and Validation Guide: Platform Foundation (F-001)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md) | **Contract**: [contracts/openapi.yaml](#interfaces) | **Data model**: [data-model.md](#data-models)

> **Scan update (2026-12-03):** The opt-in dependency scan passed (T095). The final T094 rescan passed SC-008 after Surefire stopped writing host properties into reports and the retained build logs were captured with profile paths redacted. See section 6 and [tasks.md](tasks.md) for evidence.

> **Status (2026-12-03; implementation and publication verified, reviewer acceptance separate).** The final two consecutive `.\mvnw.cmd -B -ntp -o clean verify` runs passed in 54.909 s and 53.586 s: each had 270 tests, 0 failures, 0 errors and 0 skips, including database-backed checks. Their retained logs have host-profile paths redacted; details are in [tasks.md](tasks.md). T026/T031 and T037/T043 verified the PostgreSQL 18.7 Testcontainers path, health and recovery behavior, missing/wrong settings, and stopped-runtime guard. T072 manually verified quickstart checks 2–4; T073–T078 verified migrations, schema validation and checksum handling. T086's seven build fault injections failed for their expected reasons. T089 reached the first health `HTTP 200` from a clean copy in 71.850 s, including cold dependency resolution. The pre-existing PostgreSQL files and containers were preserved; the backend sets its process timezone to UTC before Spring starts. The Swagger UI browser check passed under `local`; without that profile the docs URL returns 401. T096's 1,000-call/2-second health check passed. T094's final scans passed SC-008; T095's opt-in Dependency-Check reported 0 vulnerabilities across 56 dependency entries. T097 verified malformed YAML, missing-contract and permission-denied failures before Java compilation. T101 verified the committed contract and public `rav17/bookworm-bookstore` remote on `main`, satisfying FR-009. Final reviewer acceptance is not implied by publication. The operator [runbook](../../../docs/runbook.md) distinguishes observed behavior from remaining follow-ups.

All commands are Windows PowerShell, run from the `backend/` folder unless stated.

#### 1. Prerequisites

| Need | Version | Status on this machine (updated 2026-12-02) |
|---|---|---|
| JDK | 25 (Temurin) | Installed: `openjdk version "25.0.5.1" 2026-11-17 LTS`; `JAVA_HOME` set |
| Maven | none; the Maven Wrapper (`mvnw.cmd`, pins 3.9.16) is committed | Created (T006, 2026-11-28): `.\mvnw.cmd -v` prints Apache Maven 3.9.16 |
| PostgreSQL | 18, to run the service | PostgreSQL 18.7 containers run through verified Podman for database-backed checks. No host service, default cluster or listener on 5432; a separate host install is not required for F-001. Existing program files preserved. |
| Container runtime | Podman, for database-backed tests (Testcontainers) | Verified 2026-12-03 on the replacement rootful WSL machine (Podman 6.1.4): both Windows API pipes answered `GET /_ping` with `200 OK`, and both PostgreSQL 18 isolation tests passed with Ryuk enabled. |
| gitleaks | 8.30.1, for the secret scan (SC-008) | **Installed and verified 2026-12-02** (T004, user scope); restart existing terminals/VS Code if the command is not found |
| Free disk on C: | roughly 6 GB for PostgreSQL 18 plus a Podman machine (estimate, not measured) | **19.25 GiB free** (2026-12-03); host PostgreSQL reinstall not needed |

Each missing install needs your explicit approval before I run it.

#### 2. Configure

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

#### 3. Start the service (FR-001, SC-001)

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

The quotes are required in PowerShell. **Expected**: Flyway applies `V1` on an empty database and the log shows the service started on the configured port, as structured JSON lines. A second start applies nothing (SC-006). Target: a healthy service within 10 minutes of a clean checkout with prerequisites installed (SC-001).

**Observed on this host (2026-12-02):** [BookWormApplication.java](../../../backend/src/main/java/com/bookworm/BookWormApplication.java) sets the process timezone to UTC before `SpringApplication.run`. T037 confirmed that this command starts with only the three `BOOKWORM_DB_*` variables and no `JAVA_TOOL_OPTIONS` override; Flyway applied V1 and health returned 200.

#### 4. Verify behaviour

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

**T037 manual observations (2026-12-02):** with only the three database variables set, no JVM timezone overrides and no `SERVER_PORT`, PostgreSQL 18.7 applied Flyway version 1 and health returned `HTTP 200 {"status":"UP"}`. Stopping PostgreSQL produced `503 SERVICE_UNAVAILABLE` after 3,301 ms; restarting it restored `200` after 1,191 ms without restarting the application. An unset `BOOKWORM_DB_URL` failed with exit 1 and named the variable; a wrong password failed with exit 1 and its generated sentinel was absent from the log; a second instance failed with exit 1 and `Web server failed to start. Port 8080 was already in use.` The container and temporary files were removed. Full evidence is in the verification table in [tasks.md](tasks.md).

#### 5. One command proves the build (US2, FR-007, SC-002)

```powershell
.\mvnw.cmd clean verify
```

**Expected**: compiles, then runs unit, database-backed (real PostgreSQL 18 in a disposable container), structural (module boundaries), contract-conformance and security tests; exits 0. Two consecutive runs give identical results in 5 minutes or less. If the container runtime is missing or unreachable the run **fails** with a message naming what is missing, and does not silently skip (US2 scenario 3).

##### Fault injection (SC-002, SC-005): the build must fail for each

Do each on a scratch copy or revert afterwards. Record the actual failing output.

| Fault | How | Expected failure |
|---|---|---|
| Failing test | change an assertion in any test, or add `fail()` | `clean verify` exits non-zero and names the test |
| Boundary violation | add a class in `com.bookworm.order` that imports a class from `com.bookworm.member`'s internal package | module-boundary test fails naming the dependency (FR-018) |
| Contract drift | add a path to `api/openapi.yaml` without a controller, or delete the health operation | build fails: compile error (generated interface) or conformance test (SC-005) |
| Invalid contract | break indentation or a `$ref` in `api/openapi.yaml` | build fails during generation, before compilation (edge case) |
| Wrong Java | run with a JDK below 25 | Enforcer stops the build stating required and found versions (edge case) |

#### 6. Security and supply-chain scans (FR-019, SC-008)

| Scan | Command | Status |
|---|---|---|
| Dependency vulnerabilities | `.\mvnw.cmd verify -Psecurity-scan` with `NVD_API_KEY` set in the environment (never in a file) | **Passed 2026-12-03 (T095)**: exit 0; HTML and JSON reports under `backend/target/`; no reported vulnerabilities across 56 dependency entries. Do not pass `-X` (debug logging can expose keys). Check free disk before the initial NVD download. |
| Secret scan of the working tree and delivery history | Scan a password-free copy with `gitleaks directory <copy>`; scan outgoing `main` with `gitleaks git --log-opts=main .`. `gitleaks git .` includes all local refs, including tool checkpoints. Never include the real local password file in a publication copy | T094's reports and all four retained T085 logs had zero findings. T101's exact staged snapshot and outgoing `main` history each had only two reviewed synthetic test-sentinel findings (exit 1), with zero unexpected findings. The managed commit/push hooks reported no secrets. |
| Secrets and personal data in captured reports/logs | automated sentinel test inside `clean verify`; Gitleaks and pattern scans in T094 | The 78 latest Surefire reports and all four retained T085 logs had 0 Gitleaks findings, 0 profile paths, 0 email/phone candidates and 0 sentinel occurrences. The 29 working-tree digit candidates and report/log fragments from a Testcontainers container ID and correlation UUID were reviewed; none was card data. The user-confirmed specification-owner name is intentional governance metadata; no other personal data was found. SC-008 passed. |

#### 7. Troubleshooting (FR-020)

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

#### 8. Add or fill a feature area (US6, FR-018)

1. Put the code in the area's package under `com.bookworm.<area>`. Business areas are closed modules: sub-packages are internal, and other areas may use only types in the area's root package. The agreed open `platform` and `contract` modules also expose their sub-packages.
2. Update `api/openapi.yaml` first, rebuild, then implement the generated interface in a controller inside that area; controllers never use repositories directly and no JPA entity appears in a web package.
3. Add the schema change as the next `V<n>__description.sql` migration; never edit an applied one.
4. Run `.\mvnw.cmd clean verify`; the boundary, conformance and anonymous-sweep tests tell you what you broke.
5. A genuinely new area needs a `package-info.java` with `@ApplicationModule`, its identifier added to the exact module list in `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java`, and an entry in the plan and data model. Worked examples are in [docs/runbook.md](../../../docs/runbook.md) section 7.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Platform Foundation (F-001)

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-11-28
**Feature**: [spec.md](requirements.md)

**Review basis**: Self-review by the authoring agent (iteration 1 of max 3); the human reviewer still owns approval at the specification gate.

##### Content Quality

- [x] No implementation details (languages, frameworks, APIs) — the only named technology in requirements is OpenAPI (FR-009), which the brief mandates (DEL-02); stack and environment names appear only in Assumptions
- [x] Focused on user value and business needs — "users" are the developers, reviewers and operators of the service; value is a runnable, verifiable, secure base for later features
- [x] Written for non-technical stakeholders — partially: this is an engineering-foundation feature, so the audience is developers and reviewers; wording avoids code-level detail
- [x] All mandatory sections completed

##### Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain (0 present; owner/reviewer metadata are identified and docs exposure is recorded as an assumption)
- [x] Requirements are testable and unambiguous (FR-001…FR-020, each tied to a story or success criterion)
- [x] Success criteria are measurable (SC-001…SC-008 carry numbers or 100%/0 targets)
- [x] Success criteria are technology-agnostic (no framework, language or database named)
- [x] All acceptance scenarios are defined (6 stories, 21 scenarios)
- [x] Edge cases are identified (9)
- [x] Scope is clearly bounded (no shopper features, no data model, no cloud/CI; see Assumptions)
- [x] Dependencies and assumptions identified (data model is manual, auth design is F-002, environment shortfall: disk space, PostgreSQL, Podman)

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows (start, verify, contract, errors/access, schema, structure)
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

##### Notes

- The workspace user confirmed the specification owner (Ravindra) and required reviewer (Architect) on 2026-12-03. API documentation exposure was decided (public in local development only).
- Environment blocker for later phases (not for the spec): C: drive free space; PostgreSQL 18 and Podman not installed.
- Traceability to `docs/solution-plan.md`: F-001 ↔ DEL-02, DEL-03, DEL-04, DEL-06; architecture slide 4 ↔ FR-018; brief slides 11–12 ↔ FR-007, FR-009, FR-010, FR-020.

## Unmapped Content

### Plan changes recorded after task generation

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

#### Implementation reconciliation (T091, 2026-12-02)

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

T090's runbook corrections document existing configuration precedence and distinguish observed failures from target behavior; they do not change datasource settings or claim database recovery. The unresolved checks and error-status mapping follow-up are listed in [research.md section E](#research). T091 does not close T092 or the environment-blocked acceptance criteria.
