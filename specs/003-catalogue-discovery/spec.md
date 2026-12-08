# Feature Specification: Catalogue & Discovery (F-003)

**Feature Branch**: `Not created (currently on main)`

**Created**: 2026-12-03

**Status**: Approved for implementation of the backend API scope; the React UI remains in F-009

**Input**: User authorized the next roadmap step: draft F-003 using the approved Catalogue & Discovery scope in `docs/solution-plan.md` (CAT-01–06 and CAT-08).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Browse by category (Priority: P1)

The catalogue API exposes category and category-filtered book data so visitors can explore the bookstore. A signed-in member can call the same public operations and receives the same catalogue data.

**Why this priority**: Category browsing is a primary discovery path in the approved bookstore journey.

**Independent Test**: Call the category and book-search APIs anonymously and with a member session; verify all categories are returned and every category-filtered result belongs to that category.

**Acceptance Scenarios**:

1. **Given** the catalogue has its approved set of 20 categories, **When** a client requests the category API, **Then** the response contains all 20 category names.
2. **Given** a category has books, **When** a client filters books by that category, **Then** the API returns only books associated with it.
3. **Given** a signed-in member requests the same category, **When** the catalogue data has not changed, **Then** the API returns the same public results as for an anonymous client.

### User Story 2 - Search and refine the catalogue (Priority: P1)

The catalogue API lets a client find books by a search term and narrow results by language, format, and price, then choose an ordering and move through result pages.

**Why this priority**: Search and filters help customers find a relevant book when category browsing alone is insufficient.

**Independent Test**: Call the search API with each supported filter, ordering, and page; verify returned records match the criteria. F-009 owns the customer-facing empty-results presentation.

**Acceptance Scenarios**:

1. **Given** matching books exist, **When** a client searches by title, author, or publisher, **Then** the API returns matching books.
2. **Given** filters are selected, **When** a client requests results, **Then** every result matches all selected language, format, and price-range filters.
3. **Given** the client changes the ordering or page, **When** results are requested, **Then** the API follows the selected order and adjacent pages do not repeat or omit matching books.
4. **Given** no books match, **When** a client submits the search or filters, **Then** the API returns an empty page (`items` is empty and `totalItems` is zero); F-009 presents the customer-facing empty-results state.

### User Story 3 - View a book and related titles (Priority: P1)

The catalogue API supplies book details, curated bibliographic and purchase information, the tentative delivery date, and related books for the F-009 user interface.

**Why this priority**: Book details let customers make an informed selection before the later cart and checkout features.

**Independent Test**: Call the detail and related-title APIs anonymously for known books; verify the returned fields, availability, estimate semantics, and related records. F-009 owns customer-visible unavailable labels.

**Acceptance Scenarios**:

1. **Given** a book exists in the catalogue, **When** a client requests its details, **Then** the API returns its title, authors, description, formats, genres, prices, language, and required publisher, plus any configured author biography, rating, and copies-sold values. Unconfigured optional values are omitted rather than fabricated; F-009 identifies omitted values as unavailable.
2. **Given** a tentative delivery date is supplied with the curated catalogue data, **When** a client requests the book without a delivery address, **Then** the API returns the supplied date and identifies it as an estimate rather than a guarantee.
3. **Given** related titles are associated with the book, **When** a client requests related titles, **Then** the API returns their public identifiers and summary data so F-009 can link to their details.
4. **Given** a book has no available stock, **When** a client requests its details, **Then** the API returns `available: false` and F-009 does not represent it as available.

### User Story 4 - Browse by publisher (Priority: P2)

The catalogue API lets a client browse books from a selected publisher.

**Why this priority**: Publisher browsing supports the brief's brand-discovery journey; the approved roadmap maps “brand” to publisher.

**Independent Test**: Call the publisher list and book-search APIs anonymously; verify every result for a selected publisher belongs to it.

**Acceptance Scenarios**:

1. **Given** publishers have books in the catalogue, **When** a client filters books by a publisher, **Then** the API returns only that publisher's books.
2. **Given** a publisher has no books, **When** a client selects it, **Then** the API returns an empty page; F-009 presents the customer-facing empty-results state.

### User Story 5 - Discover featured home sections (Priority: P2)

The catalogue API exposes curated book lists for F-009 to display as “Recommended for You,” “Bestsellers this Month,” and “New Launches.” These sections are not personalized from a member's order history.

**Why this priority**: The sections provide additional discovery paths while leaving personalized recommendations for a later feature.

**Independent Test**: Call the home API anonymously and with a member session and compare the sections when the underlying catalogue has not changed.

**Acceptance Scenarios**:

1. **Given** curated content is configured for all three home sections, **When** a client requests the home API, **Then** the response includes all three named sections and their curated books.
2. **Given** the same catalogue state, **When** an anonymous client and a signed-in member request the home API, **Then** the sections do not vary based on the member's order history.
3. **Given** a book appears in a home section, **When** the home API returns it, **Then** its identifier can be used to request the book details; F-009 provides the navigation.
4. **Given** a home section has no eligible curated books, **When** a client requests the home API, **Then** that empty section is omitted from the response.

### Edge Cases

