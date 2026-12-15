# Design Document

## Overview

Extend the existing closed `catalog` module with a public, read-only catalogue API for categories, publishers, book search and filtering, book details, related titles, and curated home sections. Follow the established OpenAPI-first workflow: draft the feature contract, update the canonical `api/openapi.yaml` before implementing controllers, add forward-only PostgreSQL migrations for the catalogue schema and curated demonstration data, then implement generated API interfaces with DTO-based read use cases. Preserve the existing Problem Details format, correlation headers, deny-by-default security, module boundaries, and PostgreSQL Testcontainers verification. No UI, catalogue administration/import, order/review calculations, checkout, or shipping calculation is included.

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-03 | **Spec**: [spec.md](requirements.md)

**Input**: Approved F-003 scope from CAT-01–06 and CAT-08 in the solution roadmap; the user approved this specification for planning.

## Technical Context

**Language/Version**: Java 25; Spring Boot 4.1.3 and Spring Security 7.x, as fixed by the constitution and current backend.

**Primary Dependencies**: Existing Spring MVC, Spring Data JPA, Hibernate, Flyway, Spring Modulith, OpenAPI Generator 7.28.0, and the repository's contract-conformance tooling. Do not add a search engine or new runtime dependency for this bounded, curated dataset.

**Storage**: PostgreSQL 18; Flyway-managed schema; `ddl-auto: validate`; `open-in-view: false`. Add catalogue schema after V2 and curated rows as a separate forward-only migration.

**Testing**: Maven Wrapper, JUnit 5, Spring MVC/security test slices, contract validity/drift/conformance tests, architecture tests, and PostgreSQL 18 Testcontainers via the repository's Podman-compatible setup. No H2.

**Target Platform**: Existing Spring Boot backend and PostgreSQL database. The React UI belongs to F-009 and is not changed here.

**Project Type**: Contract-first REST API in the existing package-by-feature modular monolith.

**Performance Goals**: No latency or throughput target is approved. Enforce bounded query inputs and page sizes; perform the roadmap-required search query-plan review without imposing a brittle index-use threshold on the small demonstration dataset.

**Constraints**: Keep OpenAPI 3.1.0 within the repository's verified 3.0-compatible subset; use generated server interfaces; keep all catalogue endpoints read-only and explicitly public; preserve shared errors and correlation headers; use forward-only Flyway migrations; do not expose exact inventory quantities; do not calculate delivery dates, ratings, or copies-sold values from address, shipping, order, or review data.

**Scale/Scope**: One capstone application/database and a curated demonstration dataset containing the 20 approved categories. No production catalogue-volume or multi-instance claim is introduced.

## Project Structure

### Documentation (this feature)

```text
specs/003-catalogue-discovery/
├── plan.md
├── research.md
├── data-model.md
├── contracts/
│   └── openapi.yaml
├── quickstart.md
└── tasks.md             # Produced only by /speckit-tasks after plan approval
```

### Source Code (repository root)

```text
api/
└── openapi.yaml          # Canonical contract; update before controller implementation
backend/src/main/java/com/bookworm/catalog/
├── book/                 # Book, format, stock and read use cases
├── author/               # Author read model
├── category/             # Category read use cases
├── publisher/            # Publisher read use cases
├── home/                 # Curated home-section read use cases
└── web/                  # Generated API interface implementations and HTTP mapping
backend/src/main/resources/db/migration/
├── V1__baseline.sql      # Immutable
├── V2__member_access.sql # Immutable
├── V3__catalogue.sql     # Planned catalogue schema
└── V4__catalogue_demo_data.sql # Planned curated seed data
backend/src/test/java/com/bookworm/catalog/
└── ...                   # Focused unit, MVC and PostgreSQL integration tests
```

**Structure Decision**: Fill the existing `catalog` business module; do not register a new module because `ModuleBoundaryTest` already includes `catalog` among the six closed business areas. Keep persistence and query implementation inside the module. Controllers implement generated contract interfaces and delegate to read-only services. No frontend or administrative module is introduced.

## Constitution Check

