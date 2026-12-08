# F-008 Personalisation & Engagement: data model

**Status**: Design proposal; no migration or application code created.  
**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

## Ownership

| Data | Owning module | Persistence/API boundary |
|---|---|---|
| Book access policy and member-to-book grants | Catalog | Catalog-owned records; no F-008 grant-issuance endpoint |
| Order purchase signals | Order | Narrow `order::engagement` API returns only the requesting member's qualifying book IDs and purchase eligibility |
| Reviews, wishlist, writer follows, recommendations | Engagement | New closed `engagement` module; uses only named Catalog/Order APIs and `MemberPrincipal` |
| Book, writer, and current availability summaries | Catalog | Narrow `catalog::engagement` API; no Catalog JPA entities cross the boundary |

Foreign keys may connect these tables to `member_account`, `book`, and
`author` for integrity, but Engagement does not import their entities or
repositories.

## Entities

### Book access policy — Catalog-owned

| Field | Type | Rule |
|---|---|---|
| `access_policy` | `VARCHAR(24)` | `PUBLIC` or `ENTITLEMENT_ONLY`; migration defaults existing books to `PUBLIC` |

The policy is not client-writable. There is no F-008 administration or
publication workflow for changing it.

### Member book access grant — Catalog-owned

| Field | Type | Rule |
|---|---|---|
| `member_id` | UUID | FK to the owning member |
| `book_id` | UUID | FK to the book |
| `valid_from` | `TIMESTAMPTZ` | Required start instant |
| `expires_at` | `TIMESTAMPTZ` | Nullable; when set, access ends at this instant |

Use a unique `(member_id, book_id)` constraint for the current grant and a
reverse `book_id` index. A grant is active when
`valid_from <= now` and `expires_at IS NULL OR now < expires_at`. Evaluate
this rule on every protected read using the injected `Clock`. Seed/test
fixtures may contain preconfigured grants; no API creates or issues them.

### Review — Engagement-owned

| Field | Type | Rule |
|---|---|---|
| `id` | UUID | Primary key |
| `member_id` | UUID | FK to the owning member |
| `book_id` | UUID | FK to the reviewed book |
| `rating` | `SMALLINT` | Required; database check `1 <= rating AND rating <= 5` |
| `review_text` | `VARCHAR(100)` | Nullable; omitted text is permitted |
| `created_at` | `TIMESTAMPTZ` | Server clock; immutable after submission |

Enforce one current review with `UNIQUE (member_id, book_id)` and index
`(book_id, created_at DESC, id)` for public review reads. The request
validates the rating and optional text length; the database independently
enforces rating, length, and uniqueness. Reviews are create-only in this
slice: a duplicate submission returns the shared conflict response. Public
review projections contain no member ID, username, or private profile data.
The public review summary is calculated from current F-008 review rows and
does not overwrite F-003's curated `book.display_rating`.

### Wishlist entry — Engagement-owned

| Field | Type | Rule |
|---|---|---|
| `member_id` | UUID | FK to the owning member |
| `book_id` | UUID | FK to a book |
| `created_at` | `TIMESTAMPTZ` | Server clock; stable list ordering |

Use composite primary key `(member_id, book_id)`, an index on `book_id` for
book-side cleanup/lookups, and `(member_id, created_at, book_id)` for stable
member-scoped pagination. Adding an existing entry and removing an absent
entry are no-ops.

### Followed writer — Engagement-owned

| Field | Type | Rule |
|---|---|---|
| `member_id` | UUID | FK to the owning member |
| `author_id` | UUID | FK to the Catalog author/writer |
| `created_at` | `TIMESTAMPTZ` | Server clock; stable list ordering |

Use composite primary key `(member_id, author_id)`, an index on `author_id`
for author-side cleanup/lookups, and `(member_id, created_at, author_id)` for
stable member-scoped pagination. Adding an existing follow and removing an
absent follow are no-ops.

### Recommendation — derived response, not persisted

The member's qualifying purchased book IDs come from `order::engagement`.
Catalog expands its existing `related_book` rows and returns only candidates
currently visible to that member. Exclude books already present in the
member's qualifying purchase history. Sort candidates by descending number
of distinct purchased books that point to them, then ascending minimum
configured related-book display order, then book UUID. If no candidates
remain, return the existing public `RECOMMENDED` curated items as a fallback.

No recommendation cache, profile inference, cross-member behavior, or
recommendation-history table is introduced.

## Relationships and access rules

```text
MemberAccount 1 ── * MemberBookAccessGrant * ── 1 Book
MemberAccount 1 ── * Review * ── 1 Book
MemberAccount 1 ── * WishlistEntry * ── 1 Book
MemberAccount 1 ── * FollowedWriter * ── 1 Author
MemberAccount 1 ── * CustomerOrder 1 ── * OrderLine
```

- Member identity is derived from the authenticated `MemberPrincipal`; no
  F-008 request accepts a member/owner ID.
- A public catalogue read returns `PUBLIC` books. A signed-in member may also
  see an `ENTITLEMENT_ONLY` book with an active explicit grant. A missing,
  expired, or foreign grant is treated as inaccessible and returns the shared
  not-found behavior for direct detail access.
- The public home section remains curated. The F-008 recommendation endpoint
  is separate and uses the curated `RECOMMENDED` data only as fallback.
- Review submission requires a qualifying purchase of that book by the same
  member. The plan proposes `CONFIRMED`, `SHIPPED`, and `DELIVERED` orders as
  qualifying paid states, excluding pending, expired, and cancelled orders.
  Returned-order eligibility is an open plan assumption.
- A zero-stock book remains in a member's wishlist with the existing
  availability indicator; resolution of a missing Catalog item must not fail
  the rest of the list. Physical deletion/archival is not an F-008 workflow.

## Migration and compatibility

- Add one forward-only `V10__personalisation_engagement.sql` after current V9.
- Add the book access-policy column with a `PUBLIC` default so existing
  catalogue searches, details, related titles, and curated home data remain
  unchanged.
- Create grant, review, wishlist, and followed-writer tables with named
  primary/foreign/check/unique constraints and indexes for foreign-key and
  ordered-list access paths.
- Keep `spring.jpa.hibernate.ddl-auto=validate` and
  `spring.jpa.open-in-view=false`; do not edit V1–V9.
- Verify fresh migration through V10 and upgrade from V9 using PostgreSQL 18
  Testcontainers. Rollback is application rollback with additive objects
  retained; do not run Flyway clean or drop member-generated data.
