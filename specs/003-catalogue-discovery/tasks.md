# Tasks: Catalogue & Discovery (F-003)

**Input**: Approved design documents in `specs/003-catalogue-discovery/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/openapi.yaml`, and `quickstart.md`

**Tests**: Tests are required by the specification's independent-test criteria and acceptance scenarios. Write the story tests before their implementations and verify they fail for the missing behavior.

**Organization**: Tasks are grouped by user story. F-003 adds the catalogue API and backend behavior only; the React UI remains F-009.

## Phase 1: Setup

**Purpose**: Freeze the approved category taxonomy and canonical API surface before implementation.

- [X] T001 [P] Confirm the 20 user-approved project category names in `specs/003-catalogue-discovery/spec.md` match `specs/003-catalogue-discovery/data-model.md`; preserve the note that this taxonomy is project-defined, not verified from the original brief, and do not change names without approval.
- [X] T002 [P] Merge the six reviewed public GET operations and their schemas from `specs/003-catalogue-discovery/contracts/openapi.yaml` into `api/openapi.yaml`, preserving existing paths/components and shared Problem Details/correlation references; declare `security: []` on each new operation and add no write operations.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish the catalogue schema, seed, generated API, module mappings, and public-route safeguards used by every story.

- [X] T003 [P] Add `backend/src/main/resources/db/migration/V3__catalogue.sql` with the complete normalized catalogue schema and indexes, preserving V1/V2. Enforce the data-model constraints verbatim: Book `title varchar(250), not null`, `description text, not null`, `language_code varchar(8), not null`, `publisher_id UUID, not null, FK to publisher.id`, `display_rating numeric(2,1), nullable, check 0–5`, `display_copies_sold bigint, nullable, check >= 0`, and `tentative_delivery_date date, nullable`; BookStock `available_quantity integer, not null, check >= 0`; Author `name varchar(160), not null` and `biography text, nullable`; Publisher `name varchar(160), not null` and `slug varchar(180), not null, unique`; Category `name varchar(100), not null`, `slug varchar(120), not null, unique`, and `display_order smallint, not null, unique`; Genre `name varchar(100), not null, unique`; BookFormat `format_code varchar(32), not null`, `price_amount numeric(10,2), not null, check >= 0`, `currency_code char(3), not null`, and unique `(book_id, format_code, currency_code)`. Also implement the composite primary/unique keys, foreign keys, `related_book` self-reference check, and home-section ordering constraints in `data-model.md`; add indexes for foreign keys/query paths without duplicating indexes supplied by primary/unique constraints.
- [X] T004 Add `backend/src/main/resources/db/migration/V4__catalogue_demo_data.sql` after T001 and T003. Seed exactly the 20 user-approved project categories listed in `spec.md` and `data-model.md`, plus representative authors/publishers/books, formats/prices, stock, related titles, and all three home sections; include records covering multiple formats/authors/categories, price ties, zero stock, optional values absent/present, search/filter matches, and pagination. Use curated values only, INR demo prices, and no startup seeding, `data.sql`, administrator authoring, or import path.
- [X] T005 [P] Map the V3 tables to module-internal JPA entities in `backend/src/main/java/com/bookworm/catalog/book/Book.java`, `BookFormat.java`, `BookStock.java`, `BookAuthor.java`, `BookCategory.java`, `BookGenre.java`, and `RelatedBook.java`; `author/Author.java`; `publisher/Publisher.java`; `category/Category.java` and `Genre.java`; and `home/HomeSection.java` and `HomeSectionBook.java`. Keep all associations LAZY, preserve composite/unique-key behavior, represent money with `BigDecimal`, and keep entities inside the catalog module.
- [X] T006 Add `backend/src/test/java/com/bookworm/catalog/CatalogueMigrationTest.java` using the existing PostgreSQL 18 Testcontainers test support. Verify migration from an empty database and from V2, seeded record invariants, a no-op second startup, and Hibernate `ddl-auto: validate`; do not use H2.
- [X] T007 [P] Generate server interfaces and DTOs from `api/openapi.yaml` by running `.\mvnw.cmd -B -ntp -o generate-sources` from `backend/`; confirm `com.bookworm.contract.api.CatalogueApi` and all six operation signatures are generated, inspect the generated price type for `BigDecimal` compatibility, and adjust the OpenAPI schema or generator mapping in `backend/pom.xml` if needed. Do not edit generated files.
- [X] T008 [P] Extend the exact GET allowlist in `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java` for `/api/v1/categories`, `/api/v1/publishers`, `/api/v1/books`, `/api/v1/books/{bookId}`, `/api/v1/books/{bookId}/related`, and `/api/v1/home`; keep all other routes protected and add no broad `/api/v1/**` or `/api/v1/books/**` public matcher. Update `backend/src/test/java/com/bookworm/platform/security/SecurityDenyByDefaultTest.java` to verify anonymous catalogue reads and continued denial of unlisted routes.
- [X] T009 [P] Update `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` to include the six catalogue GET operations in the exact public-operation allowlist, verify anonymous reachability, identical public content for anonymous/member contexts when catalogue state is unchanged, and shared response conformance, and substitute valid UUIDs for `{bookId}` in generated test paths.

