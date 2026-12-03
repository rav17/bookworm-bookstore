# Engineering Standards for Code Generation — Book Worm E-Bookstore

**Status**: APPROVED v0.2 (adopted as the working reference; constitution amendment pending) | **Date**: 2026-11-28 | **Companion**: [solution-plan.md](./solution-plan.md)

Purpose: a single reference that every AI-generated or hand-written change is checked against, so the code stays clean, extendable and secure.
It is distilled from official/primary documentation fetched on 2026-11-28. It is **not** part of the constitution until approved as an amendment (see the solution plan, decision D-9).

Legend: **[V]** = stated by a primary source we fetched. **[I]** = inference/design choice, no primary source states it directly. **[VD]** = version-dependent; re-check before relying on it.

## 1. Stack baseline (verified versions)

| Item | Baseline | Notes / source |
|---|---|---|
| Spring Boot | **4.1.3** (decided, D-4); 4.2.0 is the newest GA [VD] | 4.2.0 is the current GA line; 4.1.x OSS support runs to 2027-07-31, 4.2.x to 2027-12-31, 4.0.x ends 2026-12-31, 3.5.x ended 2026-06-30. <https://api.spring.io/projects/spring-boot/generations> |
| Java | **25 LTS** (decided, D-4; fallback 21 LTS) [I] | Boot 4.2 needs Java 17+ and runs up to 27. Initializr offers 17/21/25/27. LTS status is not stated on a page we fetched. <https://docs.spring.io/spring-boot/system-requirements.html>, <https://start.spring.io/metadata/client> |
| Build | Maven 3.6.3+ with `spring-boot-starter-parent`, Maven Wrapper | Parent supplies dependency management, UTF-8, `-parameters`. Set `<java.version>`. <https://docs.spring.io/spring-boot/maven-plugin/using.html> |
| Database | **PostgreSQL 18** [VD] | PG 19 is released (2026-11-19) but Flyway's support table lists 12–18. <https://www.postgresql.org/support/versioning/>, <https://documentation.red-gate.com/fd/supported-databases-and-versions-143754067.html> |
| Migrations | Flyway (Boot-managed) + `org.flywaydb:flyway-database-postgresql` | The Flyway starter alone does not cover PostgreSQL. <https://docs.spring.io/spring-boot/how-to/data-initialization.html> |
| Security | Spring Security 7.x | Pairs with Boot 4 and Jackson 3. <https://docs.spring.io/spring-security/reference/> |
| API contract | OpenAPI **3.1.x** | Latest spec is 3.2.1, but openapi-generator marks 3.1 as beta and does not claim 3.2. <https://spec.openapis.org/oas/latest.html>, <https://github.com/OpenAPITools/openapi-generator/blob/master/README.md> |
| Tests | JUnit 5, Mockito, Spring test slices, Testcontainers (PostgreSQL) running on **Podman** (Docker-compatible socket via `DOCKER_HOST`; Ryuk may need disabling — [I], prove in F-001) | <https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html> |
| Frontend (if in scope) | React 19.3 + TypeScript + Vite, Node 22 LTS | <https://react.dev/versions>, <https://vite.dev/guide/> |

Initializr selections for the backend skeleton: Web, Validation, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Spring Security, OAuth2 Resource Server (only if JWT is chosen), Actuator, Testcontainers, Configuration Processor. Initializr generates `spring-boot-starter-webmvc` (not `starter-web`) for Boot 4.2. `springdoc` is not offered for 4.2.0 and must be added manually if used. <https://start.spring.io/metadata/client>

## 2. Architecture and design rules

