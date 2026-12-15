# Implementation Plan

## Phase 1: Setup

- [x] T001 [P] Confirm the 20 user-approved project category names in `specs/003-catalogue-discovery/spec.md` match `specs/003-catalogue-discovery/data-model.md`; preserve the note that this taxonomy is project-defined, not verified from the original brief, and do not change names without approval.
- [x] T002 [P] Merge the six reviewed public GET operations and their schemas from `specs/003-catalogue-discovery/contracts/openapi.yaml` into `api/openapi.yaml`, preserving existing paths/components and shared Problem Details/correlation references; declare `security: []` on each new operation and add no write operations.

## Phase 2: Foundational (Blocking Prerequisites)

- [x] T003 [P] Add `backend/src/main/resources/db/migration/V3__catalogue.sql` with the complete normalized catalogue schema and indexes, preserving V1/V2. Enforce the data-model constraints verbatim: Book `title varchar(250), not null`, `description text, not null`, `language_code varchar(8), not null`, `publisher_id UUID, not null, FK to publisher.id`, `display_rating numeric(2,1), nullable, check 0–5`, `display_copies_sold bigint, nullable, check >= 0`, and `tentative_delivery_date date, nullable`; BookStock `available_quantity integer, not null, check >= 0`; Author `name varchar(160), not null` and `biography text, nullable`; Publisher `name varchar(160), not null` and `slug varchar(180), not null, unique`; Category `name varchar(100), not null`, `slug varchar(120), not null, unique`, and `display_order smallint, not null, unique`; Genre `name varchar(100), not null, unique`; BookFormat `format_code varchar(32), not null`, `price_amount numeric(10,2), not null, check >= 0`, `currency_code char(3), not null`, and unique `(book_id, format_code, currency_code)`. Also implement the composite primary/unique keys, foreign keys, `related_book` self-reference check, and home-section ordering constraints in `data-model.md`; add indexes for foreign keys/query paths without duplicating indexes supplied by primary/unique constraints.
- [x] T004 Add `backend/src/main/resources/db/migration/V4__catalogue_demo_data.sql` after T001 and T003. Seed exactly the 20 user-approved project categories listed in `spec.md` and `data-model.md`, plus representative authors/publishers/books, formats/prices, stock, related titles, and all three home sections; include records covering multiple formats/authors/categories, price ties, zero stock, optional values absent/present, search/filter matches, and pagination. Use curated values only, INR demo prices, and no startup seeding, `data.sql`, administrator authoring, or import path.
- [x] T005 [P] Map the V3 tables to module-internal JPA entities in `backend/src/main/java/com/bookworm/catalog/book/Book.java`, `BookFormat.java`, `BookStock.java`, `BookAuthor.java`, `BookCategory.java`, `BookGenre.java`, and `RelatedBook.java`; `author/Author.java`; `publisher/Publisher.java`; `category/Category.java` and `Genre.java`; and `home/HomeSection.java` and `HomeSectionBook.java`. Keep all associations LAZY, preserve composite/unique-key behavior, represent money with `BigDecimal`, and keep entities inside the catalog module.
- [x] T006 Add `backend/src/test/java/com/bookworm/catalog/CatalogueMigrationTest.java` using the existing PostgreSQL 18 Testcontainers test support. Verify migration from an empty database and from V2, seeded record invariants, a no-op second startup, and Hibernate `ddl-auto: validate`; do not use H2.
- [x] T007 [P] Generate server interfaces and DTOs from `api/openapi.yaml` by running `.\mvnw.cmd -B -ntp -o generate-sources` from `backend/`; confirm `com.bookworm.contract.api.CatalogueApi` and all six operation signatures are generated, inspect the generated price type for `BigDecimal` compatibility, and adjust the OpenAPI schema or generator mapping in `backend/pom.xml` if needed. Do not edit generated files.
- [x] T008 [P] Extend the exact GET allowlist in `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java` for `/api/v1/categories`, `/api/v1/publishers`, `/api/v1/books`, `/api/v1/books/{bookId}`, `/api/v1/books/{bookId}/related`, and `/api/v1/home`; keep all other routes protected and add no broad `/api/v1/**` or `/api/v1/books/**` public matcher. Update `backend/src/test/java/com/bookworm/platform/security/SecurityDenyByDefaultTest.java` to verify anonymous catalogue reads and continued denial of unlisted routes.
- [x] T009 [P] Update `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` to include the six catalogue GET operations in the exact public-operation allowlist, verify anonymous reachability, identical public content for anonymous/member contexts when catalogue state is unchanged, and shared response conformance, and substitute valid UUIDs for `{bookId}` in generated test paths.

**Checkpoint**: The schema and curated seed data migrate cleanly; generated contracts, public security boundaries, and conformance guards are ready before story implementation.

## Phase 3: User Story 1 - Browse by category (Priority: P1)

