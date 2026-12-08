---
description: "Implementation tasks for F-008 Personalisation & Engagement"
---

# Tasks: Personalisation & Engagement (F-008)

**Input**: Approved design documents in `specs/008-personalisation-engagement/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/engagement.yaml](./contracts/engagement.yaml), [quickstart.md](./quickstart.md)

**Tests**: User stories include Independent Test criteria and the constitution requires acceptance criteria to map to verification evidence. Add focused tests before implementation and verify they fail for the missing behavior.

**Organization**: Tasks are grouped by user story; each story has a separate acceptance test and can be validated independently after the shared foundation.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Tasks can run in parallel because they use different files and have no incomplete-task dependency.
- **[Story]**: User story this task supports.
- All tasks identify the exact repository file path(s).

## Path Conventions

- Backend source and tests are under `backend/src/main/` and `backend/src/test/`.
- The runtime OpenAPI contract is `api/openapi.yaml`.
- The feature design excerpt remains at `specs/008-personalisation-engagement/contracts/engagement.yaml`.

## Phase 1: Setup

The Java/Spring backend, Maven Wrapper, OpenAPI Generator, Flyway, and PostgreSQL Testcontainers are already configured. No project initialization or new dependency task is required.

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish the additive schema, closed module boundary, shared access/purchase APIs, and generated API contract required by all user stories.

- [X] T001 [P] Add fresh-install-through-V10 and V9-upgrade migration assertions in `backend/src/test/java/com/bookworm/persistence/PersonalisationMigrationTest.java`; verify Hibernate schema validation and that V1–V9 remain unchanged. Update latest-history expectations and the non-Flyway table count in `backend/src/test/java/com/bookworm/persistence/MigrationFromEmptyTest.java`, `backend/src/test/java/com/bookworm/persistence/OrdersMigrationTest.java`, `backend/src/test/java/com/bookworm/persistence/MemberAccessMigrationTest.java`, `backend/src/test/java/com/bookworm/persistence/CancelReturnShippingMigrationTest.java`, `backend/src/test/java/com/bookworm/payment/PaymentMigrationTest.java`, `backend/src/test/java/com/bookworm/catalog/CatalogueMigrationTest.java`, and `backend/src/test/java/com/bookworm/cart/CartMigrationTest.java`. Verified with `.\mvnw.cmd -B -ntp -o '-Dtest=MigrationFromEmptyTest,PersonalisationMigrationTest,OrdersMigrationTest,MemberAccessMigrationTest,CancelReturnShippingMigrationTest,PaymentMigrationTest,CatalogueMigrationTest,CartMigrationTest' test` (14 tests passed).
- [X] T002 Create `backend/src/main/resources/db/migration/V10__personalisation_engagement.sql` with Book `access_policy VARCHAR(24) NOT NULL` values `PUBLIC`/`ENTITLEMENT_ONLY` defaulting to `PUBLIC`; grant `member_id UUID NOT NULL` and `book_id UUID NOT NULL` foreign keys, required `valid_from TIMESTAMPTZ`, nullable `expires_at TIMESTAMPTZ`, unique `(member_id, book_id)`, and reverse `book_id` index; Review UUID primary key, non-null member/book foreign keys, required `rating SMALLINT` check `1 <= rating AND rating <= 5`, nullable `review_text VARCHAR(100)`, server-managed `created_at TIMESTAMPTZ NOT NULL`, unique `(member_id, book_id)`, and index `(book_id, created_at DESC, id)`; WishlistEntry non-null member/book foreign keys, server-managed `created_at TIMESTAMPTZ NOT NULL`, primary key `(member_id, book_id)`, reverse `book_id` index, and `(member_id, created_at, book_id)` index; FollowedWriter non-null member/author foreign keys, server-managed `created_at TIMESTAMPTZ NOT NULL`, primary key `(member_id, author_id)`, reverse `author_id` index, and `(member_id, created_at, author_id)` index. No time-dependent CHECK is used; runtime grant evaluation belongs to T005.
- [X] T003 [P] Extend `backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java` to register `engagement` as a closed business module and assert only the approved `catalog::engagement`, `order::engagement`, `platform`, and `contract` dependencies are accessible. Verified with `.\mvnw.cmd -B -ntp -o -Dtest=ModuleBoundaryTest test` (7 tests passed after implementation; confirmed expected failure before module descriptors existed).
- [X] T004 Add module descriptors for the closed module and named interfaces in `backend/src/main/java/com/bookworm/engagement/package-info.java`, `backend/src/main/java/com/bookworm/catalog/engagement/package-info.java`, and `backend/src/main/java/com/bookworm/order/engagement/package-info.java`. Verified with `.\mvnw.cmd -B -ntp -o -Dtest=ModuleBoundaryTest test` (7 tests passed).
- [X] T005 Implement Catalog-owned access policy and grant lookup in `backend/src/main/java/com/bookworm/catalog/access/BookAccessPolicy.java`, `backend/src/main/java/com/bookworm/catalog/access/MemberBookAccessGrant.java`, `backend/src/main/java/com/bookworm/catalog/access/MemberBookAccessGrantRepository.java`, `backend/src/main/java/com/bookworm/catalog/access/BookAccessService.java`, and the shared SQL predicate in `backend/src/main/java/com/bookworm/catalog/access/BookAccessSql.java`; map the policy on `backend/src/main/java/com/bookworm/catalog/book/Book.java`, evaluate grant windows using the injected `Clock`, and verify grant-window boundary semantics in `backend/src/test/java/com/bookworm/catalog/MemberBookAccessGrantTest.java`. Never accept policy, grant, role, or owner values from a client. Verified with `.\mvnw.cmd -B -ntp -o '-Dtest=PersonalisationMigrationTest,ModuleBoundaryTest,MemberBookAccessGrantTest' test` (11 tests passed) and the grant authorization assertions in the entitlement integration test below.
- [X] T006 Add the member-scoped purchase-signal API in `backend/src/main/java/com/bookworm/order/engagement/OrderEngagementApi.java` and `backend/src/main/java/com/bookworm/order/engagement/OrderEngagementService.java`, with queries in `backend/src/main/java/com/bookworm/order/persistence/OrderRepository.java`; expose only the requesting member's qualifying purchased book IDs and purchase eligibility, using `CONFIRMED`, `SHIPPED`, and `DELIVERED` and excluding `PENDING_PAYMENT`, `EXPIRED`, and `CANCELLED`. Verified with `.\mvnw.cmd -B -ntp -o -Dtest=OrderEngagementIntegrationTest test` (1 test passed; distinct IDs, allowed/excluded statuses, and member scope).
- [X] T007 [P] Merge the approved F-008 operations and schemas from `specs/008-personalisation-engagement/contracts/engagement.yaml` into `api/openapi.yaml`, preserving optional-session public reads, member-only writes, shared Problem responses, correlation headers, the existing BookPage paging shape, and the agreed response limits. Preserve the existing array response for related books; use a distinct recommendation response schema capped at 100 and reuse `BookPage` metadata for the wishlist. Verified with `Set-Location backend; .\mvnw.cmd -B -ntp -o '-Dtest=ContractValidityTest' test` (6 tests passed).
- [X] T008 Extend `backend/src/test/java/com/bookworm/contract/ContractValidityTest.java` and `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java` to validate the F-008 paths, optional-session semantics, protected member operations, shared error responses, and generated contract consistency. Verified with `Set-Location backend; .\mvnw.cmd -B -ntp -o '-Dtest=ContractValidityTest,ContractDriftHelperTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest,ContractConformanceTest#engagementContractIsComplete' test` (48 tests passed).
- [X] T009 Generate the server interfaces from `api/openapi.yaml` by running `.\mvnw.cmd -B -ntp -o generate-sources` from `backend/`; verify the resulting interfaces under `backend/target/generated-sources/openapi/` before implementing controllers. Verified successfully; generated `RecommendationsApi`, `ReviewsApi`, `WishlistApi`, and `WriterFollowsApi`, plus F-008 DTOs including `RecommendationList`, `ReviewPage`, `BookReviewWrite`, `BookReview`, and `WriterSummaryPage`. Confirmed existing `CatalogueApi.listRelatedBooks` still returns `ResponseEntity<List<BookSummary>>`.

**Checkpoint**: V10, the module boundaries, shared access/purchase APIs, and generated endpoint interfaces are ready for story work.

## Phase 3: User Story 1 - Discover recommendations from order history (Priority: P2)

**Goal**: Recommend books using only the signed-in member's eligible history, with the approved curated fallback.

**Independent Test**: Use two member accounts with different order histories and verify that results are member-specific, deterministic, exclude already-purchased or inaccessible books, and fall back when no personalized candidates remain.

### Tests for User Story 1

- [X] T010 [P] [US1] Add `backend/src/test/java/com/bookworm/engagement/EngagementRecommendationIntegrationTest.java` for two-member isolation, eligible/no-history/no-match cases, ranking ties, purchased/inaccessible candidate exclusion, unchanged curated fallback, and limit default 20/maximum 100; run it and confirm it fails before implementation. Confirmed the missing endpoint returned 404 before implementation; all 3 cases passed after implementation with the selector below.

### Implementation for User Story 1

- [X] T011 [US1] Implement the Catalog recommendation-candidate query in `backend/src/main/java/com/bookworm/catalog/engagement/CatalogRecommendationApi.java` and `backend/src/main/java/com/bookworm/catalog/engagement/CatalogRecommendationRepository.java`, expanding existing RELATED links and returning only books visible to the requesting member. Implemented the named API service using Catalog's shared visibility predicate and existing book-summary/home queries.
- [X] T012 [US1] Implement `backend/src/main/java/com/bookworm/engagement/recommendation/RecommendationService.java` and `backend/src/main/java/com/bookworm/engagement/web/RecommendationController.java`; use only the order and Catalog named APIs, rank by distinct matching purchases descending then minimum related display order and UUID ascending, exclude purchased books, cap results at 100, default the requested limit to 20, and return curated RECOMMENDED books only when no personalized candidate remains. Verified T010–T012 with `Set-Location backend; .\mvnw.cmd -B -ntp -o '-Dtest=EngagementRecommendationIntegrationTest,ModuleBoundaryTest,ContractValidityTest' test` (17 tests passed).

**Checkpoint**: Verify the independent recommendation scenarios and confirm no other member's history is read or disclosed.

## Phase 4: User Story 2 - Browse books by entitlement (Priority: P2)

**Goal**: Preserve public-by-default browsing while hiding restricted books unless the signed-in member has an active explicit grant.

**Independent Test**: Compare anonymous, ungranted, active-grant, expired-grant, and foreign-grant catalogue results; verify restricted details return the shared 404 behavior and public F-003 behavior remains unchanged.

### Tests for User Story 2

- [X] T013 [P] [US2] Add `backend/src/test/java/com/bookworm/catalog/EntitlementAccessIntegrationTest.java` for public defaults, active/expired/foreign grants, anonymous search/detail, restricted search/detail concealment, and related/home filtering; run it and confirm it fails before implementation. Verified with `.\mvnw.cmd -B -ntp -o -Dtest=EntitlementAccessIntegrationTest test` (2 tests passed after implementation; confirmed expected filtering failures before implementation).

### Implementation for User Story 2

- [X] T014 [US2] Apply `BookAccessService` filtering to `backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java`, `backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java`, `backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java`, `backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java`, `backend/src/main/java/com/bookworm/catalog/book/RelatedBookRepository.java`, `backend/src/main/java/com/bookworm/catalog/book/RelatedBookService.java`, `backend/src/main/java/com/bookworm/catalog/home/CatalogueHomeService.java`, and `backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java`; public results must omit entitlement-only books, restricted items are omitted from related/home results without failing remaining items, and an unauthorized restricted detail must match the existing 404 response. Verified with `.\mvnw.cmd -B -ntp -o -Dtest=EntitlementAccessIntegrationTest test` (2 tests passed).

**Checkpoint**: Confirm existing public books retain F-003 behavior and no public search, detail, related, or home response reveals restricted books.

## Phase 5: User Story 3 - Read and contribute book reviews (Priority: P2)

**Goal**: Allow purchase-eligible members to submit one current review and let readers see public review data without private member information.

**Independent Test**: Submit a valid review for an eligible purchase, read it anonymously for a public book, and verify ineligible, invalid, and duplicate submissions are rejected without changing the aggregate.

### Tests for User Story 3

- [X] T015 [P] [US3] Add `backend/src/test/java/com/bookworm/engagement/EngagementReviewIntegrationTest.java` for qualifying and non-qualifying order states, returned-order eligibility, 1–5 ratings, optional text of at most 100 characters, duplicate submissions, CSRF, paging default 20/maximum 100, immediate visibility, unchanged aggregate after rejection, aggregate accuracy, and absence of member identifiers; verify anonymous reads for public books and active-grant access versus missing/expired/foreign-grant 404s for entitlement-only books; run it and confirm it fails before implementation. Confirmed missing review handlers returned 404 before implementation; all 3 integration cases passed afterward with the selector below.

### Implementation for User Story 3

- [X] T016 [US3] Implement create-only review persistence and purchase authorization in `backend/src/main/java/com/bookworm/engagement/review/Review.java`, `backend/src/main/java/com/bookworm/engagement/review/ReviewRepository.java`, and `backend/src/main/java/com/bookworm/engagement/review/ReviewService.java`; enforce `rating` 1–5, optional `review_text` at most 100 characters, one current review per member/book, the approved `CONFIRMED`/`SHIPPED`/`DELIVERED` eligibility policy, and continued eligibility for returned purchases.
- [X] T017 [US3] Implement the generated review endpoints in `backend/src/main/java/com/bookworm/engagement/web/BookReviewController.java` with explicit response projections; authorize GET review reads through Catalog's `BookAccessService` (anonymous for public books, active grant required for entitlement-only books, otherwise shared 404), require the existing session and CSRF controls for submission, return shared forbidden/conflict/problem responses, and omit member IDs and private profile fields from public review responses. Catalog access is called through the `catalog::engagement` `CatalogVisibilityApi` so the closed module boundary is preserved. Verified T015–T017 with `Set-Location backend; .\mvnw.cmd -B -ntp -o '-Dtest=EngagementRecommendationIntegrationTest,EngagementReviewIntegrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest#engagementContractIsComplete,SecurityDenyByDefaultTest' test` (45 tests passed).

**Checkpoint**: Verify public review reads, purchase eligibility, duplicate protection, validation boundaries, and immediate display.

## Phase 6: User Story 4 - Keep a wishlist and follow writers (Priority: P2)

**Goal**: Let each signed-in member maintain private, persistent wishlist and followed-writer lists.

**Independent Test**: Save/remove a book and follow/unfollow a writer, then verify idempotency, paging, member isolation, and resilience when an item is unavailable.

### Tests for User Story 4

- [X] T018 [P] [US4] Add `backend/src/test/java/com/bookworm/engagement/EngagementWishlistIntegrationTest.java` for member isolation, idempotent PUT/DELETE, paging default 20/maximum 100, stable ordering, and unavailable-book handling; ran it before implementation and confirmed the missing wishlist handlers returned 404.
- [X] T019 [P] [US4] Add `backend/src/test/java/com/bookworm/engagement/EngagementWriterFollowIntegrationTest.java` for member isolation, idempotent follow/unfollow, paging default 20/maximum 100, stable ordering, and unavailable-writer handling; ran it before implementation and confirmed the missing writer-follow handlers returned 404.

### Implementation for User Story 4

- [X] T020 [US4] Implement member-owned wishlist persistence and endpoints in `backend/src/main/java/com/bookworm/engagement/wishlist/WishlistEntry.java`, `backend/src/main/java/com/bookworm/engagement/wishlist/WishlistRepository.java`, `backend/src/main/java/com/bookworm/engagement/wishlist/WishlistService.java`, and `backend/src/main/java/com/bookworm/engagement/web/WishlistController.java`; derive ownership from `MemberPrincipal`, require the existing session/CSRF controls for writes, use `catalog::engagement` summaries, page by saved time then UUID, and allow unavailable books without failing remaining entries. Added the Catalog-owned visible-book summary API in `backend/src/main/java/com/bookworm/catalog/engagement/CatalogEngagementApi.java`, `CatalogEngagementService.java`, and `CatalogEngagementRepository.java`. Verified with `Set-Location backend; .\mvnw.cmd -B -ntp -o '-Dtest=EngagementWishlistIntegrationTest,EngagementWriterFollowIntegrationTest,ModuleBoundaryTest' test` (11 tests passed).
- [X] T021 [US4] Implement member-owned writer-follow persistence and endpoints in `backend/src/main/java/com/bookworm/engagement/writer/FollowedWriter.java`, `backend/src/main/java/com/bookworm/engagement/writer/FollowedWriterRepository.java`, `backend/src/main/java/com/bookworm/engagement/writer/WriterFollowService.java`, and `backend/src/main/java/com/bookworm/engagement/web/WriterFollowController.java`; derive ownership from `MemberPrincipal`, require the existing session/CSRF controls for writes, use `catalog::engagement` summaries, page by follow time then UUID, and allow unavailable writers without failing remaining entries. Verified with the T020 selector (11 tests passed).

**Checkpoint**: Verify private lists remain owner-scoped and repeated PUT/DELETE requests are harmless.

## Phase 7: Polish & Cross-Cutting Verification

**Purpose**: Verify the complete feature, preserved behavior, and architecture boundaries; record actual results rather than planned outcomes.

- [X] T022 Run the focused F-008 selector in `specs/008-personalisation-engagement/quickstart.md` from `backend/` and record the exact command, result, and evidence in the verification table below. `.\mvnw.cmd -B -ntp -o "-Dtest=EntitlementAccessIntegrationTest,EngagementRecommendationIntegrationTest,EngagementReviewIntegrationTest,EngagementWishlistIntegrationTest,EngagementWriterFollowIntegrationTest,PersonalisationMigrationTest,ContractValidityTest,ContractConformanceTest,ModuleBoundaryTest" test` passed (37 tests, 0 failures, 0 errors, 0 skipped).
- [X] T023 Re-run the exact 40-test regression selector recorded in `specs/008-personalisation-engagement/research.md` from `backend/` and record the exact command, result, and evidence in the verification table below. `.\mvnw.cmd -B -ntp -o "-Dtest=CatalogueSearchIntegrationTest,CatalogueBookDetailIntegrationTest,CatalogueHomeIntegrationTest,OrderHistorySecurityTest,MemberSessionIntegrationTest,ContractValidityTest,ContractConformanceTest,ModuleBoundaryTest" test` passed (43 tests, 0 failures, 0 errors, 0 skipped; the current selector executes more tests than the 40-test planning baseline).
- [X] T024 Run `.\mvnw.cmd -B -ntp -o clean verify` from `backend/`; record the exact result and any checks not run in this `tasks.md`. Passed with `JAVA_TOOL_OPTIONS='-Xms64m -Xmx1g'` and `MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'` (589 tests, 0 failures, 0 errors, 0 skipped); package and Spring Boot repackage succeeded.

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Existing project/tooling is already configured; no setup task is required.
- **Foundational (Phase 2)**: Required before any story; T002 depends on migration test T001, T004 follows module-boundary test T003, and T008/T009 follow the root contract update T007.
- **User Stories (Phases 3–6)**: Each depends on the completed foundation. The story acceptance tests must pass before its implementation checkpoint.
- **Polish (Phase 7)**: Depends on all four user stories.

