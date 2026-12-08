# Implementation Plan: Catalogue & Discovery (F-003)

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-03 | **Spec**: [spec.md](./spec.md)

**Input**: Approved F-003 scope from CAT-01–06 and CAT-08 in the solution roadmap; the user approved this specification for planning.

## Summary

Extend the existing closed `catalog` module with a public, read-only catalogue API for categories, publishers, book search and filtering, book details, related titles, and curated home sections. Follow the established OpenAPI-first workflow: draft the feature contract, update the canonical `api/openapi.yaml` before implementing controllers, add forward-only PostgreSQL migrations for the catalogue schema and curated demonstration data, then implement generated API interfaces with DTO-based read use cases. Preserve the existing Problem Details format, correlation headers, deny-by-default security, module boundaries, and PostgreSQL Testcontainers verification. No UI, catalogue administration/import, order/review calculations, checkout, or shipping calculation is included.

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

## Constitution Check

*GATE: Passed before Phase 0; re-checked after Phase 1 design.*

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | The approved [specification](./spec.md) defines F-003 user stories, FRs, SCs, edge cases, and exclusions before application-code changes. |
| II. Evidence-Based Brownfield Changes | PASS | Read the repository roadmap, standards, constitution, canonical OpenAPI contract, catalog module marker, security configuration, migration history, contract/architecture tests, and F-002 design. The pre-change full backend baseline passed: 322 tests, 0 failures, 0 errors, 0 skipped. |
| III. Verifiable Outcomes | PASS | The implementation sequence and [quickstart](./quickstart.md) map catalogue behavior to contract, MVC, database, security, migration, and query-plan checks. Record actual implementation results later; none are claimed by this plan. |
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

## Design Decisions

1. **Public contract and boundaries**: Provide explicit public `GET` operations for categories, publishers, books/search, book details, related books, and home sections. Add `security: []` for each public operation. The canonical root contract remains the source of truth; feature `contracts/openapi.yaml` is the proposed F-003 surface. Reuse shared Problem responses, correlation headers, and the existing OpenAPI 3.1.0 compatible subset.
2. **Catalogue model**: Normalize books, authors, publishers, categories, genres, formats/prices, stock, related titles, and home-section memberships. A book can have multiple authors, categories, genres, and priced formats. Category, publisher, and book IDs are UUIDs; category/publisher slugs and relationship keys are database-constrained. Format prices use `NUMERIC(10,2)` and an ISO currency code; the curated capstone examples use INR. Rating and copies-sold are optional curated display values, not computed aggregates.
3. **Filter and price semantics**: Apply format and inclusive price-range constraints to the same book-format row. If no format is selected, a book matches a price range when any of its formats is within it. Search results show the lowest listed format price as the starting price; details show all formats and their prices. A range with `minPrice > maxPrice` is a validation error. This gives the multiple-format edge case one deterministic interpretation.
4. **Search, sorting, and paging**: For the bounded seed dataset, use parameterized case-insensitive substring matching across title, author name, and publisher name; escape `LIKE` wildcard characters in user input and cap `q` at 100 characters. Do not add PostgreSQL full-text or trigram dependencies without measured need. Use `page` (zero-based, default 0), `size` (default 20, maximum 100), and a closed sort allowlist matching the spec: title ascending by default, or lowest format price ascending/descending. Append book ID as the unique tiebreaker for every order. Invalid sort/page/size/range values return the shared 400 Problem response.
5. **Persistence and curated data**: V3 adds schema only; V4 seeds the 20 approved categories and representative books, authors, publishers, formats/prices, stock, relationships, and all three home sections. The sample data must exercise filters, missing optional detail values, unavailable stock, multiple formats, price ties, and pagination. Do not add `data.sql`, an importer, or public write endpoints. Flyway migrations remain immutable once applied.
6. **Read performance and transaction boundary**: Use service-owned `@Transactional(readOnly = true)` operations and DTO/projection queries. Keep associations explicitly LAZY; do not collection-fetch-join a paged result. Use `EXISTS`-style relationship filtering or equivalent criteria so a book appears only once. Review `EXPLAIN` output on the search query with representative data; do not assert that every index is selected on a small table.
7. **Security and data exposure**: Keep the current deny-by-default filter chain and extend its explicit allowlist only for the catalogue GET routes. Keep all non-catalogue routes protected. Return an availability boolean, not exact stock quantity. Do not expose unpublished/internal fields or raw database errors. Preserve existing CORS, CSP, Problem Details, and correlation behavior. F-003 returns explicit empty page/list results and omits unconfigured optional values; F-009 owns the customer-facing empty and unavailable labels.
8. **Compatibility and future stock ownership**: V3/V4 are additive after V2 and must migrate from both an empty database and the existing V2 schema. Rollback means redeploying the prior application version; do not drop catalogue data or run Flyway clean. F-003 only reads stock. F-005 must define a module-safe inventory update contract rather than reaching into the catalog repository/entity.

## Implementation Sequence

1. Review the data model and feature contract; update canonical `api/openapi.yaml` first, including success/error schemas, limits, public security declarations, and Problem/correlation references.
2. Add V3 catalogue tables, constraints, and indexes, then V4 curated demonstration data. Verify migration from an empty PostgreSQL 18 database, from V2, no-op restart, and Hibernate schema validation.
3. Implement category/publisher/book/home read repositories and service use cases inside the catalog module. Add deterministic filter, price, sorting, and pagination behavior with DTO projections.
4. Implement generated API interfaces in `catalog.web`; map invalid query values to the existing shared 400 Problem response and missing book/detail resources to 404.
5. Extend the security GET allowlist and contract conformance/public-operation assertions. Verify anonymous reads and identical catalogue results for visitor/member contexts while preserving denial for all other paths.
6. Add focused tests for the acceptance scenarios: all 20 categories; publisher/category membership; text and filter matches; same-format price filtering; inclusive bounds; sort allowlist and ID tiebreaking; page boundaries; detail fields/availability; related books; curated home sections; and invalid/unknown requests.
7. Run focused and full backend verification, including PostgreSQL Testcontainers and architecture/contract guards. Inspect the search query plan on representative seed data and record its actual result without claiming a latency target.
8. Update the runbook only where observed user-facing commands or behavior change; record exact commands, outputs, failures, and checks not run in the feature tasks. Review contract/spec/plan drift before task generation and again at convergence.

## Open Risks (not blockers to this design)

- The original requirements source did not enumerate category names, and no authoritative external list was found. The user approved a project-defined taxonomy recorded in the [specification](./spec.md) and [data model](./data-model.md); use it for V4 without representing it as brief-derived.
- Ratings and copies-sold are static demonstration values. They must not be described as live review/order aggregates; future review/order features need separate ownership and reconciliation decisions.
- F-005 will need a reviewed cross-module stock reservation/update contract. F-003 intentionally does not implement that write path.
- No production search scale, latency objective, caching policy, or deployment topology has been approved.

## Complexity Tracking

No constitution violations are proposed. No new application module, external search service, importer, admin endpoint, or runtime dependency is introduced. V3/V4 are the minimum additive schema/data changes needed to provide the approved curated catalogue.