**Goal**: Visitors and members can see all 20 categories and receive only books belonging to a selected category.

**Independent Test**: `CatalogueCategoryIntegrationTest` verifies the 20 categories in stable order, category-filter membership, empty-category results, and identical visitor/member results for the same catalogue state.

- [x] T010 [US1] Add `backend/src/test/java/com/bookworm/catalog/CatalogueCategoryIntegrationTest.java` with the independent-test scenarios above, using seeded PostgreSQL data and anonymous/member requests; run it and confirm the missing category endpoints fail before implementation.
  _Requirements: 1_
- [x] T011 [P] [US1] Implement ordered category lookup in `backend/src/main/java/com/bookworm/catalog/category/CategoryRepository.java`, using the seeded `display_order` and returning category DTO data rather than entities across the web boundary.
  _Requirements: 1_
- [x] T012 [P] [US1] Implement read-only category listing in `backend/src/main/java/com/bookworm/catalog/category/CategoryReadService.java` with `@Transactional(readOnly = true)` and the existing repository patterns.
  _Requirements: 1_
- [x] T013 [P] [US1] Implement category-filtered book projections in `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java`; use an `EXISTS`-style category predicate so each matching book appears once, including when it belongs to multiple categories.
  _Requirements: 1_
- [x] T014 [P] [US1] Implement the initial category browse use case in `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java`, returning the generated page/summary DTOs with zero-based page default 0, size default 20, and title-ascending default order with book UUID as a stable tiebreaker.
  _Requirements: 1_
- [x] T015 [US1] Implement `listCategories()` and the category-filtered `searchBooks()` methods in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, delegating to the category and book read services and preserving shared error/correlation behavior.
  _Requirements: 1_

**Checkpoint**: Category list and category-filter journeys pass independently for visitors and signed-in members.

## Phase 4: User Story 2 - Search and refine the catalogue (Priority: P1)

**Goal**: Visitors can search title/author/publisher and filter by language, format, and price; ordering and pagination are bounded and deterministic.

**Independent Test**: `CatalogueSearchIntegrationTest` verifies every supplied criterion, inclusive price bounds, same-format-row semantics, wildcard escaping, allowed sorts, adjacent page stability, empty results, and shared 400 errors for invalid inputs.

- [x] T016 [US2] Add `backend/src/test/java/com/bookworm/catalog/CatalogueSearchIntegrationTest.java` for case-insensitive title/author/publisher search; language, format, and price filters; same-format-row matching; inclusive bounds; escaped `%`/`_`; title/price sort directions; UUID tiebreaking; page boundaries; no-match results; and invalid query/page/size/sort/range errors. Run it and confirm the unimplemented cases fail.
  _Requirements: 2_
- [x] T017 [US2] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java` with parameterized title/author/publisher matching and language/format/price predicates; escape LIKE metacharacters, evaluate format and price on the same row, use `EXISTS` for relationships, and avoid collection fetch joins on pageable queries.
  _Requirements: 2_
- [x] T018 [US2] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java` to validate `q` at 100 characters maximum, zero-based `page >= 0`, `size` from 1 through 100 (default 20), the closed title/price sort allowlist, non-negative inclusive price bounds, and `minPrice <= maxPrice`; compute list `startingPrice` as the minimum format price and append book UUID to every sort.
  _Requirements: 2_
- [x] T019 [US2] Extend `searchBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java` to map generated query parameters to the service, return empty pages for no matches, and translate invalid input through the existing shared 400 Problem response without exposing SQL or internal details.
  _Requirements: 2_

**Checkpoint**: All search/filter/sort/page acceptance scenarios pass against the curated PostgreSQL dataset.

## Phase 5: User Story 3 - View a book and related titles (Priority: P1)

**Goal**: A visitor can read complete curated book details, see stock availability and tentative date, and navigate related titles.

**Independent Test**: `CatalogueBookDetailIntegrationTest` verifies required fields, optional-data behavior, no exact stock exposure, estimate semantics, unknown/malformed IDs, and related-title order/empty behavior.

- [x] T020 [US3] Add `backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java` for anonymous detail and related reads, required bibliographic/format/genre/publisher fields, optional biography/rating/copies-sold/date values, catalogue-supplied delivery date without an address, zero-stock availability, absence of exact quantity, malformed UUID 400, unknown book 404, related ordering/source exclusion, and empty related lists. Run it and confirm missing behavior fails.
  _Requirements: 3_
- [x] T021 [P] [US3] Implement a DTO/projection detail query in `backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java` that loads book, author, publisher, genre, format/price, stock availability, curated rating/sales, and tentative date without returning JPA entities or causing lazy serialization.
  _Requirements: 3_
- [x] T022 [P] [US3] Implement `backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java` as a read-only use case; map malformed/unknown identifiers to existing 400/404 handling, expose `available_quantity > 0` only as a boolean, and omit unconfigured optional fields without inventing values.
  _Requirements: 3_