T009's public-operation allowlist, anonymous reachability, visitor/member parity, UUID paths, and shared response/handler conformance pass in `ContractConformanceTest` after all catalogue handlers were implemented.

**Checkpoint**: The schema and curated seed data migrate cleanly; generated contracts, public security boundaries, and conformance guards are ready before story implementation.

---

## Phase 3: User Story 1 - Browse by category (Priority: P1)

**Goal**: Visitors and members can see all 20 categories and receive only books belonging to a selected category.

**Independent Test**: `CatalogueCategoryIntegrationTest` verifies the 20 categories in stable order, category-filter membership, empty-category results, and identical visitor/member results for the same catalogue state.

- [X] T010 [US1] Add `backend/src/test/java/com/bookworm/catalog/CatalogueCategoryIntegrationTest.java` with the independent-test scenarios above, using seeded PostgreSQL data and anonymous/member requests; run it and confirm the missing category endpoints fail before implementation.
- [X] T011 [P] [US1] Implement ordered category lookup in `backend/src/main/java/com/bookworm/catalog/category/CategoryRepository.java`, using the seeded `display_order` and returning category DTO data rather than entities across the web boundary.
- [X] T012 [P] [US1] Implement read-only category listing in `backend/src/main/java/com/bookworm/catalog/category/CategoryReadService.java` with `@Transactional(readOnly = true)` and the existing repository patterns.
- [X] T013 [P] [US1] Implement category-filtered book projections in `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java`; use an `EXISTS`-style category predicate so each matching book appears once, including when it belongs to multiple categories.
- [X] T014 [P] [US1] Implement the initial category browse use case in `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java`, returning the generated page/summary DTOs with zero-based page default 0, size default 20, and title-ascending default order with book UUID as a stable tiebreaker.
- [X] T015 [US1] Implement `listCategories()` and the category-filtered `searchBooks()` methods in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, delegating to the category and book read services and preserving shared error/correlation behavior.

**Checkpoint**: Category list and category-filter journeys pass independently for visitors and signed-in members.

---

## Phase 4: User Story 2 - Search and refine the catalogue (Priority: P1)

**Goal**: Visitors can search title/author/publisher and filter by language, format, and price; ordering and pagination are bounded and deterministic.

**Independent Test**: `CatalogueSearchIntegrationTest` verifies every supplied criterion, inclusive price bounds, same-format-row semantics, wildcard escaping, allowed sorts, adjacent page stability, empty results, and shared 400 errors for invalid inputs.

- [X] T016 [US2] Add `backend/src/test/java/com/bookworm/catalog/CatalogueSearchIntegrationTest.java` for case-insensitive title/author/publisher search; language, format, and price filters; same-format-row matching; inclusive bounds; escaped `%`/`_`; title/price sort directions; UUID tiebreaking; page boundaries; no-match results; and invalid query/page/size/sort/range errors. Run it and confirm the unimplemented cases fail.
- [X] T017 [US2] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java` with parameterized title/author/publisher matching and language/format/price predicates; escape LIKE metacharacters, evaluate format and price on the same row, use `EXISTS` for relationships, and avoid collection fetch joins on pageable queries.
- [X] T018 [US2] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java` to validate `q` at 100 characters maximum, zero-based `page >= 0`, `size` from 1 through 100 (default 20), the closed title/price sort allowlist, non-negative inclusive price bounds, and `minPrice <= maxPrice`; compute list `startingPrice` as the minimum format price and append book UUID to every sort.
- [X] T019 [US2] Extend `searchBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java` to map generated query parameters to the service, return empty pages for no matches, and translate invalid input through the existing shared 400 Problem response without exposing SQL or internal details.

**Checkpoint**: All search/filter/sort/page acceptance scenarios pass against the curated PostgreSQL dataset.

---

## Phase 5: User Story 3 - View a book and related titles (Priority: P1)

**Goal**: A visitor can read complete curated book details, see stock availability and tentative date, and navigate related titles.

