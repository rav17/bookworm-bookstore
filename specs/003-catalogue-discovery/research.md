# Research: Catalogue & Discovery (F-003)

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)  
**Status**: Planning research complete; no application code changed.

## Brownfield Baseline

- **Command** (run from `backend/`): `.\mvnw.cmd -B -ntp -o clean verify`
- **Observed**: `BUILD SUCCESS`; 322 tests, 0 failures, 0 errors, 0 skipped.
- **Baseline scope**: Current working tree before any F-003 application implementation. It includes the existing F-001/F-002 implementation and the current backend POM state.
- **Known failures from this run**: None.
- **Not run**: No F-003 implementation tests exist yet; this baseline does not verify F-003 behavior.
- Raw Surefire reports are local test artifacts and are not included here. Apply the existing F-002 report-privacy review before sharing any generated reports.

## Existing Integration Constraints

- The solution roadmap assigns F-003 CAT-01–06 and CAT-08. CAT-07, CAT-09, CAT-10, cart, checkout, review submission, and the React UI are later work.
- `backend/src/main/java/com/bookworm/catalog/package-info.java` currently declares the closed Catalog module and contains no catalogue behavior.
- Backend tests live under `backend/src/test/java/com/bookworm`. The `catalog` module already appears in `ModuleBoundaryTest` and does not need module registration.
- The canonical `api/openapi.yaml` is OpenAPI 3.1.0, the source for generated Spring interfaces, and uses `security: []` to explicitly mark public operations. `ContractValidityTest`, `ContractDrift`, and `ContractConformanceTest` check validity, handler parity, response conformance, and the exact public-operation allowlist.
- `SecurityConfig` permits only health/CSRF and F-002 account operations. Catalogue read routes must be added explicitly; `anyRequest().authenticated()` must remain.
- V1 contains no business tables; V2 creates member tables. F-003 must add V3 and later migrations without editing V1/V2.
- `application.yml` already sets `ddl-auto: validate`, `open-in-view: false`, strict Jackson unknown-property handling, request header bounds, and Flyway validation. The test convention is PostgreSQL 18 Testcontainers; H2 is prohibited.
- The existing API uses RFC 9457 Problem Details with a stable error enum, `X-Correlation-Id`, shared response components, and safe generic server errors.

## Decisions

### R-1: Contract-first public reads