*GATE: Passed before Phase 0; re-checked after Phase 1 design.*

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | The approved [specification](requirements.md) defines F-003 user stories, FRs, SCs, edge cases, and exclusions before application-code changes. |
| II. Evidence-Based Brownfield Changes | PASS | Read the repository roadmap, standards, constitution, canonical OpenAPI contract, catalog module marker, security configuration, migration history, contract/architecture tests, and F-002 design. The pre-change full backend baseline passed: 322 tests, 0 failures, 0 errors, 0 skipped. |
| III. Verifiable Outcomes | PASS | The implementation sequence and [quickstart](#testing-strategy) map catalogue behavior to contract, MVC, database, security, migration, and query-plan checks. Record actual implementation results later; none are claimed by this plan. |
| IV. Bounded Exploration | N/A | This is bounded delivery planning, not an exploratory prototype. |
| V. Explicit Review and Scope Control | PASS — IMPLEMENTATION APPROVED | The user approved the F-003 plan, tasks, and implementation scope. This does not authorize deployment or AWS changes. |
| VI. Capstone Stack and Engineering Standards | PASS | Java 25, Spring Boot 4.1.3, PostgreSQL 18, OpenAPI 3.1.0, Maven Wrapper, and the §10 AI-codegen checklist are applied below. No new dependencies are proposed. |

### AI-codegen checklist (engineering-standards.md §10)

| Checklist obligation | Plan disposition |
|---|---|
| Trace work to requirement IDs and acceptance scenarios | Map implementation tasks and tests to FR-001–FR-014, SC-001–SC-005, and the five user stories. |
| OpenAPI first; generated interfaces implemented by controllers | Add operations to the feature contract and canonical `api/openapi.yaml` before controllers; implement generated interfaces. |
| Package-by-feature, module boundaries, constructor injection | Fill the existing closed `com.bookworm.catalog` module; use constructor injection; do not access another module's repositories or entities. |
| DTOs at HTTP boundary; no JPA entities in controllers | Use explicit generated request/response DTOs and internal projections/read models; never return persistence entities. |
| Forward Flyway migration; validate schema; disable open-in-view | Add V3 schema and V4 curated-data migrations; preserve `ddl-auto: validate` and `open-in-view: false`; never edit V1 or V2. |
| Money, lazy associations, and indexed foreign keys | Store format prices as `NUMERIC` plus ISO currency and represent amounts with `BigDecimal`; declare associations LAZY; index foreign keys and query-path columns. |
| Database constraints enforce invariants | Add primary/foreign keys, unique category/publisher/format keys, non-negative price/stock constraints, bounded rating, and non-self-related-book constraint. |
| Deny-by-default security and ownership checks | Explicitly allow only catalogue GET routes; retain deny-by-default for other routes. Ownership checks are N/A because the resources are public. |
| Password hashing, generic auth failures, and auth throttling | N/A: F-003 adds no authentication or password operation. |
| Client cannot set protected properties; server owns data | N/A for write schemas: F-003 defines no catalogue mutation endpoints; public DTOs expose availability, not internal stock quantity. |
| Order/payment idempotency and state machines | N/A: no order, payment, cart, or checkout operation is added. |
| Atomic stock updates and balance locking | N/A: F-003 reads seeded stock only and performs no stock mutation. F-005 must integrate through an approved catalog boundary. |
| Never log/store PAN, CVV, passwords, tokens, or secrets | No such data is part of F-003. Preserve existing logging and secret-handling rules. |
| Problem Details, CORS, and protected operational endpoints | Reuse shared RFC 9457 Problem responses and correlation headers; preserve explicit CORS and existing actuator/docs exposure. |
| Dependency/supply-chain checks and no committed secrets | No dependency changes or secrets are proposed. Run the existing scan if the implementation changes dependencies. |
| Unit, slice, PostgreSQL tests; no H2 | Add focused service/repository/controller/security/contract tests using PostgreSQL 18 Testcontainers where persistence is involved. |
| Injected Clock, exact money, and clean code | No computed time is required; delivery date is supplied by curated data. Use `BigDecimal`, no float money, and no unexplained suppressions. |
| Record actual validation and checks not run | Record the exact commands and observed results in feature tasks after implementation; do not report the planned quickstart as executed. |

## Complexity Tracking

No constitution violations are proposed. No new application module, external search service, importer, admin endpoint, or runtime dependency is introduced. V3/V4 are the minimum additive schema/data changes needed to provide the approved curated catalogue.

## Research

### Research: Catalogue & Discovery (F-003)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)  
**Status**: Planning research complete; no application code changed.

#### Brownfield Baseline

- **Command** (run from `backend/`): `.\mvnw.cmd -B -ntp -o clean verify`
- **Observed**: `BUILD SUCCESS`; 322 tests, 0 failures, 0 errors, 0 skipped.
- **Baseline scope**: Current working tree before any F-003 application implementation. It includes the existing F-001/F-002 implementation and the current backend POM state.
- **Known failures from this run**: None.
- **Not run**: No F-003 implementation tests exist yet; this baseline does not verify F-003 behavior.
- Raw Surefire reports are local test artifacts and are not included here. Apply the existing F-002 report-privacy review before sharing any generated reports.

#### Existing Integration Constraints

- The solution roadmap assigns F-003 CAT-01–06 and CAT-08. CAT-07, CAT-09, CAT-10, cart, checkout, review submission, and the React UI are later work.
- `backend/src/main/java/com/bookworm/catalog/package-info.java` currently declares the closed Catalog module and contains no catalogue behavior.
- Backend tests live under `backend/src/test/java/com/bookworm`. The `catalog` module already appears in `ModuleBoundaryTest` and does not need module registration.
- The canonical `api/openapi.yaml` is OpenAPI 3.1.0, the source for generated Spring interfaces, and uses `security: []` to explicitly mark public operations. `ContractValidityTest`, `ContractDrift`, and `ContractConformanceTest` check validity, handler parity, response conformance, and the exact public-operation allowlist.
- `SecurityConfig` permits only health/CSRF and F-002 account operations. Catalogue read routes must be added explicitly; `anyRequest().authenticated()` must remain.
- V1 contains no business tables; V2 creates member tables. F-003 must add V3 and later migrations without editing V1/V2.
- `application.yml` already sets `ddl-auto: validate`, `open-in-view: false`, strict Jackson unknown-property handling, request header bounds, and Flyway validation. The test convention is PostgreSQL 18 Testcontainers; H2 is prohibited.
- The existing API uses RFC 9457 Problem Details with a stable error enum, `X-Correlation-Id`, shared response components, and safe generic server errors.

#### Decisions

##### R-1: Contract-first public reads

- **Decision**: Extend the canonical root OpenAPI contract before controllers. Keep the feature contract at `contracts/openapi.yaml` as a reviewable proposal. Mark every catalogue read operation explicitly public with `security: []`; add only GET routes to the security allowlist.
- **Rationale**: This is the established project workflow. Generated server interfaces and contract tests make undocumented routes and contract drift visible at build time. Public status must be explicit, not inferred from missing security metadata.
- **Alternatives considered**: Code-first controller annotations (rejected because the root OpenAPI contract is authoritative); adding a separate catalogue API version (rejected because existing routes use `/api/v1`).
- **Sources**: [F-002 research](../../../specs/002-member-access/research.md), [canonical API contract](../../../api/openapi.yaml), [engineering standards §4](../../../docs/engineering-standards.md), [OpenAPI Specification 3.1.1](https://spec.openapis.org/oas/v3.1.1.html).

##### R-2: Read model and data relationships

- **Decision**: Model catalog concepts relationally: Book, Author, Publisher, Category, Genre, BookFormat/Price, BookStock, RelatedBook, HomeSection, and the required join relationships. Keep persistence entities internal and return DTO/projection read models.
- **Rationale**: A book has multiple authors/categories/genres/formats, and each format may have a different price. Relational join tables keep those facts normalized; explicit list/detail DTOs avoid leaking JPA entities. Spring Data projections support selecting only the fields needed by a read operation.
- **Alternatives considered**: Store genres/categories/authors as delimited text or JSON (rejected because relationships need filtering and integrity); return JPA entities (rejected by engineering standards).
- **Sources**: [Spring Data JPA Projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html); [engineering standards §§2–3](../../../docs/engineering-standards.md).

##### R-3: Format price, filter, and sort semantics

- **Decision**: A price range is evaluated against an individual BookFormat row. When a format is supplied, format and price predicates must match that same row; without a format filter, any format price in range admits the book. The summary shows the lowest listed format price. Price sorting uses that same lowest price; equal sort keys are ordered by book ID.
- **Rationale**: The specification explicitly allows multiple formats with different prices but does not define how one book behaves under a price filter. This rule produces one result per book and avoids matching the format filter on one row and price filter on another.
- **Alternatives considered**: Filter against an arbitrary/default format (rejected because it could hide a matching format); return duplicate results per matching format (rejected because pagination should list books once); treat price as a single Book field (rejected because it contradicts the multi-format edge case).
- **Source**: Approved spec FR-003/FR-004 and the multiple-format edge case; this is a plan-level interpretation to be reviewed with the plan.

##### R-4: Search implementation and resource limits

- **Decision**: For the bounded curated dataset, use parameterized, case-insensitive substring search across title, author name, and publisher name. Escape SQL LIKE wildcard characters in user input, cap query length at 100 characters, and combine relationships without duplicate book rows. Use a closed sort allowlist and page-size cap of 100.
- **Rationale**: The approved scope has no catalogue-volume or latency target. A managed external search service or PostgreSQL full-text/trigram index would add dependencies and operational complexity without evidence of need. The cap bounds response/resource use; it aligns with OWASP API4's guidance to limit records returned per page.
- **Alternatives considered**: PostgreSQL full-text search or `pg_trgm` (defer until quality/volume requirements justify it); raw client-controlled `ORDER BY` (rejected); unbounded page size/query length (rejected).
- **Sources**: [OWASP API4:2023](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/); [Spring Data query methods and paging](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html); [engineering standards §§4–5](../../../docs/engineering-standards.md).

##### R-5: Pagination behavior

- **Decision**: Use zero-based `page`, default 0; `size`, default 20 and maximum 100; and a stable unique ordering. Default sort is title ascending; permitted alternatives are price ascending and descending. Always append book ID as a tiebreaker.
- **Rationale**: The existing engineering standard uses Spring-style `page`, `size`, and `sort=field,dir`. Spring Data supports `Pageable`; PostgreSQL documents that LIMIT/OFFSET requires a unique ORDER BY for predictable subsets and that large offsets can be inefficient. The catalog is bounded and has no deep-pagination requirement.
- **Alternatives considered**: Cursor/keyset paging (defer because current scope has a small curated dataset and no deep-pagination requirement); unspecified or user-defined sort properties (rejected because order must be bounded and deterministic).
- **Sources**: [PostgreSQL 18: LIMIT and OFFSET](https://www.postgresql.org/docs/18/queries-limit.html); [Spring Data paging and sorting](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html); [engineering standards §4](../../../docs/engineering-standards.md).

##### R-6: Persistence, money, and seed data

- **Decision**: Add V3 schema and V4 curated data as forward-only Flyway migrations. Use `NUMERIC(10,2)` and an ISO currency code for format prices, `BigDecimal` in Java, non-negative price/stock checks, FK indexes, and unique constraints for natural keys. Seed the 20 approved categories plus representative records that exercise all catalogue scenarios. Use INR for the demonstration rows, matching the rupee-denominated examples in the approved solution roadmap.
- **Rationale**: The existing platform uses PostgreSQL 18, Flyway as the only schema mechanism, Hibernate validation, and no `data.sql` alongside Flyway. The engineering standard rejects floating-point money and requires indexed foreign keys. A separate seed migration keeps schema and sample data reviewable.
- **Alternatives considered**: Editing V1/V2 (prohibited); `data.sql` or application startup seeding (inconsistent with the single Flyway schema/data lifecycle); PostgreSQL enum for formats/genres (a lookup table is easier to extend).
- **Sources**: [solution roadmap](../../../docs/solution-plan.md), [engineering standards §3](../../../docs/engineering-standards.md).

##### R-7: Query and transaction shape

- **Decision**: Keep reads in service-owned `@Transactional(readOnly = true)` use cases, use DTO/projection queries, mark associations LAZY, and avoid collection fetch joins on pageable queries. Use parameter-bound criteria and `EXISTS`-style association checks to retain one row per book. Review search `EXPLAIN` output against representative seed data without asserting an index must be selected on a small table.
- **Rationale**: `open-in-view` is disabled. Returning managed entities or lazy collections past the service boundary would risk extra queries and serialization leaks. Spring Data documents projections; PostgreSQL documents unique ordering and the cost of large OFFSET values.
- **Alternatives considered**: Eager associations (rejected by project standard); pageable collection fetch joins (rejected because of duplicate rows/in-memory pagination risks); premature index assertions (rejected because the planner may correctly choose sequential scans on a tiny seed).
- **Sources**: [Spring Data JPA Projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html), [Spring Data paging and sorting](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html), [PostgreSQL 18 LIMIT/OFFSET](https://www.postgresql.org/docs/18/queries-limit.html), [engineering standards §§2–3](../../../docs/engineering-standards.md).

##### R-8: Security, errors, and verification

- **Decision**: Expose only required public read fields and GET operations; use the existing Problem response and correlation header; reject invalid bounds, page sizes, sort keys, and malformed IDs at the boundary. Keep exact stock quantity and internal persistence state out of responses. Verify public routes anonymously and verify all other routes remain denied.
- **Rationale**: Public access does not justify unbounded responses or property-level disclosure. Existing deny-by-default security and shared error handling are already tested; F-003 should extend those controls rather than create a separate security pattern.
- **Alternatives considered**: A new error envelope or independent auth mechanism (rejected because it would conflict with platform contracts); returning inventory counts (not required by the spec).
- **Sources**: [OWASP API4:2023](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/), [canonical API contract](../../../api/openapi.yaml), [engineering standards §§4–5 and 7](../../../docs/engineering-standards.md).

#### Research Source Notes

- The repository's engineering standards are the authoritative project-specific version/convention source. External Spring reference pages are unversioned; confirm any API detail against the Boot 4.1.3/Spring Data version resolved by the backend BOM during implementation.
- The Spring Data projection, pagination, PostgreSQL 18 LIMIT/OFFSET, OpenAPI 3.1.1, and OWASP API4 pages were consulted for this plan. No external full-text search or cache policy was adopted.
- The plan does not assert an unapproved performance target, production scale, or deployment topology.
- The roadmap and original requirements document do not enumerate the 20 category names. Repository search, GitHub code search, and public-web queries did not locate an authoritative project-specific list. The user subsequently approved the project-defined taxonomy recorded in `spec.md` and `data-model.md`; this unblocks V4 seed work, but the list must not be described as brief-derived.

## Data Models

### Data Model Proposal: Catalogue & Discovery (F-003)

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md) | **Research**: [research.md](#research)  
**Review status**: Reviewed and approved with the plan; F-003 implementation is authorized, but deployment is not.

**Category source decision**: The repository roadmap and original requirements document do not provide the 20 names, and repository/public-web searches found no authoritative project-specific list. The user approved the project-defined F-003 taxonomy below; do not describe it as source-verified or change it without approval.

1. Fiction
2. Mystery & Thriller
3. Romance
4. Science Fiction & Fantasy
5. Horror
6. Historical Fiction
7. Contemporary Fiction
8. Literary Fiction
9. Poetry
10. Drama & Plays
11. Children’s Books
12. Young Adult
13. Comics & Graphic Novels
14. Biography & Memoir
15. History
16. Business & Economics
17. Self-Help & Personal Development
18. Science & Technology
19. Education & Reference
20. Religion & Spirituality

The existing V1 migration creates no business tables and V2 contains member/access tables. This proposal adds catalogue tables through V3 and curated demonstration rows through V4. It does not add catalogue authoring/import, order/review aggregation, or stock mutation.

#### 1. Book

**Table**: `book`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Public resource identifier. |
| `title` | `varchar(250)`, not null | Display title. |
| `description` | `text`, not null | Public description. |
| `language_code` | `varchar(8)`, not null | BCP 47 language tag used by the language filter. |
| `publisher_id` | UUID, not null, FK to `publisher.id` | Index the FK. |
| `display_rating` | `numeric(2,1)`, nullable, check 0–5 | Curated display value; never computed from reviews in F-003. |
| `display_copies_sold` | `bigint`, nullable, check >= 0 | Curated display value; never computed from orders in F-003. |
| `tentative_delivery_date` | `date`, nullable | Supplied directly by curated data; not calculated from a delivery address. |

`BookStock` is separate so the public read model can expose only availability and so a later inventory write contract can be introduced without leaking JPA entities across modules.

**Table**: `book_stock`

| Field | Type / rule | Notes |
|---|---|---|
| `book_id` | UUID primary key, FK to `book.id` | One stock row per book. |
| `available_quantity` | integer, not null, check >= 0 | F-003 reads this value only; responses expose `available = available_quantity > 0`, not the quantity. |

#### 2. Authors and publishers

**Table**: `author`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Stable public identifier for internal relationships. |
| `name` | `varchar(160)`, not null | Public author name. |
| `biography` | `text`, nullable | If absent, the detail representation omits it and the consumer indicates it is unavailable. |

**Table**: `publisher`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Public resource identifier. |
| `name` | `varchar(160)`, not null | Public publisher name. |
| `slug` | `varchar(180)`, not null, unique | Stable browse key; normalize to lowercase in curated rows. |

#### 3. Categories and genres

**Table**: `category`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Public category identifier. |
| `name` | `varchar(100)`, not null | One of the 20 user-approved F-003 category names. |
| `slug` | `varchar(120)`, not null, unique | Stable browse/filter key. |
| `display_order` | smallint, not null, unique | Stable category-list ordering. |

**Table**: `genre`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Stable internal identifier. |
| `name` | `varchar(100)`, not null, unique | Genre shown on book details; distinct from the 20 browse categories. |

#### 4. Formats and prices

**Table**: `book_format`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Stable format-offer identifier. |
| `book_id` | UUID, not null, FK to `book.id` | Index the FK. |
| `format_code` | `varchar(32)`, not null | References the curated format vocabulary; no PostgreSQL enum. |
| `price_amount` | `numeric(10,2)`, not null, check >= 0 | Represent in Java with `BigDecimal`; no float/double arithmetic. |
| `currency_code` | `char(3)`, not null | ISO 4217; curated demo rows use INR. |

**Constraints**: unique `(book_id, format_code, currency_code)`. Formats and prices belong to the same row so format and price filters can be evaluated together.

#### 5. Relationships

| Table | Keys and constraints | Purpose |
|---|---|---|
| `book_author` | `book_id` FK, `author_id` FK, `display_order`; primary key `(book_id, author_id)` and unique `(book_id, display_order)` | Many authors per book and deterministic author order. |
| `book_category` | `book_id` FK, `category_id` FK; primary key `(book_id, category_id)` | Books may be assigned to multiple categories. |
| `book_genre` | `book_id` FK, `genre_id` FK; primary key `(book_id, genre_id)` | Books may have multiple genres. |
| `related_book` | `book_id` FK, `related_book_id` FK, `relation_type`, `display_order`; primary key `(book_id, related_book_id)`; check IDs differ | Curated up-sell/cross-sell relationship and display order. |
| `home_section` | `section_key` primary key, `title`, `display_order` | Exactly the three approved curated sections are seeded. |
| `home_section_book` | `section_key` FK, `book_id` FK, `display_order`; primary key `(section_key, book_id)` and unique `(section_key, display_order)` | Curated book membership and order within a section. |

Every foreign key column used for reverse lookup must have an index. Join-table composite key order should serve its primary access path; add a reverse index where queries start from the other side.

**Candidate query indexes**: `book(publisher_id)`, `book(language_code)`, `book_author(author_id, book_id)`, `book_category(category_id, book_id)`, `book_genre(genre_id, book_id)`, `book_format(format_code, price_amount, book_id)`, and `related_book(book_id, display_order)`. The unique `(section_key, display_order)` constraint already indexes home-section ordering. Confirm or simplify other candidates against the actual query plan and seed size; do not retain indexes without a query/use-case reason.

#### 6. Relationship diagram

```text
Publisher 1 ─── * Book 1 ─── * BookFormat
                    │
                    ├── 1 BookStock
                    ├── * BookAuthor * ─── 1 Author
                    ├── * BookCategory * ─── 1 Category
                    ├── * BookGenre * ─── 1 Genre
                    └── * RelatedBook * ─── Book
HomeSection 1 ─── * HomeSectionBook * ─── 1 Book
```

#### 7. Read and validation rules

- The book list and detail response are DTOs/projections. No JPA entity crosses the web boundary.
- Search matches title, author name, or publisher name case-insensitively using parameterized values. Escape `%` and `_` so user text is treated as text, not a pattern.
- Language and category/publisher filters are equality filters. Format and price filters must match the same `book_format` row. Price bounds are inclusive.
- With no format filter, a book matches the price range if any format price is in range. Its list `startingPrice` is the minimum configured format price.
- Default ordering is title ascending; permitted price ordering uses `startingPrice`. Append book UUID to every sort for stable page boundaries.
- Pagination is zero-based: default `page=0`, default `size=20`, maximum `size=100`. Reject negative page, size outside 1–100, unsupported sort fields/directions, search text longer than 100, negative prices, and `minPrice > maxPrice` with the shared 400 Problem response.
- A malformed UUID is a 400; a well-formed but unknown book ID is a 404. A search/filter matching nothing returns an empty page, not an error.
- Rating, copies-sold, biography, and tentative date are optional catalogue values. Do not synthesize values. Omit unconfigured values from JSON; the eventual UI must communicate that they are unavailable.
- A related-book list excludes the source book and preserves curated order. An unknown source book is a 404; a known book with no relationships returns an empty list.
- A home section with no eligible curated books is omitted. Section membership and ordering are not personalized from member history.
- All three demo home sections, all 20 categories, and enough records for search/filter/pagination acceptance tests are inserted by V4. Seed data must include ties on price, multiple formats/authors/categories, missing optional values, and zero stock.

#### 8. Migration and compatibility

- Add `V3__catalogue.sql` for tables, indexes, and constraints; add `V4__catalogue_demo_data.sql` for categories and curated sample data.
- Keep V1 and V2 immutable. Flyway remains the only schema/data initialization mechanism; do not add `schema.sql` or `data.sql`.
- Verify migration from an empty PostgreSQL 18 database and from the existing V2 schema, a no-op second startup, and Hibernate schema validation.
- The application rollback is redeploying the prior version. Do not drop catalogue tables or demo rows as an automatic rollback.
- F-003 does not mutate stock. F-005 must define a module-safe inventory update/reservation interface before order code can change `book_stock`.

## Interfaces

### specs/003-catalogue-discovery/contracts/openapi.yaml

Referenced by path only: 483 lines, over the 200-line limit.

## Testing Strategy

### F-003 Validation Guide

**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)  
**Status**: Backend API implementation complete. Automated acceptance and regression scenarios passed in full backend verification; no live-server/manual UI run was performed. F-009 owns the UI.

The automated API acceptance and regression scenarios have passed; the manual smoke-test procedures below are documented for future local runs and were not performed against a separately started server. The pre-change baseline is recorded in [research.md](#research).

#### Prerequisites

- JDK 25 and the committed Maven Wrapper.
- Podman running with the repository's configured Testcontainers connection.
- PostgreSQL 18 for database-backed test execution.
- From `backend/`, the required database settings for local application startup are supplied through the environment as documented in the [runbook](../../../docs/runbook.md).
- No frontend is required; F-009 owns the React UI.

#### Build and contract verification

From `backend/`, run:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Observed verification:

- OpenAPI generation, contract validity/conformance, handler-drift, module-boundary, migration, security, and catalogue integration checks passed.
- `.\mvnw.cmd -B -ntp -o clean verify` completed with 348 tests, 0 failures, 0 errors, and 0 skipped.
- API acceptance scenarios were exercised through PostgreSQL-backed integration tests and contract/security tests. The manual HTTP/UI procedures below remain available but were not run against a separately started server.

#### API acceptance scenarios

Against the locally running backend, validate the following public GET operations. All are expected to work without a member session and return the shared `X-Correlation-Id` header.

1. `GET /api/v1/categories` returns exactly 20 categories in stable display order.
2. `GET /api/v1/publishers` returns the curated publishers; selecting one and using `GET /api/v1/books?publisherId=<uuid>` returns only that publisher's books.
3. `GET /api/v1/books?q=<term>&categoryId=<uuid>&language=<code>&format=<code>&minPrice=<amount>&maxPrice=<amount>&page=0&size=20&sort=title,asc` returns only books matching all supplied filters.
4. Repeat with `sort=price,asc` and `sort=price,desc`; tied prices remain stable because book ID is the final order key. A book with multiple formats is included only when the same format row satisfies the selected format and price range.
5. `GET /api/v1/books/<uuid>` returns required detail fields, all format prices, an availability boolean, and the catalogue-supplied delivery date labelled as an estimate rather than a guarantee. When biography, rating, copies-sold, or delivery-date data is absent, the eventual consumer identifies it as unavailable instead of fabricating a value.
6. `GET /api/v1/books/<uuid>/related` returns curated related books in order, or an empty list for a known book with none.
7. `GET /api/v1/home` returns populated curated sections, omits empty sections, and is identical for a visitor and a signed-in member when the catalogue state is unchanged.

#### Negative and boundary scenarios

- Invalid UUID, negative page, size 0 or greater than 100, unsupported sort, query longer than 100 characters, negative price, or `minPrice > maxPrice` returns a 400 shared Problem response with no SQL/internal detail.
- A syntactically valid but unknown book UUID returns 404; a search/filter with no match returns a successful empty page.
- A search term containing SQL punctuation and LIKE wildcard characters is handled as data, not executable SQL or an unintended wildcard pattern.
- A book with zero available quantity is returned with `available: false`; the exact quantity is not exposed.
- Anonymous GETs succeed. Non-catalogue protected routes remain denied to anonymous callers, and no catalogue mutation route is introduced.
- Related lists exclude the source book; missing home-section content does not produce an empty visible section.

#### Database and query-plan checks

- Test migration from an empty PostgreSQL 18 database and upgrade from the existing V2 schema. Confirm a second startup is a no-op and Hibernate validates the schema.
- Review `EXPLAIN` for representative text and filter queries after loading the curated seed. Record the observed plan; do not require a particular index scan when PostgreSQL correctly chooses a sequential scan for a small dataset.
- Use only PostgreSQL-backed persistence tests; H2 is not an acceptable substitute.

The representative seeded text + EBOOK price-filter query plan used `idx_book_format_search` for the price bounds and primary-key lookups for matching books, formats, and stock. Publisher and author lookups used sequential scans on the small seed. `EXPLAIN (ANALYZE, BUFFERS)` returned one row with 37 shared buffer hits, 1.697 ms planning time, and 0.340 ms execution time; no latency target or required index choice is implied.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Catalogue & Discovery

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-03
**Feature**: [spec.md](requirements.md)

##### Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

##### Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria after clarification
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes without unresolved content/data rules
- [x] No implementation details leak into specification

##### Notes

- The user selected a curated demonstration dataset, catalogue-supplied tentative delivery dates, and curated ratings, copies-sold values, and home-section lists.
- F-003 excludes administrator catalogue authoring/import and live rating/order calculations.
- The specification is ready for user review and approval; do not proceed to `/speckit-plan` until approval is explicit.

## Unmapped Content

### Design Decisions

1. **Public contract and boundaries**: Provide explicit public `GET` operations for categories, publishers, books/search, book details, related books, and home sections. Add `security: []` for each public operation. The canonical root contract remains the source of truth; feature `contracts/openapi.yaml` is the proposed F-003 surface. Reuse shared Problem responses, correlation headers, and the existing OpenAPI 3.1.0 compatible subset.
2. **Catalogue model**: Normalize books, authors, publishers, categories, genres, formats/prices, stock, related titles, and home-section memberships. A book can have multiple authors, categories, genres, and priced formats. Category, publisher, and book IDs are UUIDs; category/publisher slugs and relationship keys are database-constrained. Format prices use `NUMERIC(10,2)` and an ISO currency code; the curated capstone examples use INR. Rating and copies-sold are optional curated display values, not computed aggregates.
3. **Filter and price semantics**: Apply format and inclusive price-range constraints to the same book-format row. If no format is selected, a book matches a price range when any of its formats is within it. Search results show the lowest listed format price as the starting price; details show all formats and their prices. A range with `minPrice > maxPrice` is a validation error. This gives the multiple-format edge case one deterministic interpretation.
4. **Search, sorting, and paging**: For the bounded seed dataset, use parameterized case-insensitive substring matching across title, author name, and publisher name; escape `LIKE` wildcard characters in user input and cap `q` at 100 characters. Do not add PostgreSQL full-text or trigram dependencies without measured need. Use `page` (zero-based, default 0), `size` (default 20, maximum 100), and a closed sort allowlist matching the spec: title ascending by default, or lowest format price ascending/descending. Append book ID as the unique tiebreaker for every order. Invalid sort/page/size/range values return the shared 400 Problem response.
5. **Persistence and curated data**: V3 adds schema only; V4 seeds the 20 approved categories and representative books, authors, publishers, formats/prices, stock, relationships, and all three home sections. The sample data must exercise filters, missing optional detail values, unavailable stock, multiple formats, price ties, and pagination. Do not add `data.sql`, an importer, or public write endpoints. Flyway migrations remain immutable once applied.
6. **Read performance and transaction boundary**: Use service-owned `@Transactional(readOnly = true)` operations and DTO/projection queries. Keep associations explicitly LAZY; do not collection-fetch-join a paged result. Use `EXISTS`-style relationship filtering or equivalent criteria so a book appears only once. Review `EXPLAIN` output on the search query with representative data; do not assert that every index is selected on a small table.
7. **Security and data exposure**: Keep the current deny-by-default filter chain and extend its explicit allowlist only for the catalogue GET routes. Keep all non-catalogue routes protected. Return an availability boolean, not exact stock quantity. Do not expose unpublished/internal fields or raw database errors. Preserve existing CORS, CSP, Problem Details, and correlation behavior. F-003 returns explicit empty page/list results and omits unconfigured optional values; F-009 owns the customer-facing empty and unavailable labels.
8. **Compatibility and future stock ownership**: V3/V4 are additive after V2 and must migrate from both an empty database and the existing V2 schema. Rollback means redeploying the prior application version; do not drop catalogue data or run Flyway clean. F-003 only reads stock. F-005 must define a module-safe inventory update contract rather than reaching into the catalog repository/entity.

### Implementation Sequence

1. Review the data model and feature contract; update canonical `api/openapi.yaml` first, including success/error schemas, limits, public security declarations, and Problem/correlation references.
2. Add V3 catalogue tables, constraints, and indexes, then V4 curated demonstration data. Verify migration from an empty PostgreSQL 18 database, from V2, no-op restart, and Hibernate schema validation.
3. Implement category/publisher/book/home read repositories and service use cases inside the catalog module. Add deterministic filter, price, sorting, and pagination behavior with DTO projections.
4. Implement generated API interfaces in `catalog.web`; map invalid query values to the existing shared 400 Problem response and missing book/detail resources to 404.
5. Extend the security GET allowlist and contract conformance/public-operation assertions. Verify anonymous reads and identical catalogue results for visitor/member contexts while preserving denial for all other paths.
6. Add focused tests for the acceptance scenarios: all 20 categories; publisher/category membership; text and filter matches; same-format price filtering; inclusive bounds; sort allowlist and ID tiebreaking; page boundaries; detail fields/availability; related books; curated home sections; and invalid/unknown requests.
7. Run focused and full backend verification, including PostgreSQL Testcontainers and architecture/contract guards. Inspect the search query plan on representative seed data and record its actual result without claiming a latency target.
8. Update the runbook only where observed user-facing commands or behavior change; record exact commands, outputs, failures, and checks not run in the feature tasks. Review contract/spec/plan drift before task generation and again at convergence.

### Open Risks (not blockers to this design)

- The original requirements source did not enumerate category names, and no authoritative external list was found. The user approved a project-defined taxonomy recorded in the [specification](requirements.md) and [data model](#data-models); use it for V4 without representing it as brief-derived.
- Ratings and copies-sold are static demonstration values. They must not be described as live review/order aggregates; future review/order features need separate ownership and reconciliation decisions.
- F-005 will need a reviewed cross-module stock reservation/update contract. F-003 intentionally does not implement that write path.
- No production search scale, latency objective, caching policy, or deployment topology has been approved.