**Independent Test**: `CatalogueBookDetailIntegrationTest` verifies required fields, optional-data behavior, no exact stock exposure, estimate semantics, unknown/malformed IDs, and related-title order/empty behavior.

- [X] T020 [US3] Add `backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java` for anonymous detail and related reads, required bibliographic/format/genre/publisher fields, optional biography/rating/copies-sold/date values, catalogue-supplied delivery date without an address, zero-stock availability, absence of exact quantity, malformed UUID 400, unknown book 404, related ordering/source exclusion, and empty related lists. Run it and confirm missing behavior fails.
- [X] T021 [P] [US3] Implement a DTO/projection detail query in `backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java` that loads book, author, publisher, genre, format/price, stock availability, curated rating/sales, and tentative date without returning JPA entities or causing lazy serialization.
- [X] T022 [P] [US3] Implement `backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java` as a read-only use case; map malformed/unknown identifiers to existing 400/404 handling, expose `available_quantity > 0` only as a boolean, and omit unconfigured optional fields without inventing values.
- [X] T023 [P] [US3] Implement ordered related-title lookup in `backend/src/main/java/com/bookworm/catalog/book/RelatedBookRepository.java`, excluding the source book and selecting only public summary fields.
- [X] T024 [P] [US3] Implement `backend/src/main/java/com/bookworm/catalog/book/RelatedBookService.java` as a read-only use case that returns an empty list for a known book with no relationships and the shared 404 for an unknown source book.
- [X] T025 [US3] Implement `getBook()` and `listRelatedBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, using the detail/related services and the existing shared Problem Details and correlation behavior. Keep the F-009 consumer responsible for visibly labelling omitted optional information as unavailable.

**Checkpoint**: Detail and related-title API journeys pass without exposing internal stock or persistence data.

---

## Phase 6: User Story 4 - Browse by publisher (Priority: P2)

**Goal**: Visitors can browse publishers and receive only books associated with the selected publisher, including a clear empty result when no books match.

**Independent Test**: `CataloguePublisherIntegrationTest` verifies publisher listing, publisher-filter membership, empty publisher results, and anonymous access.

- [X] T026 [US4] Add `backend/src/test/java/com/bookworm/catalog/CataloguePublisherIntegrationTest.java` for curated publisher listing, publisher-filter membership, a publisher with no books, and anonymous access; run it and confirm the missing publisher behavior fails.
- [X] T027 [P] [US4] Implement ordered publisher lookup in `backend/src/main/java/com/bookworm/catalog/publisher/PublisherRepository.java`, returning only public publisher fields.
- [X] T028 [P] [US4] Implement `backend/src/main/java/com/bookworm/catalog/publisher/PublisherReadService.java` as a read-only publisher-list use case.
- [X] T029 [P] [US4] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java` with a publisher-ID predicate that combines with category/search filters without duplicating books.
- [X] T030 [P] [US4] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java` to apply the optional publisher ID while preserving all active criteria and returning an empty page for a publisher with no matching books.
- [X] T031 [US4] Implement `listPublishers()` and wire `publisherId` through `searchBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`; use the publisher service and existing 400/empty-result semantics.

**Checkpoint**: Publisher browse and publisher-filter journeys pass anonymously.

---

## Phase 7: User Story 5 - Discover featured home sections (Priority: P2)

**Goal**: Visitors and members see the same curated, non-personalized “Recommended for You,” “Bestsellers this Month,” and “New Launches” sections.

**Independent Test**: `CatalogueHomeIntegrationTest` verifies configured section names/order/content, omission of empty sections, visitor/member equality, and curated rather than live order/review values.

- [X] T032 [US5] Add `backend/src/test/java/com/bookworm/catalog/CatalogueHomeIntegrationTest.java` for all three curated sections, stable section/book ordering, omitted empty sections, identical anonymous/member responses, and static curated values; run it and confirm missing behavior fails.
- [X] T033 [P] [US5] Implement ordered home-section and membership queries in `backend/src/main/java/com/bookworm/catalog/home/HomeSectionRepository.java`, selecting public book summaries without order-history or review aggregation.
- [X] T034 [US5] Implement `backend/src/main/java/com/bookworm/catalog/home/CatalogueHomeService.java` as a read-only use case that returns only sections with eligible books and preserves curated ordering.
- [X] T035 [US5] Implement `getCatalogueHome()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, mapping curated sections to generated DTOs and preserving public, read-only behavior.

**Checkpoint**: Home sections remain the same for visitors and members when catalogue data is unchanged.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Verify the integrated feature, retain evidence, and reconcile implementation with approved artifacts.