- [x] T023 [P] [US3] Implement ordered related-title lookup in `backend/src/main/java/com/bookworm/catalog/book/RelatedBookRepository.java`, excluding the source book and selecting only public summary fields.
  _Requirements: 3_
- [x] T024 [P] [US3] Implement `backend/src/main/java/com/bookworm/catalog/book/RelatedBookService.java` as a read-only use case that returns an empty list for a known book with no relationships and the shared 404 for an unknown source book.
  _Requirements: 3_
- [x] T025 [US3] Implement `getBook()` and `listRelatedBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, using the detail/related services and the existing shared Problem Details and correlation behavior. Keep the F-009 consumer responsible for visibly labelling omitted optional information as unavailable.
  _Requirements: 3_

**Checkpoint**: Detail and related-title API journeys pass without exposing internal stock or persistence data.

## Phase 6: User Story 4 - Browse by publisher (Priority: P2)

**Goal**: Visitors can browse publishers and receive only books associated with the selected publisher, including a clear empty result when no books match.

**Independent Test**: `CataloguePublisherIntegrationTest` verifies publisher listing, publisher-filter membership, empty publisher results, and anonymous access.

- [x] T026 [US4] Add `backend/src/test/java/com/bookworm/catalog/CataloguePublisherIntegrationTest.java` for curated publisher listing, publisher-filter membership, a publisher with no books, and anonymous access; run it and confirm the missing publisher behavior fails.
  _Requirements: 4_
- [x] T027 [P] [US4] Implement ordered publisher lookup in `backend/src/main/java/com/bookworm/catalog/publisher/PublisherRepository.java`, returning only public publisher fields.
  _Requirements: 4_
- [x] T028 [P] [US4] Implement `backend/src/main/java/com/bookworm/catalog/publisher/PublisherReadService.java` as a read-only publisher-list use case.
  _Requirements: 4_
- [x] T029 [P] [US4] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java` with a publisher-ID predicate that combines with category/search filters without duplicating books.
  _Requirements: 4_
- [x] T030 [P] [US4] Extend `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java` to apply the optional publisher ID while preserving all active criteria and returning an empty page for a publisher with no matching books.
  _Requirements: 4_
- [x] T031 [US4] Implement `listPublishers()` and wire `publisherId` through `searchBooks()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`; use the publisher service and existing 400/empty-result semantics.
  _Requirements: 4_

**Checkpoint**: Publisher browse and publisher-filter journeys pass anonymously.

## Phase 7: User Story 5 - Discover featured home sections (Priority: P2)

**Goal**: Visitors and members see the same curated, non-personalized “Recommended for You,” “Bestsellers this Month,” and “New Launches” sections.

**Independent Test**: `CatalogueHomeIntegrationTest` verifies configured section names/order/content, omission of empty sections, visitor/member equality, and curated rather than live order/review values.

- [x] T032 [US5] Add `backend/src/test/java/com/bookworm/catalog/CatalogueHomeIntegrationTest.java` for all three curated sections, stable section/book ordering, omitted empty sections, identical anonymous/member responses, and static curated values; run it and confirm missing behavior fails.
  _Requirements: 5_
- [x] T033 [P] [US5] Implement ordered home-section and membership queries in `backend/src/main/java/com/bookworm/catalog/home/HomeSectionRepository.java`, selecting public book summaries without order-history or review aggregation.
  _Requirements: 5_
- [x] T034 [US5] Implement `backend/src/main/java/com/bookworm/catalog/home/CatalogueHomeService.java` as a read-only use case that returns only sections with eligible books and preserves curated ordering.
  _Requirements: 5_
- [x] T035 [US5] Implement `getCatalogueHome()` in `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`, mapping curated sections to generated DTOs and preserving public, read-only behavior.
  _Requirements: 5_

**Checkpoint**: Home sections remain the same for visitors and members when catalogue data is unchanged.

## Phase 8: Polish & Cross-Cutting Concerns

- [x] T036 Review `EXPLAIN` output for the implemented search query against the V4 seed and record the actual plan in `specs/003-catalogue-discovery/tasks.md`; do not claim a latency target or require an index scan on the small dataset.
- [x] T037 Run `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`, resolve F-003 regressions, and record the exact command, actual test counts, failures/errors/skips, and any checks not run in `specs/003-catalogue-discovery/tasks.md`.
- [x] T038 After application code changes, run the installed local `graphify update .` from the repository root and record whether the graph refresh completed; do not enable external LLM extraction or cloud publishing.
- [x] T039 Compare `specs/003-catalogue-discovery/spec.md`, `plan.md`, `data-model.md`, `contracts/openapi.yaml`, and `quickstart.md` with the implementation; complete the verification table below with test assertions, actual results, and evidence, and update `docs/runbook.md` only if observed user-facing commands or behavior changed.