### User Story Dependencies

- **US1 (P2)**: Depends on Phase 2, especially the order purchase-signal and Catalog recommendation interfaces.
- **US2 (P2)**: Depends on Phase 2, especially V10 and Catalog access policy/grant lookup.
- **US3 (P2)**: Depends on Phase 2, especially the order purchase-signal API.
- **US4 (P2)**: Depends on Phase 2, especially V10 and Catalog summary access.
- The four stories have no additional data dependency on one another after the shared APIs are stable; their story-specific tests and implementation files can be worked in parallel with coordination around the shared root contract and Catalog interfaces.

### Parallel Opportunities

- T001, T003, and T007 touch separate files and can be prepared in parallel.
- After Phase 2, T010, T013, T015, T018, and T019 are independent story test files and may be authored in parallel.
- T018 and T019 can be implemented as separate test work; wishlist and writer-follow service/controller files are also distinct.
- Do not parallelize tasks that edit the same Catalog repository or shared contract/test file.

## Parallel Example: User Story 4

```text
Task: Add backend/src/test/java/com/bookworm/engagement/EngagementWishlistIntegrationTest.java
Task: Add backend/src/test/java/com/bookworm/engagement/EngagementWriterFollowIntegrationTest.java
```

## Implementation Strategy

### MVP First