- [X] T036 Review `EXPLAIN` output for the implemented search query against the V4 seed and record the actual plan in `specs/003-catalogue-discovery/tasks.md`; do not claim a latency target or require an index scan on the small dataset.
- [X] T037 Run `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`, resolve F-003 regressions, and record the exact command, actual test counts, failures/errors/skips, and any checks not run in `specs/003-catalogue-discovery/tasks.md`.
- [X] T038 After application code changes, run the installed local `graphify update .` from the repository root and record whether the graph refresh completed; do not enable external LLM extraction or cloud publishing.
- [X] T039 Compare `specs/003-catalogue-discovery/spec.md`, `plan.md`, `data-model.md`, `contracts/openapi.yaml`, and `quickstart.md` with the implementation; complete the verification table below with test assertions, actual results, and evidence, and update `docs/runbook.md` only if observed user-facing commands or behavior changed.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: T001 and T002 are independent and can run in parallel.
- **Foundational (Phase 2)**: All user-story work waits for T003–T009. T004 waits for T001 and T003; T005 waits for T003; T006 waits for T004 and T005; T007–T009 wait for T002.
- **User stories (Phases 3–7)**: Each story requires the foundation. US2 extends the US1 search service/controller; US4 extends the shared search service/controller; controller integration tasks are sequential because they modify `CatalogueController.java`. US3 and US5 read services can be developed independently of search behavior, but their controller methods must be integrated after earlier controller changes.
- **Polish (Phase 8)**: T036–T039 wait for all desired stories and integrated tests.

### User-story dependencies

- **US1 (P1)**: After T003–T009; no dependency on another story.
- **US2 (P1)**: After US1 because it extends the category-backed `BookSearchService` and `CatalogueController`.
- **US3 (P1)**: Its detail and related repositories/services depend only on the foundation; T025 follows US2's controller integration to avoid overlapping edits.
- **US4 (P2)**: After US2 because publisher filtering extends the shared search service/controller.
- **US5 (P2)**: Its home repository/service depends only on the foundation; T035 follows prior controller integrations.

### Parallel execution examples

- **Setup**: T001 (category-list confirmation) and T002 (canonical API contract) may run together; they touch separate artifacts.
- **US1**: After T010, T011 (category repository) and T013 (book-category query) may run together; once both finish, T012 and T014 may run together after their respective repositories.
- **US2**: No safe parallel implementation tasks in this phase; repository, service, and shared controller changes are sequential.
- **US3**: After T020, T021 (detail query) and T023 (related query) may run together; T022 and T024 can then proceed independently before T025 integrates both.
- **US4**: After T026, T027 (publisher list query) and T029 (publisher filter query) may run together; T028 and T030 follow their respective repositories before T031 integrates the controller.
- **US5**: Repository, service, and controller tasks are sequential; do not split simultaneous edits to the same files.

## Parallel Example: User Story 1

```text
After T010:
Task: T011 - implement CategoryRepository.java
Task: T013 - implement the category predicate in BookSearchRepository.java

Then, in parallel:
Task: T012 - implement CategoryReadService.java after T011
Task: T014 - implement the initial BookSearchService.java after T013

Finally:
Task: T015 - integrate both operations in CatalogueController.java
```

## Implementation Strategy

### MVP first

Deliver US1 as the first working increment: complete the shared foundation, then category listing and category-filtered browsing. Verify visitor/member parity and category membership before proceeding to search refinements.

### Incremental delivery

1. Complete setup and foundation; seed only the 20 user-approved project categories recorded in the spec and data model, without representing them as brief-derived.
2. Deliver US1 and verify it independently.
3. Add US2 search/filter/sort/paging, then US3 details/related titles.
4. Add US4 publisher browsing and US5 curated home sections.
5. Run the cross-cutting database, security, contract, architecture, and query-plan checks; record actual evidence before convergence.

## Verification Table

Implementation and automated backend verification are complete. All acceptance criteria below were checked against the feature tests and full backend suite; no live-server/manual UI test was run because F-003 is backend/API-only and the UI belongs to F-009.

