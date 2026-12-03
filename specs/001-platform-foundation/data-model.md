# Data Model: Platform Foundation (F-001)

**Spec**: [spec.md](./spec.md) | **Research**: [research.md](./research.md)

F-001 introduces **no business data** (FR-006): there is no entity, table or repository. This document defines the six concepts the spec names under Key Entities, with their fields, validation rules and lifecycle. The Member, Store, Catalog, Order, Payment and Shipping data model is a separate manual deliverable (DEL-01, owned by you) and is out of scope here.

## 1. Service configuration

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

## 2. API contract

`api/openapi.yaml`, OpenAPI 3.1.0 restricted to the 3.0-compatible subset (research R-01). Draft: [contracts/openapi.yaml](./contracts/openapi.yaml).

| Part | Content in F-001 |
|---|---|
| Operation | `GET /api/v1/health` (tag `Platform`, `security: []` = explicitly public) |
| Schemas | `HealthStatus`, `Problem`, `FieldError`, `ErrorCode` |
| Shared responses | `Unauthorized` (401), `Forbidden` (403), `BadRequest` (400), `ServiceUnavailable` (503) and the other standard problems reused by every later operation |
| Security scheme | none declared yet; F-002 adds the session-cookie scheme. Until then, non-public operations do not exist, which is why the anonymous sweep (SC-003) asserts "every contracted operation outside the public list returns 401" over an empty set plus the test-only fixture proving the mechanism |

**Rules**: path prefix `/api/v1`; every operation lists its error responses using the shared `Problem` schema; no operation may be added without a handler (build fails) and no `/api/**` handler may exist without an operation (conformance test fails).

## 3. Schema change (migration)

| Field | Rule |
|---|---|
| Location | `backend/src/main/resources/db/migration` |
| Name | `V<integer>__<snake_case_description>.sql`, ordered, never edited after being applied |
| Applied-history record | Flyway's `flyway_schema_history` table (version, description, checksum, success, timestamp) |
| F-001 content | `V1__baseline.sql`: documented schema hardening only (`REVOKE CREATE ON SCHEMA public FROM PUBLIC;`), **no business tables** |

**State**: `pending` → `applied` (checksum recorded) → immutable. A failed migration leaves the service stopped and names the version (edge case). An edited applied migration or a missing one fails validation at start-up (FR-005). From an empty database the latest state is reached in one run; a second start applies nothing (SC-006).

**Safeguards**: `clean-disabled=true`; `ddl-auto=validate`; destructive changes later need a documented rollback (constitution Principle II).

## 4. Error response (problem)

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

## 5. Health status

| Field | Rule |
|---|---|
| Derived from | `DatabaseProbe`: obtain a pooled connection and call `isValid(2)` |
| Healthy | HTTP 200, body `{"status":"UP"}` |
| Not ready | HTTP 503, standard problem with `code=SERVICE_UNAVAILABLE`, no detail |
| Caching | last result reused for `app.health.cache-ttl` (default 2 s) using the injected `Clock` |
| Exposure | public; no versions, hostnames, driver messages or pool statistics |

**Transitions**: `UP` → `not ready` when a probe fails (connect timeout 3 s, validation timeout 2 s, so detected within the cache TTL plus about 5 s, well inside SC-007's 30 s); `not ready` → `UP` on the first successful probe after the TTL, with no restart.

## 6. Feature area (business module)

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

**Rules**: another area may use an area only through its root package (public API); sub-packages are internal; no cycles; controllers do not touch repositories; no entity appears in a web package. A violation fails the verification command and names the offending dependency (FR-018). That the guard fires is proven by a meta-test against a deliberately violating fixture. How to add a seventh area or fill an existing one is documented in [quickstart.md](./quickstart.md).

## Relationships

```text
Service configuration --(feeds)--> Health status, Problem handling, Docs exposure, CORS, Body limit
API contract ----(generates)----> controller interfaces + DTOs --(implemented by)--> Feature areas / platform
Schema change --(applied by Flyway at start-up)--> PostgreSQL ---(probed by)---> Health status
Problem  <--(rendered for every non-2xx by)--  platform.error (+ security handlers)
```