- **Decision**: Extend the canonical root OpenAPI contract before controllers. Keep the feature contract at `contracts/openapi.yaml` as a reviewable proposal. Mark every catalogue read operation explicitly public with `security: []`; add only GET routes to the security allowlist.
- **Rationale**: This is the established project workflow. Generated server interfaces and contract tests make undocumented routes and contract drift visible at build time. Public status must be explicit, not inferred from missing security metadata.
- **Alternatives considered**: Code-first controller annotations (rejected because the root OpenAPI contract is authoritative); adding a separate catalogue API version (rejected because existing routes use `/api/v1`).
- **Sources**: [F-002 research](../002-member-access/research.md), [canonical API contract](../../api/openapi.yaml), [engineering standards §4](../../docs/engineering-standards.md), [OpenAPI Specification 3.1.1](https://spec.openapis.org/oas/v3.1.1.html).

### R-2: Read model and data relationships

- **Decision**: Model catalog concepts relationally: Book, Author, Publisher, Category, Genre, BookFormat/Price, BookStock, RelatedBook, HomeSection, and the required join relationships. Keep persistence entities internal and return DTO/projection read models.
- **Rationale**: A book has multiple authors/categories/genres/formats, and each format may have a different price. Relational join tables keep those facts normalized; explicit list/detail DTOs avoid leaking JPA entities. Spring Data projections support selecting only the fields needed by a read operation.
- **Alternatives considered**: Store genres/categories/authors as delimited text or JSON (rejected because relationships need filtering and integrity); return JPA entities (rejected by engineering standards).
- **Sources**: [Spring Data JPA Projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html); [engineering standards §§2–3](../../docs/engineering-standards.md).

### R-3: Format price, filter, and sort semantics

- **Decision**: A price range is evaluated against an individual BookFormat row. When a format is supplied, format and price predicates must match that same row; without a format filter, any format price in range admits the book. The summary shows the lowest listed format price. Price sorting uses that same lowest price; equal sort keys are ordered by book ID.
- **Rationale**: The specification explicitly allows multiple formats with different prices but does not define how one book behaves under a price filter. This rule produces one result per book and avoids matching the format filter on one row and price filter on another.
- **Alternatives considered**: Filter against an arbitrary/default format (rejected because it could hide a matching format); return duplicate results per matching format (rejected because pagination should list books once); treat price as a single Book field (rejected because it contradicts the multi-format edge case).
- **Source**: Approved spec FR-003/FR-004 and the multiple-format edge case; this is a plan-level interpretation to be reviewed with the plan.

### R-4: Search implementation and resource limits

- **Decision**: For the bounded curated dataset, use parameterized, case-insensitive substring search across title, author name, and publisher name. Escape SQL LIKE wildcard characters in user input, cap query length at 100 characters, and combine relationships without duplicate book rows. Use a closed sort allowlist and page-size cap of 100.
- **Rationale**: The approved scope has no catalogue-volume or latency target. A managed external search service or PostgreSQL full-text/trigram index would add dependencies and operational complexity without evidence of need. The cap bounds response/resource use; it aligns with OWASP API4's guidance to limit records returned per page.
- **Alternatives considered**: PostgreSQL full-text search or `pg_trgm` (defer until quality/volume requirements justify it); raw client-controlled `ORDER BY` (rejected); unbounded page size/query length (rejected).
- **Sources**: [OWASP API4:2023](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/); [Spring Data query methods and paging](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html); [engineering standards §§4–5](../../docs/engineering-standards.md).

### R-5: Pagination behavior

- **Decision**: Use zero-based `page`, default 0; `size`, default 20 and maximum 100; and a stable unique ordering. Default sort is title ascending; permitted alternatives are price ascending and descending. Always append book ID as a tiebreaker.
- **Rationale**: The existing engineering standard uses Spring-style `page`, `size`, and `sort=field,dir`. Spring Data supports `Pageable`; PostgreSQL documents that LIMIT/OFFSET requires a unique ORDER BY for predictable subsets and that large offsets can be inefficient. The catalog is bounded and has no deep-pagination requirement.
- **Alternatives considered**: Cursor/keyset paging (defer because current scope has a small curated dataset and no deep-pagination requirement); unspecified or user-defined sort properties (rejected because order must be bounded and deterministic).
- **Sources**: [PostgreSQL 18: LIMIT and OFFSET](https://www.postgresql.org/docs/18/queries-limit.html); [Spring Data paging and sorting](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html); [engineering standards §4](../../docs/engineering-standards.md).

### R-6: Persistence, money, and seed data

- **Decision**: Add V3 schema and V4 curated data as forward-only Flyway migrations. Use `NUMERIC(10,2)` and an ISO currency code for format prices, `BigDecimal` in Java, non-negative price/stock checks, FK indexes, and unique constraints for natural keys. Seed the 20 approved categories plus representative records that exercise all catalogue scenarios. Use INR for the demonstration rows, matching the rupee-denominated examples in the approved solution roadmap.
- **Rationale**: The existing platform uses PostgreSQL 18, Flyway as the only schema mechanism, Hibernate validation, and no `data.sql` alongside Flyway. The engineering standard rejects floating-point money and requires indexed foreign keys. A separate seed migration keeps schema and sample data reviewable.
- **Alternatives considered**: Editing V1/V2 (prohibited); `data.sql` or application startup seeding (inconsistent with the single Flyway schema/data lifecycle); PostgreSQL enum for formats/genres (a lookup table is easier to extend).
- **Sources**: [solution roadmap](../../docs/solution-plan.md), [engineering standards §3](../../docs/engineering-standards.md).

### R-7: Query and transaction shape

- **Decision**: Keep reads in service-owned `@Transactional(readOnly = true)` use cases, use DTO/projection queries, mark associations LAZY, and avoid collection fetch joins on pageable queries. Use parameter-bound criteria and `EXISTS`-style association checks to retain one row per book. Review search `EXPLAIN` output against representative seed data without asserting an index must be selected on a small table.
- **Rationale**: `open-in-view` is disabled. Returning managed entities or lazy collections past the service boundary would risk extra queries and serialization leaks. Spring Data documents projections; PostgreSQL documents unique ordering and the cost of large OFFSET values.
- **Alternatives considered**: Eager associations (rejected by project standard); pageable collection fetch joins (rejected because of duplicate rows/in-memory pagination risks); premature index assertions (rejected because the planner may correctly choose sequential scans on a tiny seed).
- **Sources**: [Spring Data JPA Projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html), [Spring Data paging and sorting](https://docs.spring.io/spring-data/commons/reference/repositories/query-methods-details.html), [PostgreSQL 18 LIMIT/OFFSET](https://www.postgresql.org/docs/18/queries-limit.html), [engineering standards §§2–3](../../docs/engineering-standards.md).

### R-8: Security, errors, and verification

- **Decision**: Expose only required public read fields and GET operations; use the existing Problem response and correlation header; reject invalid bounds, page sizes, sort keys, and malformed IDs at the boundary. Keep exact stock quantity and internal persistence state out of responses. Verify public routes anonymously and verify all other routes remain denied.
- **Rationale**: Public access does not justify unbounded responses or property-level disclosure. Existing deny-by-default security and shared error handling are already tested; F-003 should extend those controls rather than create a separate security pattern.
- **Alternatives considered**: A new error envelope or independent auth mechanism (rejected because it would conflict with platform contracts); returning inventory counts (not required by the spec).
- **Sources**: [OWASP API4:2023](https://owasp.org/API-Security/editions/2023/en/0xa4-unrestricted-resource-consumption/), [canonical API contract](../../api/openapi.yaml), [engineering standards §§4–5 and 7](../../docs/engineering-standards.md).

## Research Source Notes

- The repository's engineering standards are the authoritative project-specific version/convention source. External Spring reference pages are unversioned; confirm any API detail against the Boot 4.1.3/Spring Data version resolved by the backend BOM during implementation.
- The Spring Data projection, pagination, PostgreSQL 18 LIMIT/OFFSET, OpenAPI 3.1.1, and OWASP API4 pages were consulted for this plan. No external full-text search or cache policy was adopted.
- The plan does not assert an unapproved performance target, production scale, or deployment topology.
- The roadmap and original requirements document do not enumerate the 20 category names. Repository search, GitHub code search, and public-web queries did not locate an authoritative project-specific list. The user subsequently approved the project-defined taxonomy recorded in `spec.md` and `data-model.md`; this unblocks V4 seed work, but the list must not be described as brief-derived.