- A category or publisher has no matching books.
- A search has no matches, or filters exclude all matching books.
- A price range has a lower bound greater than its upper bound.
- A requested page has no results because the catalogue changed or the page is beyond the result set.
- A book has multiple formats with different prices.
- A book's author biography, rating, copies-sold value, delivery estimate, or related-title list is unavailable. A publisher is required for every book in F-003.
- A book has no available stock.
- A requested category, publisher, or book is unknown or no longer available.
- Home sections have no eligible content.
- A visitor accesses catalogue information without a member session.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The catalogue MUST make the 20 categories approved for F-003 available for browsing.
- **FR-002**: The catalogue MUST return books associated with a selected category and MUST support browsing by publisher. The brief's “brand” browse is represented by publisher, as recorded in the approved roadmap.
- **FR-003**: Visitors MUST be able to search by book title, author, and publisher, and filter results by language, format, and minimum or maximum price.
- **FR-004**: Visitors MUST be able to sort catalogue results by title ascending or price ascending or descending, and paginate results. The default order MUST be title ascending. Every returned book MUST match the active search and filters; price-range bounds are inclusive.
- **FR-005**: The F-003 detail API MUST return a book's title, authors, description, available formats, genres, prices, language, and required publisher, plus configured author biography, rating, and copies-sold values. It MUST omit unconfigured optional values rather than inventing them; F-009 MUST identify omitted values as unavailable in the UI.
- **FR-006**: The F-003 detail API MUST return a boolean stock-availability value without exposing the exact quantity; F-009 MUST NOT represent `available: false` as in stock.
- **FR-007**: The F-003 detail API MUST return the tentative delivery date supplied with curated catalogue data, even when no delivery address is supplied. The date MUST be identified as an estimate, not a guarantee. If no date is configured, the API omits it and F-009 identifies it as unavailable in the UI.
- **FR-008**: The F-003 related-books API MUST return public related-book summaries when related titles are available; F-009 can use their identifiers to navigate to details.
- **FR-009**: The F-003 home API MUST return “Recommended for You,” “Bestsellers this Month,” and “New Launches” sections when they contain curated books, and MUST omit any section with no eligible curated books. The sections MUST NOT be personalized from order history; F-009 renders the returned sections.
- **FR-010**: Ratings and copies-sold values MUST come from curated catalogue data; home-section books MUST come from curated lists. F-003 MUST NOT calculate ratings from reviews or copies sold from orders.
- **FR-011**: Catalogue category, publisher, search, home, book-detail, and related-book API operations MUST be available without registration. A signed-in member MUST receive the same public catalogue content for the same catalogue state.
- **FR-012**: F-003 MUST use a curated demonstration dataset as its initial catalogue content and MUST NOT provide administrator catalogue authoring or import.
- **FR-013**: When a search or browse request has no matching books, the API MUST return an explicit empty page/list; F-009 MUST present the customer-facing empty state. Unknown catalogue items MUST NOT be presented as existing books.
- **FR-014**: This feature MUST NOT add cart, checkout, order-history personalization, review submission, or administrative catalogue-management behavior.

### Key Entities *(include if feature involves data)*

- **Book**: A catalogue item with a title, description, formats, prices, language, genres, availability, and public discovery information.
- **Author**: A book contributor with a name and biography.
- **Publisher**: The organization associated with publishing a book; it is the public browse term corresponding to “brand.”
- **Category**: One of the 20 catalogue groupings used to browse books.
- **Related title**: A book associated with another book as a discovery option.
- **Home section**: A named collection of catalogue books shown on the home experience.
- **Delivery estimate**: A tentative date associated with a book for customer display.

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

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The public category API returns all 20 user-approved F-003 categories, and 100% of books returned for a selected category are assigned to that category.
- **SC-002**: 100% of exercised search/filter scenarios return only matching books in the requested order (title ascending by default, or the selected price order); adjacent pages contain no duplicate or omitted matching books.
- **SC-003**: The F-003 detail API returns every required field listed in FR-005 and the stock status required by FR-006; unconfigured optional fields are omitted rather than fabricated.
- **SC-004**: The home API returns all three named sections when they have eligible content, and the same catalogue state produces the same response for anonymous clients and signed-in members.
- **SC-005**: Unauthenticated requests to each of the six catalogue read operations succeed.

## Assumptions

- F-003 covers CAT-01 through CAT-06 and CAT-08 in the approved [solution roadmap](../../docs/solution-plan.md); CAT-07, CAT-09, and CAT-10 remain outside this feature.
- Public catalogue browsing is consistent with the guest-access boundary in the approved [F-002 specification](../002-member-access/spec.md).
- “Brand” is represented by publisher, following the approved roadmap's treatment of the ambiguity.
- The React user interface is part of F-009, not F-003. This feature defines catalogue behavior and content only.
- F-003 starts with a curated demonstration dataset; catalogue authoring and import are outside this feature.
- The project-defined category taxonomy above replaces the unavailable names from the original brief for F-003; it is not represented as a source-verified list.
- Tentative delivery dates are supplied with curated catalogue data and do not depend on a delivery address or a shipping calculation.
- Ratings, copies-sold values, and home-section membership are curated catalogue data, not live calculations from review or order records.
- “Recommended for You” in this feature is a non-personalized home section. Order-history recommendations are a later feature.
- Cart operations, pricing calculations, checkout, order history, review submission, and administration are outside F-003.
- No response-time or catalogue-volume target has been approved; none is introduced by this specification.
