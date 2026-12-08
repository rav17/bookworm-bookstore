# Data Model Proposal: Catalogue & Discovery (F-003)

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Research**: [research.md](./research.md)  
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

## 1. Book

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

## 2. Authors and publishers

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

## 3. Categories and genres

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

## 4. Formats and prices

**Table**: `book_format`

| Field | Type / rule | Notes |
|---|---|---|
| `id` | UUID primary key | Stable format-offer identifier. |
| `book_id` | UUID, not null, FK to `book.id` | Index the FK. |
| `format_code` | `varchar(32)`, not null | References the curated format vocabulary; no PostgreSQL enum. |
| `price_amount` | `numeric(10,2)`, not null, check >= 0 | Represent in Java with `BigDecimal`; no float/double arithmetic. |
| `currency_code` | `char(3)`, not null | ISO 4217; curated demo rows use INR. |

**Constraints**: unique `(book_id, format_code, currency_code)`. Formats and prices belong to the same row so format and price filters can be evaluated together.

## 5. Relationships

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

## 6. Relationship diagram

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

## 7. Read and validation rules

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

## 8. Migration and compatibility

- Add `V3__catalogue.sql` for tables, indexes, and constraints; add `V4__catalogue_demo_data.sql` for categories and curated sample data.
- Keep V1 and V2 immutable. Flyway remains the only schema/data initialization mechanism; do not add `schema.sql` or `data.sql`.
- Verify migration from an empty PostgreSQL 18 database and from the existing V2 schema, a no-op second startup, and Hibernate schema validation.
- The application rollback is redeploying the prior version. Do not drop catalogue tables or demo rows as an automatic rollback.
- F-003 does not mutate stock. F-005 must define a module-safe inventory update/reservation interface before order code can change `book_stock`.
