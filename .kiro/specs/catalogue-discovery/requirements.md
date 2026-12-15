# Requirements Document

## Introduction

Migrated from `specs/003-catalogue-discovery/spec.md`. Feature title: Catalogue & Discovery (F-003).

**Feature Branch**: `Not created (currently on main)`

**Created**: 2026-12-03

**Status**: Approved for implementation of the backend API scope; the React UI remains in F-009

**Input**: User authorized the next roadmap step: draft F-003 using the approved Catalogue & Discovery scope in `docs/solution-plan.md` (CAT-01–06 and CAT-08).

### Assumptions

- F-003 covers CAT-01 through CAT-06 and CAT-08 in the approved [solution roadmap](../../../docs/solution-plan.md); CAT-07, CAT-09, and CAT-10 remain outside this feature.
- Public catalogue browsing is consistent with the guest-access boundary in the approved [F-002 specification](../../../specs/002-member-access/spec.md).
- “Brand” is represented by publisher, following the approved roadmap's treatment of the ambiguity.
- The React user interface is part of F-009, not F-003. This feature defines catalogue behavior and content only.
- F-003 starts with a curated demonstration dataset; catalogue authoring and import are outside this feature.
- The project-defined category taxonomy above replaces the unavailable names from the original brief for F-003; it is not represented as a source-verified list.
- Tentative delivery dates are supplied with curated catalogue data and do not depend on a delivery address or a shipping calculation.
- Ratings, copies-sold values, and home-section membership are curated catalogue data, not live calculations from review or order records.
- “Recommended for You” in this feature is a non-personalized home section. Order-history recommendations are a later feature.
- Cart operations, pricing calculations, checkout, order history, review submission, and administration are outside F-003.
- No response-time or catalogue-volume target has been approved; none is introduced by this specification.

## Glossary

- **Book**: A catalogue item with a title, description, formats, prices, language, genres, availability, and public discovery information.
- **Author**: A book contributor with a name and biography.
- **Publisher**: The organization associated with publishing a book; it is the public browse term corresponding to “brand.”
- **Category**: One of the 20 catalogue groupings used to browse books.
- **Related title**: A book associated with another book as a discovery option.
- **Home section**: A named collection of catalogue books shown on the home experience.
- **Delivery estimate**: A tentative date associated with a book for customer display.

## Requirements

### Requirement 1: Browse by category

**User Story:** As a visitor or signed-in member, I want the catalogue API to expose categories and category-filtered book data, so that I can explore the bookstore.

**Priority:** P1

**Notes**

- The catalogue API exposes category and category-filtered book data so visitors can explore the bookstore. A signed-in member can call the same public operations and receives the same catalogue data.
- **Why this priority**: Category browsing is a primary discovery path in the approved bookstore journey.
- **Independent Test**: Call the category and book-search APIs anonymously and with a member session; verify all categories are returned and every category-filtered result belongs to that category.

#### Acceptance Criteria

1. WHILE the catalogue has its approved set of 20 categories, WHEN a client requests the category API THEN THE System SHALL return all 20 category names.
2. WHILE a category has books, WHEN a client filters books by that category THEN THE System SHALL return only books associated with it.
3. WHILE a signed-in member requests the same category and the catalogue data has not changed, WHEN the request is made THEN THE System SHALL return the same public results as for an anonymous client.
4. THE System SHALL make the 20 categories approved for F-003 available for browsing. (FR-001)
5. THE System SHALL return books associated with a selected category and SHALL support browsing by publisher. The brief's “brand” browse is represented by publisher, as recorded in the approved roadmap. (FR-002)
6. THE System SHALL make catalogue category, publisher, search, home, book-detail, and related-book API operations available without registration. A signed-in member SHALL receive the same public catalogue content for the same catalogue state. (FR-011)
7. THE System SHALL use a curated demonstration dataset as its initial catalogue content and SHALL NOT provide administrator catalogue authoring or import. (FR-012)
8. THE System SHALL NOT add cart, checkout, order-history personalization, review submission, or administrative catalogue-management behavior. (FR-014)
9. THE System SHALL return all 20 user-approved F-003 categories from the public category API, and 100% of books returned for a selected category SHALL be assigned to that category. (SC-001)
10. THE System SHALL let unauthenticated requests to each of the six catalogue read operations succeed. (SC-005)