1. **Modular monolith, package-by-feature.** One deployable; one top-level package per business capability (`member`, `catalog`, `cart`, `order`, `payment`, `shipping`, …) each holding its own entities, controllers, services and repositories. Do not use the default package; keep the main class in the root package. [V] <https://docs.spring.io/spring-boot/reference/using/structuring-your-code.html>
2. **Module boundaries are enforced, not assumed.** Modules talk through service interfaces/events, never through another module's repository or entity. Spring Modulith (`ApplicationModules.verify()`) or ArchUnit can fail the build on violations (Initializr offers Modulith for Boot ≥ 4.0.0 and < 4.3.0.M1; <https://docs.spring.io/spring-modulith/reference/>). [I]
3. **Constructor injection with `final` fields**; no field injection. [V] <https://docs.spring.io/spring-boot/reference/using/spring-beans-and-dependency-injection.html>
4. **Layering inside a feature**: controller (HTTP only) → service (use case, owns the transaction) → repository (persistence). Controllers contain no business rules. [V for service-owned transactions] <https://docs.spring.io/spring-data/jpa/reference/jpa/transactions.html>
5. **Ports and adapters only at external boundaries**: `PaymentGateway`, `ShippingRateProvider`, `Clock`. Provide a mock adapter first and a real adapter later without touching domain code. [I] Do not introduce hexagonal layers elsewhere (record exceptions in the plan's Complexity Tracking).
6. **DTOs at the edge, entities inside.** Controllers accept and return generated request/response DTOs (or records), never JPA entities. Use projections or DTO queries for read models. [V for projections; “never return entities” is a derived rule] <https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html>
7. **Domain rules live in the domain model**: order state machine, money arithmetic, cancel-window check. Illegal transitions throw a domain exception that maps to a Problem Details response.
8. **Money is a value object** (`BigDecimal` amount + ISO currency, explicit rounding mode). Never `double`/`float`.
9. **Time comes from an injected `Clock`** (needed for the 48-hour cancel rule and for deterministic tests).
10. Prefer immutability: records for DTOs/commands, no setters on aggregates beyond state-transition methods.

## 3. Persistence (JPA, Hibernate, PostgreSQL, Flyway)

| Rule | Source |
|---|---|
| `spring.jpa.open-in-view=false` (Boot enables it by default). | <https://docs.spring.io/spring-boot/reference/data/sql.html> [V] |
| One schema mechanism: Flyway. `spring.jpa.hibernate.ddl-auto=validate` (or `none`), never `update`/`create` outside throw-away tests. No `schema.sql`/`data.sql` next to Flyway. | <https://docs.spring.io/spring-boot/how-to/data-initialization.html> [V]; “never update/create in prod” is [I] |
| Mark every association `fetch = LAZY` explicitly (JPA defaults `@ManyToOne`/`@OneToOne` to EAGER); load what a use case needs with `join fetch` or `@EntityGraph`. | <https://docs.hibernate.org/orm/7.4/userguide/html_single/>, <https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html> [V][VD] |
| `@Version` optimistic locking on contended aggregates (order, cart, wallet/points). `@Lock(PESSIMISTIC_WRITE)` where a lock is genuinely needed. | <https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html> [V] |
| Do not use generated-id equality in `equals`/`hashCode`; use a natural/business key or do not override. | Hibernate user guide §3.4.7 [V] |
| Pagination via `Pageable`; `Page` runs a count query, `Slice` does not. Serialize with `PagedModel`, never raw `PageImpl`. Cap page size server-side. | <https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html>, <https://docs.spring.io/spring-data/jpa/reference/repositories/core-extensions.html> [V]; the cap is from OWASP API4 |
| `@Transactional` on service methods; `readOnly = true` for queries. Self-invocation bypasses the proxy. | <https://docs.spring.io/spring-framework/reference/data-access/transaction.html> [V] |
| **Money = `NUMERIC(p,s)` + a currency column.** Never PostgreSQL `money` (depends on `lc_monetary`). | <https://www.postgresql.org/docs/current/datatype-numeric.html>, <https://www.postgresql.org/docs/current/datatype-money.html> [V] |
| Enforce invariants in the database too: `CHECK (price >= 0)`, `CHECK (stock >= 0)`, FKs, `UNIQUE` (ISBN, email, coupon redemption). **Index every FK column** (PostgreSQL does not). | <https://www.postgresql.org/docs/current/ddl-constraints.html> [V] |
| Default isolation is Read Committed. Decrement stock with a single atomic `UPDATE book_stock SET qty = qty - :q WHERE book_id = :id AND qty >= :q` and check the row count; lock rows in a consistent order. Retry on serialization failures if REPEATABLE READ/SERIALIZABLE is used. | <https://www.postgresql.org/docs/current/transaction-iso.html>, <https://www.postgresql.org/docs/current/explicit-locking.html> [V]; the stock pattern is [I] |
| Separate DB roles: a migration/DDL owner for Flyway (`spring.flyway.user`) and a DML-only app role; `REVOKE CREATE ON SCHEMA public FROM PUBLIC`. | <https://www.postgresql.org/docs/current/ddl-priv.html>, <https://www.postgresql.org/docs/current/ddl-schemas.html> [V] |
| TLS to the database: `sslmode=verify-full` outside local dev (check JDBC parameter names). | <https://www.postgresql.org/docs/current/libpq-ssl.html>, <https://jdbc.postgresql.org/documentation/ssl/> [V for libpq; JDBC page not read] |
| Flyway: `V<version>__<name>.sql` in `classpath:db/migration`; **never edit an applied migration** — add a new one. | <https://documentation.red-gate.com/fd/migrations-271585107.html> [V] |
| Use UUIDs for externally visible ids of user-owned records (orders, addresses, carts) to limit enumeration (defence in depth only; authorization is the control). | OWASP API1 [I] |

## 4. API design (OpenAPI-first)

1. **Contract-first.** `api/openapi.yaml` (OpenAPI 3.1.x) is the source of truth, authored and reviewed before controllers. Generate server interfaces/DTOs with `openapi-generator-maven-plugin` (`spring` generator, `interfaceOnly=true` or `delegatePattern=true`, `useBeanValidation=true`, **`useSpringBoot4=true`** — it defaults to false). Hand-written controllers implement the generated interfaces so contract drift becomes a compile error. [V][VD] <https://openapi-generator.tech/docs/generators/spring/>
2. springdoc code-first is the alternative; it is simpler but lets the spec drift. Use springdoc only for Swagger UI/drift checks, and disable `springdoc.api-docs.enabled` / `springdoc.swagger-ui.enabled` in prod. [V] <https://springdoc.org/>
3. **Errors use RFC 9457 Problem Details** (`application/problem+json`): `spring.mvc.problemdetails.enabled=true`, a single `@RestControllerAdvice` extending `ResponseEntityExceptionHandler`, generic messages, no stack traces. [V] <https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html>, <https://docs.spring.io/spring-boot/reference/web/servlet.html> (RFC text itself not opened)
4. Validate at the boundary with `jakarta.validation` (`@Valid` on bodies, `@Validated` for params) with explicit `@Size`/`@Min`/`@Max`. [V]
5. Consistent conventions: plural nouns, `?page=&size=&sort=field,dir` (sort fields from an allowlist), `POST` for state changes, proper status codes (201 + `Location`, 204, 400, 401, 403, 404, 409, 422, 429).
6. Versioning: prefix `/api/v1`. Spring Framework 7 also supports native API versioning (`@RequestMapping(version=…)`, `spring.mvc.apiversion.*`) if needed later. [V][VD] <https://docs.spring.io/spring-framework/reference/web/webmvc-versioning.html>
7. State-changing, non-idempotent calls (`POST /orders`, `POST /payments`) require an `Idempotency-Key` header (§5.5).
8. Every operation in the spec declares: security requirement, request/response schemas, error responses, and examples. Schemas set `maxLength`, `maxItems`, `minimum`/`maximum` and `additionalProperties: false` where applicable.

## 5. Security rules

### 5.1 Authentication and authorization (Spring Security 7)

- Declare `@Bean SecurityFilterChain` (lambda DSL) with `@EnableWebSecurity`; **deny by default** (`anyRequest().authenticated()`) with an explicit public allowlist (catalogue read, register, login). No `WebSecurityConfigurerAdapter`. [V] <https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html>
- Passwords: `PasswordEncoderFactories.createDelegatingPasswordEncoder()`; prefer **Argon2id** for new hashes (OWASP minimum m=19456 KiB, t=2, p=1; needs BouncyCastle). bcrypt only as legacy (work factor ≥ 10, 72-byte cap). Never `noop` or `withDefaultPasswordEncoder` outside demos. [V] <https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html>, <https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html>
- Authentication cheat sheet: generic login/reset responses, min length 8 with MFA or 15 without, allow ≥ 64 chars, breach blocklist, throttle logins. [V] <https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html>
- Authorization: `@EnableMethodSecurity` + `@PreAuthorize("hasAuthority('order:read')")`; **ownership checks on every order, cart, address and return** (derive the owner from the principal, never from a request id). Model roles (`GUEST`, `CUSTOMER`, `ADMIN`) as groups of fine-grained authorities (`order:cancel`, `catalog:write`) for “role & entitlement”. [V] <https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html>, <https://docs.spring.io/spring-security/reference/servlet/authorization/architecture.html>
- **Session mechanism (decision D-3, resolved: Option S).**
  - Option S (server session cookie, recommended): `Secure; HttpOnly; SameSite` cookie, `csrf.spa()`, renew session id on login, `POST /logout` returning 204 via a `LogoutSuccessHandler`. Natural fit for guest carts and trivial logout revocation. [V as options; the recommendation is [I]] <https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html>, <https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html>
  - Option J (stateless JWT): resource server validates signature, `exp`, `nbf`, `iss` (RS256 by default), add an `aud` validator; hard-code accepted algorithms; short TTL plus revocable refresh token or `jti` denylist, because logout does not revoke a JWT. OWASP frowns on JWT for sessions without a denylist. [V] <https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html>, <https://cheatsheetseries.owasp.org/cheatsheets/JSON_Web_Token_for_Java_Cheat_Sheet.html> (this URL returned 404 when checked; use the general JWT cheat sheet)
- CSRF stays on for any cookie-authenticated flow. A bearer token in the `Authorization` header does not need it (inference: browsers do not auto-send it). [V/I] <https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html>
- CORS: explicit origins and methods via `CorsConfigurationSource`. Keep default security headers; never `headers.disable()`. [V] <https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html>, <https://docs.spring.io/spring-security/reference/servlet/exploits/headers.html>
- Throttle login, register, password reset and coupon endpoints (return 429). Spring Security has no built-in rate limiter; use a filter/library or gateway and record the choice in the plan. [I]

### 5.2 OWASP API Security Top 10 (2023) → controls for this system

Source: <https://owasp.org/API-Security/editions/2023/en/0x11-t10/>

| Risk | Concrete control in Book Worm |
|---|---|
| API1 BOLA | Owner derived from principal for orders, carts, addresses, returns, reviews; cross-user tests return 404/403. |
| API2 Broken authentication | Standard Spring Security flows only; lockout/throttle; generic errors. |
| API3 Property-level authorization | Separate request/response DTOs; clients can never set `role`, `price`, `status`, `ownerId`, `total`. (Mass Assignment cheat sheet) |
| API4 Resource consumption | Page-size cap, body-size limit, `maxLength`/`maxItems` in the contract, rate limits per operation. |
| API5 Function-level authorization | Admin endpoints (store/catalog admin, refunds) need explicit authorities; deny by default. |
| API6 Sensitive business flows | Coupon and gift-point abuse, cart inventory hoarding: per-account caps, one-use coupon via unique constraint, cart expiry. (mapping is [I]) |
| API7 SSRF | No user-supplied URLs fetched server-side (cover image URLs are stored, not fetched). |
| API8 Misconfiguration | TLS, verb allowlist, strict CORS, default headers, no stack traces. |
| API9 Improper inventory | Swagger UI, actuator and SBOM endpoints off or authenticated; one documented version. (means API inventory, not stock) |
| API10 Unsafe consumption | Treat payment-gateway responses/webhooks as untrusted; validate, verify signatures, dedupe. |

### 5.3 OWASP cheat sheets to follow (base: <https://cheatsheetseries.owasp.org/cheatsheets/>)

`REST_Security`, `Authentication`, `Password_Storage`, `Session_Management`, `Input_Validation`, `Mass_Assignment`, `SQL_Injection_Prevention` (parameterized queries only; `ORDER BY` from an allowlist), `Authorization`, `Insecure_Direct_Object_Reference_Prevention`, `Logging` (never log passwords, tokens, session ids, keys, card data), `Logging_Vocabulary` (`authn_login_fail`, `authz_fail`), `Error_Handling`, `Secrets_Management`, `Cross_Site_Scripting_Prevention`, `Business_Logic_Security`, `Third_Party_Payment_Gateway_Integration`, `Secure_Coding_with_AI`. [V]

### 5.4 Payments and PCI DSS

- CVV / sensitive authentication data must **never** be retained after authorization, even encrypted. A stored PAN needs strong cryptography; a truncated PAN is at most first 6 + last 4. [V] <https://www.pcisecuritystandards.org/faqs/1280>, <https://www.pcisecuritystandards.org/faqs/1154>, <https://www.pcisecuritystandards.org/faqs/1091>, <https://www.pcisecuritystandards.org/pdfs/pci_fs_data_storage.pdf> (the PCI DSS v4.0.1 PDF returned 403 and was not read)
- An iFrame/redirect to the gateway keeps you in the smaller SAQ A scope; posting card data from your own page is SAQ A-EP. Outsourcing does not remove duties. [V] <https://www.pcisecuritystandards.org/faqs/1291>, <https://www.pcisecuritystandards.org/faqs/1092>
- **Design for the capstone** [I]: `PaymentGateway` port with `MockGatewayAdapter` (and later a sandbox adapter). Card fields go only to the gateway's hosted fields or the mock; **our API receives a token**. Persist only `gatewayRef`, `last4`, `brand`, `expMonth`, `expYear`. PAN/CVV never appear in a DTO, entity, log line or exception. Wallet, gift points and coupons are internal ledgers outside card scope; UPI goes through the gateway with only a reference stored.
- The UI shown in the brief collects card number/CVV: treat it as a clearly labelled mock that rejects real card numbers.

### 5.5 Idempotency, consistency and business logic

- `Idempotency-Key` header is an IETF Internet-Draft (`draft-ietf-httpapi-idempotency-key-header-09`), not an RFC: UUID key, stored request fingerprint, scoped per user + operation; **400** missing key, **422** key reused with a different payload, **409** original still in flight. POST is not idempotent by HTTP semantics, so it needs the key. [V] <https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-09>, <https://www.rfc-editor.org/rfc/rfc9110.html>
- Accept only product id, quantity and coupon code from the client; **compute price, tax, discount, shipping and total server-side**. [V] <https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html>
- Order and payment are explicit state machines (e.g. `PENDING_PAYMENT → CONFIRMED → SHIPPED → DELIVERED`; `CANCELLED → REFUND_PENDING → REFUNDED`; `RETURN_REQUESTED → RETURNED`). Reject replays of completed steps; expire partial states. State names are [I].
- Race safety: atomic conditional stock update; `SELECT … FOR UPDATE` for wallet/points read-modify-write; one-use coupons via a unique constraint or `INSERT … ON CONFLICT DO NOTHING`. [V] <https://www.postgresql.org/docs/current/explicit-locking.html>, <https://www.postgresql.org/docs/current/sql-insert.html>
- External charge: pass the gateway an idempotency key and persist state durably so an unknown outcome is reconciled before retrying. Verify webhook signatures, dedupe by event id, apply as an idempotent transition. “Webhook is the source of truth” is design guidance [I].
- **48-hour cancellation**: evaluated server-side from a persisted timestamp using the injected `Clock`; cancel moves to `REFUND_PENDING` and the refund call carries its own idempotency key.

### 5.6 Supply chain and secrets

- OWASP Top 10:2025 lists this as A03 Software Supply Chain Failures. Use Boot-managed BOM versions, pin the rest, run **OWASP Dependency-Check** in the Maven build with `failBuildOnCVSS` set explicitly (the default of 11 never fails), generate a **CycloneDX SBOM**. [V] <https://owasp.org/Top10/2025/A03_2025-Software_Supply_Chain_Failures/>, <https://dependency-check.github.io/DependencyCheck/dependency-check-maven/configuration.html>, <https://cheatsheetseries.owasp.org/cheatsheets/Dependency_Graph_SBOM_Cheat_Sheet.html>
- Secrets only from environment variables or config trees (`spring.config.import=configtree:/run/secrets/`); `application-local.*` and `.env` in `.gitignore`; run a secret scanner pre-commit; rotate anything ever committed. [V] <https://docs.spring.io/spring-boot/reference/features/external-config.html>
- Verify that every AI-suggested dependency exists and is the intended package (hallucinated/typosquatted names). [V] <https://cheatsheetseries.owasp.org/cheatsheets/Secure_Coding_with_AI_Cheat_Sheet.html>

## 6. Configuration and operations

- Profiles (`application-local`, `application-prod`); externalized config; the constitution forbids committing secrets. [V]
- Actuator: expose only `health,info` (`management.endpoints.web.exposure.include`). If you define your own `SecurityFilterChain`, the default actuator lockdown backs off — secure `/actuator/**` explicitly. [V] <https://docs.spring.io/spring-boot/reference/actuator/endpoints.html>
- Graceful shutdown (default on; tune `spring.lifecycle.timeout-per-shutdown-phase`). Structured logging: `logging.structured.format.console=ecs`. [V] <https://docs.spring.io/spring-boot/reference/web/graceful-shutdown.html>, <https://docs.spring.io/spring-boot/reference/features/logging.html>
- HikariCP is the default pool; set `spring.datasource.hikari.maximum-pool-size` explicitly (defaults were not verified). [V/I]
- Boot 4.2 deprecation to avoid: `server.forward-headers-strategy` → `server.request.header.forwarded.strategy`. [V]

## 7. Testing

| Layer | Tooling | Rule |
|---|---|---|
| Unit | JUnit 5, Mockito (`@MockitoBean` replaces `@MockBean`) | Domain rules (state machine, pricing, cancel window) tested without Spring. |
| Web slice | `@WebMvcTest`, `MockMvc`/`MockMvcTester`/`RestTestClient` | Validation, status codes, Problem Details bodies, 401/403. |
| Persistence slice | `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + PostgreSQL Testcontainer | Never test against H2 (dialect drift). Pin the image tag to the production major (`postgres:18`). |
| Integration | `@SpringBootTest` + Testcontainers via `@ServiceConnection` bean in a `@TestConfiguration(proxyBeanMethods = false)` | Few, journey-shaped: browse → cart → order → pay → confirm. |
| Security | Spring Security test support (`@WithMockUser`, `jwt()`/`csrf()` post-processors) | 401, 403 and **cross-user (BOLA)** cases for every protected resource. |
| Concurrency | Parallel requests against a real DB | Stock never goes negative; double-submit with the same `Idempotency-Key` charges once. |
| Contract | Generated interfaces (compile-time) + a response-vs-spec validator | The validator choice (e.g. `swagger-request-validator`) is unverified [I]. |

Sources: <https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html>, <https://docs.spring.io/spring-boot/reference/testing/testcontainers.html>, <https://java.testcontainers.org/modules/databases/postgres/>, <https://docs.spring.io/spring-security/reference/servlet/test/index.html>. The Boot docs do not state a “test pyramid”; the many-slices/few-integration split is [I]. Prefer container beans over `@Container static` fields, which stop after a test class while Spring caches the context. [V]

**AI-generated tests** are drafts: review for weakened assertions, add negative cases (invalid/expired coupon, out of stock, payment failure, cancel after 48 h), and write security-critical tests by hand. [V] <https://cheatsheetseries.owasp.org/cheatsheets/Secure_Coding_with_AI_Cheat_Sheet.html>

## 8. Frontend rules (UI is in scope — decision D-1)

- Vite + React 19 + TypeScript SPA is appropriate here (no SSR needed; Spring Boot is the server). Create React App is deprecated. [V] <https://react.dev/learn/build-a-react-app-from-scratch>, <https://react.dev/blog/2025/02/14/sunsetting-create-react-app>
- Design: “Thinking in React”, lift state to the nearest common parent, **derive totals during render** rather than mirroring into state, no Effects for event handling or data transforms, stable keys, controlled inputs, error boundaries (class-based; `react-error-boundary` is third-party), `lazy` + `Suspense` per route. [V] <https://react.dev/learn/thinking-in-react>, <https://react.dev/learn/you-might-not-need-an-effect>
- Server state in TanStack Query v5 (not Redux); routing with React Router (data mode). Route guards are UX only; the server enforces authorization. [V] <https://tanstack.com/query/latest/docs/framework/react/overview>, <https://reactrouter.com/start/modes>
- **Typed client generated from `api/openapi.yaml`** (`openapi-typescript` + `openapi-fetch`, or Orval); regenerate on spec change and run `tsc --noEmit`. [V] <https://openapi-ts.dev/introduction>, <https://orval.dev/>
- Security: no `dangerouslySetInnerHTML` (else DOMPurify); allowlist `http(s)` URLs; **no tokens in `localStorage`** — prefer `HttpOnly; Secure; SameSite` cookies set by Spring (hence Option S); no secrets in `VITE_*` (bundled into client code); `npm ci` + `npm audit`; strict CSP via hashes or `'self'` (nonce is awkward in a static SPA — inference). [V] <https://cheatsheetseries.owasp.org/cheatsheets/React_Security_Cheat_Sheet.html>, <https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html>, <https://vite.dev/guide/env-and-mode>
- Accessibility (WCAG 2.2 AA): 4.5:1 text and 3:1 UI-component contrast on the dark theme, 24×24 px targets, reflow at 320 px, `autocomplete` on address/payment fields, labelled fields with error suggestions, `aria-live` for cart/coupon results, APG tabs pattern for payment methods. [V] <https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/>, <https://www.w3.org/WAI/ARIA/apg/patterns/tabs/>
- Testing: Vitest + React Testing Library (query by role/label), MSW for API mocks (`onUnhandledRequest: 'error'`), Playwright for the purchase journey with an axe scan per step. [V] <https://vitest.dev/guide/>, <https://testing-library.com/docs/guiding-principles>, <https://playwright.dev/docs/best-practices>
- Suggested structure: `src/app`, `src/features/{catalog,product,cart,payment,orders,auth}/{components,hooks,api}`, `src/shared/{ui,lib,api}`, `e2e/`; features import only from `shared/` and from another feature's public `index.ts`.

## 9. Known gotchas (check before generating code)

- **Boot 4 is a major break**: modular test packages (`org.springframework.boot.webmvc.test.autoconfigure`), `starter-webmvc`, Jackson 3 (`tools.jackson`, `@JacksonComponent` replaces `@JsonComponent`), Hibernate 7.x / Jakarta Persistence 3.2, `@MockitoBean`. Much online sample code targets Boot 3 — do not paste it. [V] <https://docs.spring.io/spring-boot/reference/testing/test-modules.html>
- springdoc is hidden in Initializr for 4.2.0; openapi-generator needs `useSpringBoot4=true`.
- PostgreSQL 19 is not yet in Flyway's support table → use 18.
- Spring Boot docs moved: Maven plugin at `/spring-boot/maven-plugin/`; Flyway docs at `documentation.red-gate.com`.
- Defaults that bite: open-in-view ON, `@ManyToOne` EAGER, `ddl-auto` depends on whether the DB is embedded.
- Frontend: TanStack Query v5 renames (`cacheTime`→`gcTime`, `isLoading`→`isPending`, callbacks removed from `useQuery`); React Router v8 imports from `react-router`; TypeScript 7 removes several tsconfig options and has no programmatic API until 7.1 (typescript-eslint needs an alias). [V]

## 10. AI-codegen checklist (paste into prompts; also the Constitution Check for each plan)

Contract & structure
- [ ] The change is traceable to a requirement id and an acceptance criterion in the feature `spec.md`.
- [ ] The OpenAPI contract was updated first; controllers implement the generated interfaces.
- [ ] Package-by-feature; no cross-module repository/entity access; constructor injection only.
- [ ] No JPA entity crosses the controller boundary; request/response DTOs are explicit.

Persistence
- [ ] Schema change = new Flyway migration (applied ones untouched); `ddl-auto=validate`; `open-in-view=false`.
- [ ] Money is `NUMERIC` + currency in the DB and `BigDecimal` in code; every association is `LAZY`; FK columns are indexed.
- [ ] DB constraints back the invariants (stock ≥ 0, price ≥ 0, unique coupon redemption).

Security
- [ ] Deny-by-default `SecurityFilterChain`; method security with ownership checks on every user-owned resource.
- [ ] Passwords via `DelegatingPasswordEncoder` (Argon2id); generic auth errors; throttling on login/register/coupon.
- [ ] Client never supplies price, total, role, status or owner; totals are recomputed server-side.
- [ ] Order/payment transitions go through the state machine; checkout and pay require `Idempotency-Key`.
- [ ] Stock updates are atomic and conditional; balances use row locks.
- [ ] PAN/CVV/passwords/tokens/secrets are never stored, logged or put in exceptions; payment goes through the `PaymentGateway` port.
- [ ] Errors are Problem Details with no stack trace/SQL; CORS has explicit origins; actuator/Swagger/SBOM are off or authenticated.
- [ ] No secrets in git; dependencies exist, are BOM-managed or pinned, and pass Dependency-Check.

Quality
- [ ] Tests exist for the new behaviour: unit, slice, PostgreSQL Testcontainers, plus 401/403/cross-user cases; no H2.
- [ ] Time comes from `Clock`; no `double` for money; no commented-out code or unexplained suppressions.
- [ ] Actual build/test commands and results are recorded (constitution principle III); unrun checks are listed as not run.

## 11. Items not verified from a primary source (re-check when they matter)

Java LTS designation, HikariCP default values, the pgjdbc SSL parameter page, the RFC 9457 text, the Spring Security test page, the PCI DSS v4.0.1 PDF (403), the Dependabot docs (outside allowed sources), contract-test tooling, and Spring Modulith's `verify()` behaviour on Boot 4.x.