| Acceptance criterion | Tasks | Test assertion / procedure | Actual result / evidence |
|---|---|---|---|
| FR-001 / SC-001 | T001, T004, T010–T015 | `CatalogueMigrationTest` validates the 20 seeded names/order; `CatalogueCategoryIntegrationTest` checks category list and membership. | Passed: category suite 3 tests; migration suite 2 tests. |
| FR-002 | T010–T015, T026–T031 | Category and publisher membership, empty-category/publisher results. | Passed: category suite 3 tests and publisher suite 2 tests. |
| FR-003 | T016–T019 | Case-insensitive title/author/publisher, language, format, and price filters. | Passed: `CatalogueSearchIntegrationTest`, 5 tests. |
| FR-004 / SC-002 | T016–T019 | Inclusive bounds; same-format matching; title/price order; UUID tiebreak; stable adjacent pages. | Passed: `CatalogueSearchIntegrationTest`, 5 tests, including no duplicate/omitted page items and invalid-bound checks. |
| FR-005 / SC-003 | T020–T022 | Required detail fields; optional values omitted rather than fabricated. F-009 display labeling is outside F-003 scope. | Passed: `CatalogueBookDetailIntegrationTest`, 4 tests. |
| FR-006 | T020–T022 | Zero-stock availability is false; exact quantity is absent. | Passed: `CatalogueBookDetailIntegrationTest`, 4 tests. |
| FR-007 | T001, T004, T020–T022 | Curated tentative date is returned without address-based calculation; absent date is omitted. F-009 labels absence unavailable. | Passed: `CatalogueBookDetailIntegrationTest`, 4 tests; date is curated in V4. |
| FR-008 | T020, T023–T025 | Related ordering, source exclusion, known-empty list, unknown-source 404. | Passed: `CatalogueBookDetailIntegrationTest`, 4 tests. |
| FR-009 / SC-004 | T032–T035 | Three curated sections, stable order, empty omission, visitor/member parity. | Passed: `CatalogueHomeIntegrationTest`, 2 tests. |
| FR-010 | T004, T020–T022, T032–T035 | Curated rating/sales/home membership; no review/order aggregation. | Passed: migration/detail/home tests; repository queries read curated catalogue tables only. |
| FR-011 | T008–T009 and all story integration tests | Anonymous reads and visitor/member content parity; other routes remain protected. | Passed: `SecurityDenyByDefaultTest` (20 tests), `ContractConformanceTest` (7 tests), and category/home parity scenarios. |
| FR-012 | T001, T004, T006 | V4 curated dataset and no authoring/import/startup seeding. | Passed: `CatalogueMigrationTest` (2 tests) verifies categories, books, publishers, authors, INR formats, stock, empty publisher, and nullable-value cases. |
| FR-013 | T010, T016, T020, T026 | Explicit empty page/list; malformed UUID 400; unknown book 404. | Passed: category, search, publisher, and detail integration suites. |
| FR-014 | T002, T008–T009, T037 | Six catalogue GET operations; no catalogue write/admin/cart/checkout/review operations. | Passed: contract validity, exact public-operation allowlists, and full `clean verify`; catalogue contract has only the six read operations. |
| SC-005 | T002, T008–T009 | All six catalogue GET routes are anonymous; book-specific paths use valid UUIDs. | Passed: `ContractConformanceTest` (7 tests), `ContractConformanceSliceTest` (9 tests), and `SecurityDenyByDefaultTest` (20 tests). |
| Search plan review (plan acceptance) | T036 | PostgreSQL `EXPLAIN (ANALYZE, BUFFERS)` for representative seeded text + EBOOK price-filter query; no latency/index-use threshold. | Passed. Planner used `idx_book_format_search` for price bounds and primary-key lookups for matching books/formats/stock; publisher and author used sequential scans on the small seed. Actual: 1 result, 37 shared buffer hits, planning 1.697 ms, execution 0.340 ms. |

### Verification commands and results

- `.\mvnw.cmd -B -ntp -o clean verify` (from `backend/`): **passed**, 348 tests, 0 failures, 0 errors, 0 skipped.
- `.\mvnw.cmd -B -ntp -o clean '-Dtest=ContractConformanceSliceTest,StartupFailureTest,ContainerLevelErrorTest,FailedMigrationTest' test` (from `backend/`): **passed**, 23 tests, 0 failures, 0 errors, 0 skipped. The clean was required after renaming the test-only Flyway fixture so stale compiled resources could not shadow the new version.
- `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueQueryPlanProbeTest' test` (from `backend/`): **passed**, 1 test, 0 failures, 0 errors, 0 skipped. The temporary Testcontainers probe captured the seeded query plan and was removed afterward.
- `graphify update .` (from repository root): **completed**, 81/81 supported code files extracted; graph rebuilt to 2,694 nodes and 6,941 edges. Graphify reported that SQL AST extraction was skipped because `tree_sitter_sql` is not installed and that saved community labels are stale; neither prevented the local code graph refresh.
- Live-server/manual UI scenarios were not run. F-003 is API-only; F-009 owns the UI.