### Requirement 2: Search and refine the catalogue

**User Story:** As a client of the catalogue API, I want to find books by a search term, narrow results by language, format, and price, choose an ordering and move through result pages, so that customers can find a relevant book when category browsing alone is insufficient.

**Priority:** P1

**Notes**

- The catalogue API lets a client find books by a search term and narrow results by language, format, and price, then choose an ordering and move through result pages.
- **Why this priority**: Search and filters help customers find a relevant book when category browsing alone is insufficient.
- **Independent Test**: Call the search API with each supported filter, ordering, and page; verify returned records match the criteria. F-009 owns the customer-facing empty-results presentation.

#### Acceptance Criteria

1. WHILE matching books exist, WHEN a client searches by title, author, or publisher THEN THE System SHALL return matching books.
2. WHILE filters are selected, WHEN a client requests results THEN THE System SHALL return only results that match all selected language, format, and price-range filters.
3. WHILE the client changes the ordering or page, WHEN results are requested THEN THE System SHALL follow the selected order, and adjacent pages SHALL NOT repeat or omit matching books.
4. WHILE no books match, WHEN a client submits the search or filters THEN THE System SHALL return an empty page (`items` is empty and `totalItems` is zero); F-009 presents the customer-facing empty-results state.
5. THE System SHALL let visitors search by book title, author, and publisher, and filter results by language, format, and minimum or maximum price. (FR-003)
6. THE System SHALL let visitors sort catalogue results by title ascending or price ascending or descending, and paginate results. The default order SHALL be title ascending. Every returned book SHALL match the active search and filters; price-range bounds are inclusive. (FR-004)
7. THE System SHALL, when a search or browse request has no matching books, return an explicit empty page/list; F-009 SHALL present the customer-facing empty state. Unknown catalogue items SHALL NOT be presented as existing books. (FR-013)
8. THE System SHALL, in 100% of exercised search/filter scenarios, return only matching books in the requested order (title ascending by default, or the selected price order); adjacent pages SHALL contain no duplicate or omitted matching books. (SC-002)

### Requirement 3: View a book and related titles

**User Story:** As a client of the catalogue API, I want book details, curated bibliographic and purchase information, the tentative delivery date, and related books, so that the F-009 user interface can let customers make an informed selection.

**Priority:** P1

**Notes**

- The catalogue API supplies book details, curated bibliographic and purchase information, the tentative delivery date, and related books for the F-009 user interface.
- **Why this priority**: Book details let customers make an informed selection before the later cart and checkout features.
- **Independent Test**: Call the detail and related-title APIs anonymously for known books; verify the returned fields, availability, estimate semantics, and related records. F-009 owns customer-visible unavailable labels.

#### Acceptance Criteria