1. Complete Phase 2 (shared migration, module, and API foundation).
2. Complete Phase 3 (US1 recommendations).
3. Run the independent recommendation test and verify member-history isolation.
4. Continue with entitlement browsing, reviews, and member lists as separate increments.

### Incremental Delivery

Complete the shared foundation once, then deliver and independently verify each P2 story. Keep F-003 public catalogue behavior unchanged throughout; finish with the focused selector and full backend verification.

## Verification Table

| Requirement / acceptance criterion | Tasks | Test assertions or procedure | Result | Evidence |
|---|---|---|---|---|
| FR-001, FR-002, FR-009; US1/AC1–AC3; SC-001 | T010–T012 | Two distinct member histories, deterministic ranking, exclude purchased/inaccessible books, no-history/no-match curated fallback, no cross-member signal | Passed | Focused selector; `EngagementRecommendationIntegrationTest` (3 tests) |
| FR-003, FR-004, FR-010; US2/AC1–AC3; SC-002 | T001–T005, T013–T014 | Public default, active/expired/foreign grants, hidden restricted search/detail/related/home, preserve public F-003 reads | Passed | Focused selector; `EntitlementAccessIntegrationTest` (2 tests) |
| FR-005, FR-006; US3/AC1–AC3; SC-004 | T006, T015–T017 | Purchase eligibility, returned-order policy, rating/text bounds, duplicate submission, immediate public display, no member identifiers, active-grant access for restricted-book reviews | Passed | Focused selector; `EngagementReviewIntegrationTest` (3 tests) |
| FR-007, FR-009; US4/AC1, AC3–AC4; SC-003 | T018, T020 | Wishlist ownership, idempotent add/remove, stable paging, unavailable book does not break remaining entries | Passed | Focused selector; `EngagementWishlistIntegrationTest` (2 tests) |
| FR-008, FR-009, FR-011; US4/AC2–AC4; SC-003 | T019, T021 | Writer-follow ownership, idempotent follow/unfollow, stable paging, unavailable writer does not break remaining entries | Passed | Focused selector; `EngagementWriterFollowIntegrationTest` (2 tests) |
| Schema, API, and module-boundary constraints | T001–T009 | Fresh V1–V10 and V9 upgrade, schema validation, generated contract validity/conformance, allowed named dependencies only | Passed | Focused selector; migration (2), contract validity (7), conformance (9), and module boundary (7) tests |
| Regression and preserved behavior | T022–T024 | Run the F-008 selector, the documented baseline selector, then full backend `clean verify`; compare public F-003 behavior with baseline | Passed: focused selector (37), regression selector (43), full verify (589) | `quickstart.md` focused command; `research.md` selector; full-suite Surefire summary |