1. WHILE a book exists in the catalogue, WHEN a client requests its details THEN THE System SHALL return its title, authors, description, formats, genres, prices, language, and required publisher, plus any configured author biography, rating, and copies-sold values. Unconfigured optional values SHALL be omitted rather than fabricated; F-009 identifies omitted values as unavailable.
2. WHILE a tentative delivery date is supplied with the curated catalogue data, WHEN a client requests the book without a delivery address THEN THE System SHALL return the supplied date and identify it as an estimate rather than a guarantee.
3. WHILE related titles are associated with the book, WHEN a client requests related titles THEN THE System SHALL return their public identifiers and summary data so F-009 can link to their details.
4. WHILE a book has no available stock, WHEN a client requests its details THEN THE System SHALL return `available: false`, and F-009 SHALL NOT represent it as available.
5. THE System SHALL make the F-003 detail API return a book's title, authors, description, available formats, genres, prices, language, and required publisher, plus configured author biography, rating, and copies-sold values. It SHALL omit unconfigured optional values rather than inventing them; F-009 SHALL identify omitted values as unavailable in the UI. (FR-005)
6. THE System SHALL make the F-003 detail API return a boolean stock-availability value without exposing the exact quantity; F-009 SHALL NOT represent `available: false` as in stock. (FR-006)
7. THE System SHALL make the F-003 detail API return the tentative delivery date supplied with curated catalogue data, even when no delivery address is supplied. The date SHALL be identified as an estimate, not a guarantee. If no date is configured, the API SHALL omit it and F-009 SHALL identify it as unavailable in the UI. (FR-007)
8. THE System SHALL make the F-003 related-books API return public related-book summaries when related titles are available; F-009 can use their identifiers to navigate to details. (FR-008)
9. THE System SHALL make the F-003 detail API return every required field listed in FR-005 and the stock status required by FR-006; unconfigured optional fields SHALL be omitted rather than fabricated. (SC-003)

### Requirement 4: Browse by publisher

**User Story:** As a client of the catalogue API, I want to browse books from a selected publisher, so that customers can discover books by brand.

**Priority:** P2

**Notes**

- The catalogue API lets a client browse books from a selected publisher.
- **Why this priority**: Publisher browsing supports the brief's brand-discovery journey; the approved roadmap maps “brand” to publisher.
- **Independent Test**: Call the publisher list and book-search APIs anonymously; verify every result for a selected publisher belongs to it.

#### Acceptance Criteria

1. WHILE publishers have books in the catalogue, WHEN a client filters books by a publisher THEN THE System SHALL return only that publisher's books.
2. WHILE a publisher has no books, WHEN a client selects it THEN THE System SHALL return an empty page; F-009 presents the customer-facing empty-results state.

### Requirement 5: Discover featured home sections

**User Story:** As a client of the catalogue API, I want curated book lists for “Recommended for You,” “Bestsellers this Month,” and “New Launches,” so that F-009 can offer additional discovery paths without personalizing from a member's order history.

**Priority:** P2

**Notes**

- The catalogue API exposes curated book lists for F-009 to display as “Recommended for You,” “Bestsellers this Month,” and “New Launches.” These sections are not personalized from a member's order history.
- **Why this priority**: The sections provide additional discovery paths while leaving personalized recommendations for a later feature.
- **Independent Test**: Call the home API anonymously and with a member session and compare the sections when the underlying catalogue has not changed.

#### Acceptance Criteria

1. WHILE curated content is configured for all three home sections, WHEN a client requests the home API THEN THE System SHALL include all three named sections and their curated books in the response.
2. WHILE the catalogue state is the same, WHEN an anonymous client and a signed-in member request the home API THEN THE System SHALL NOT vary the sections based on the member's order history.
3. WHILE a book appears in a home section, WHEN the home API returns it THEN THE System SHALL return an identifier that can be used to request the book details; F-009 provides the navigation.
4. WHILE a home section has no eligible curated books, WHEN a client requests the home API THEN THE System SHALL omit that empty section from the response.
5. THE System SHALL make the F-003 home API return “Recommended for You,” “Bestsellers this Month,” and “New Launches” sections when they contain curated books, and SHALL omit any section with no eligible curated books. The sections SHALL NOT be personalized from order history; F-009 renders the returned sections. (FR-009)
6. THE System SHALL take ratings and copies-sold values from curated catalogue data and home-section books from curated lists. F-003 SHALL NOT calculate ratings from reviews or copies sold from orders. (FR-010)
7. THE System SHALL make the home API return all three named sections when they have eligible content, and the same catalogue state SHALL produce the same response for anonymous clients and signed-in members. (SC-004)

## Unmapped Content

### Approved F-003 Category Names

The original requirements document did not enumerate its 20 categories. The user approved this project-defined taxonomy for F-003; it is not claimed to be the original brief's list:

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
