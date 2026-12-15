# Design Document

## Overview

Add backend recommendations, entitlement-aware catalogue reads, member book
reviews, wishlist, and writer-follow APIs without changing existing behavior
for public books or the F-003 curated home section. Use existing curated
`related_book` data for deterministic order-history recommendations, and
provide curated `RECOMMENDED` books as a separate fallback. Keep access policy
and grants in Catalog; place reviews and member lists in a new closed
Engagement module that consumes narrow named APIs from Catalog and Order.
Update the root OpenAPI contract first, add a forward-only PostgreSQL
migration, and verify security, module boundaries, and migration behavior
with the existing test conventions.

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-06 |
**Spec**: [spec.md](requirements.md)

**Input**: Approved F-008 scope from CAT-07, CAT-09, and ENG-01–03 in
`docs/solution-plan.md` section 7. The specification was approved for planning,
then re-approved after the public-versus-entitlement-only clarification.

**Plan status**: Approved for implementation. Deployment remains out of scope.

## Technical Context

**Language/Version**: Java 25; Spring Boot 4.1.3; Spring Security 7.x.

**Primary Dependencies**: Existing Spring MVC, Spring Security, Spring Data
JPA/JDBC, Flyway, Spring Modulith, OpenAPI Generator 7.28.0, and the project's
existing contract-conformance tests. No new runtime dependency is proposed.

**Storage**: PostgreSQL 18; add V10 Flyway migration; retain Hibernate
`ddl-auto: validate` and `open-in-view: false`.

**Testing**: Maven Wrapper, existing Spring test slices, JUnit, PostgreSQL 18
Testcontainers via the repository's Podman-compatible configuration,
OpenAPI validity/conformance checks, and Modulith boundary checks. No H2.

**Target Platform**: Existing Spring Boot backend and PostgreSQL database.
Customer-facing UI is F-009 and is not changed here.

**Project Type**: Contract-first REST API in the existing modular monolith.

**Performance Goals**: No latency, throughput, availability, or production
scale target is approved. Bound list responses to the existing maximum of 100
and use indexed member/book lookup paths.

**Constraints**: Preserve F-003 behavior for public books and keep its
`RECOMMENDED` home section curated and unchanged. Existing books default to
public; restricted books require an active explicit member grant. F-008
consumes but does not issue grants. Derive member identity from the session
principal. No UI, external recommendation service, moderation, review editing,
grant administration, new deployment unit, or new runtime dependency.

**Scale/Scope**: One capstone backend/database and the existing curated
catalogue. No production workload or multi-instance performance claim is
introduced.

## Project Structure

### Documentation (this feature)

```text
specs/008-personalisation-engagement/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── engagement.yaml
└── tasks.md              # Created only by /speckit-tasks after plan approval
```

### Source Code (repository root)

```text
api/openapi.yaml
backend/src/main/java/com/bookworm/
├── catalog/
│   ├── access/            # Book access policy and preconfigured grants
│   ├── engagement/        # Named API for visible summaries/recommendation data
│   ├── book/              # Existing search/detail/related reads filter visibility
│   └── home/              # Existing curated reads omit restricted books publicly
├── order/
│   └── engagement/        # Named API for member-scoped purchase signals
└── engagement/            # New closed module: reviews, wishlist, follows, recommendations
backend/src/main/resources/db/migration/
└── V10__personalisation_engagement.sql
backend/src/test/java/com/bookworm/
├── architecture/         # Extend module inventory and named-interface assertions
└── engagement/            # Focused unit, contract, security, and PostgreSQL tests
```

**Structure Decision**: Keep Catalog responsible for book visibility and
grant checks. Add a separate closed Engagement module for member-oriented
use cases. Engagement depends on named Catalog and Order interfaces; Catalog
does not depend on Engagement, avoiding a cycle because Order already depends
on Catalog. Update `ModuleBoundaryTest` for the new business area and
interfaces. The exact classes remain implementation work for
`/speckit-implement`.

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This plan records no
constitution exception. The approved specification preceded planning; the
40-test brownfield baseline and its selector are documented in
[research.md](#research). The working tree was already dirty before this
planning work. No application code was changed.

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | The approved [specification](requirements.md) defines user stories, FRs, SCs, edge cases, and exclusions before application-code changes. |
| II. Evidence-Based Brownfield Changes | PASS | Inspected the constitution, engineering standards, root OpenAPI contract, Catalog and Order modules, security configuration, migration history, F-003/F-005 designs, tests, and Graphify results. The targeted baseline passed 40 tests; it is not represented as a full build. |
| III. Verifiable Outcomes | PASS | The [quickstart](#testing-strategy) maps acceptance behavior to contract, module, security, migration, and PostgreSQL checks. Only the baseline has been run; F-008 checks remain planned. |
| IV. Bounded Exploration | N/A | This is bounded delivery planning, not an exploratory prototype. |
| V. Explicit Review and Scope Control | PASS — PLAN AWAITS REVIEW | The specification was approved twice, including after the entitlement visibility clarification. This plan is not yet approved; no task generation or implementation is authorized. |
| VI. Capstone Stack and Engineering Standards | PASS | Use Java 25, Spring Boot 4.1.3, PostgreSQL 18, OpenAPI 3.1.0, and the Maven Wrapper. Apply the mandatory AI-codegen checklist below. No new dependency or compliance mandate is introduced. |

### AI-codegen checklist — `docs/engineering-standards.md` §10

| Checklist obligation | Plan disposition |
|---|---|
| Trace work to requirement IDs and acceptance scenarios | The verification plan maps FR-001–FR-011, SC-001–SC-004, and all four user stories to focused assertions. |
| OpenAPI first; generated interfaces | Review `contracts/engagement.yaml`, merge operations/visibility rules into root `api/openapi.yaml`, then generate server interfaces before implementing controllers. |
| Package-by-feature, module boundaries, constructor injection | Add closed `engagement`; use `catalog::engagement` and `order::engagement` named APIs. Add no repository/entity imports across module boundaries. Use constructor injection. |
| DTOs at HTTP boundary; no JPA entities in controllers | Use generated request/response DTOs and internal projections; do not expose persistence entities. |
| Forward Flyway migration; validate schema; disable open-in-view | Add V10 only; never edit V1–V9. Retain `ddl-auto: validate` and `open-in-view: false`. |
| Money, lazy associations, and indexed foreign keys | F-008 introduces no monetary fields. Declare any JPA associations LAZY and index FK/query columns; explicit JDBC projections remain suitable where already used. |
| Database constraints enforce invariants | Add constraints for book access policy, grant validity/uniqueness, review rating and member/book uniqueness, and wishlist/follow uniqueness. |
| Deny-by-default security and ownership checks | Preserve `anyRequest().authenticated()`. Only explicitly public reads remain anonymous; restricted reads check a grant on each call. Every member-owned query derives its owner from `MemberPrincipal`. |
| Password hashing, generic auth failures, and auth throttling | N/A: F-008 adds no authentication, password, or login operation. |
| Client cannot set protected properties; server owns data | Requests contain only review rating/text or resource IDs. They cannot set member IDs, access policy, grants, roles, review visibility, or timestamps. |
| Order/payment idempotency and state machines | N/A: no order or payment mutation is added. Wishlist/follow operations use idempotent PUT/DELETE; review duplication is protected by a unique constraint. |
| Atomic stock updates and balance locking | N/A: F-008 reads order/catalogue data and does not change stock, money, points, or balances. |
| Never log/store PAN, CVV, passwords, tokens, or secrets | No such data is part of F-008. Review responses omit member identifiers and private profile fields. |
| Problem Details, CORS, and protected operational endpoints | Reuse shared RFC 9457 Problem responses, correlation IDs, current CORS, and operational endpoint settings; do not add a separate error envelope. |
| Dependency/supply-chain checks and no committed secrets | No dependency changes or secrets are proposed. Run the existing scan if implementation later changes dependencies. |
| Unit, slice, PostgreSQL tests; no H2 | Add focused unit/service, contract/security, and PostgreSQL Testcontainers coverage for the new behaviors and migrations. |
| Injected Clock, exact money, and clean code | Use injected `Clock` for grant windows and review/list timestamps. No money calculation is introduced. Avoid unexplained suppressions and commented-out code. |
| Record actual validation and checks not run | Record exact implementation test/build commands and results in tasks. The 40-test baseline is actual; all F-008 validation remains not run. |

## Complexity Tracking

No constitution violations are proposed. The new Engagement module is
justified by separating member-oriented workflows from existing Catalog and
Order data owners. The Catalog and Order named interfaces avoid direct
repository/entity access and prevent a module cycle. No external service,
cache, or new runtime dependency is introduced.

## Research

### F-008 Personalisation & Engagement: research

**Status**: Planning research complete; no application code changed.  
**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)

#### Brownfield baseline

The working branch is `main`. The worktree was already dirty before F-008
planning; this baseline ran against that current worktree, including the
existing F-007 changes. No application files were changed by this planning
work.

Run from `backend/`:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=CatalogueSearchIntegrationTest,CatalogueBookDetailIntegrationTest,CatalogueHomeIntegrationTest,OrderHistorySecurityTest,MemberSessionIntegrationTest,ContractValidityTest,ContractConformanceTest,ModuleBoundaryTest" test
```

**Observed**: `BUILD SUCCESS`; 40 tests, 0 failures, 0 errors, 0 skipped.
The selector covered public catalogue search/details/home, member sessions,
order-history security, OpenAPI validity/conformance, and module boundaries.
It did not verify F-008 behavior or constitute a full backend build.

#### Existing boundaries and reuse

- The root [OpenAPI contract](../../../api/openapi.yaml) is OpenAPI 3.1.0,
  generates Spring interfaces, and intentionally remains within the
  repository's verified 3.0-compatible subset.
- The [Catalog module](../../../backend/src/main/java/com/bookworm/catalog/package-info.java)
  owns book search, detail, related-book, and curated home reads. Existing
  public operations are explicitly allowed in
  [SecurityConfig](../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java).
  `BookSearchRepository`, `BookDetailRepository`, `RelatedBookRepository`, and
  `CatalogueHomeService` are the integration points for visibility filtering.
- The [Order module](../../../backend/src/main/java/com/bookworm/order/package-info.java)
  owns orders and immutable book-line snapshots. Its current lifecycle includes
  `PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`, `SHIPPED`, `DELIVERED`, and
  `CANCELLED`. `OrderQueryService` already derives the member from
  `MemberPrincipal`; any F-008 history read must use a narrow named API rather
  than Order repositories or entities.
- The existing [member principal](../../../backend/src/main/java/com/bookworm/platform/security/MemberPrincipal.java)
  contains the authenticated member UUID. `@EnableMethodSecurity` is already
  active, and member address services demonstrate service-layer authorization
  and owner-scoped repository queries.
- The existing `related_book` mapping and `RECOMMENDED` curated home section
  provide a bounded recommendation source and fallback. The F-003 display
  rating is curated static data, not a live review aggregate.
- `ModuleBoundaryTest` declares the exact current module set. A new
  `engagement` module requires an explicit addition to its module inventory
  and named-API assertions.

#### Decisions and rationale

##### D-1: Keep personalization separate from catalogue and order persistence

**Decision**: Add a closed `engagement` business module for recommendations,
reviews, wishlist, and writer-follow use cases. Keep book visibility policy
and member-to-book grants with Catalog, and expose narrow named interfaces
from Catalog and Order. Engagement consumes only those interfaces; it does not
read their repositories or entities.

**Rationale**: Catalog and Order already have owners and closed-module
boundaries. Order already depends on Catalog, so making Catalog depend on
Engagement to gate restricted books would create a cycle if Engagement also
consumed Catalog. Catalog-owned access checks plus an Engagement module that
depends on `catalog::engagement` and `order::engagement` keeps the dependency
graph acyclic.

**Alternatives considered**: Put all F-008 behavior in Catalog (mixes member
engagement with catalogue reads and cannot depend on Order without a cycle);
let Engagement query Catalog/Order repositories directly (violates module
boundaries); add an external recommendation service (unsupported by the scope
or scale requirements).

##### D-2: Preserve existing public books and gate only explicitly restricted ones

**Decision**: Add a `PUBLIC` / `ENTITLEMENT_ONLY` access policy to Book, with
existing books defaulting to `PUBLIC`. Catalog search and detail reads return
public books to everyone and additionally return entitlement-only books to an
authenticated member only when an active, preconfigured member-to-book grant
exists. Public related/home reads must not reveal entitlement-only books.
There is no grant issuance or administration API in F-008.

**Rationale**: This implements the approved clarification while preserving
F-003 behavior for all existing public books. An active grant is checked on
every request using the server's clock; the caller cannot supply an access
flag, owner, or role to bypass it.

**Alternatives considered**: Keep all book details public and use grants only
to filter a separate list (does not enforce the approved restricted-detail
rule); require grants for every existing book (breaks F-003 public browsing).

##### D-3: Use existing related-book data, not a new recommendation engine

**Decision**: Build candidates by expanding Catalog's curated `RELATED` links
from only the requesting member's qualifying purchased book IDs. Exclude
already-purchased or currently inaccessible books. Rank by the number of
distinct purchased books that point to a candidate, then by the lowest
configured related-book display order and book UUID. Bound the result list.
If there are no eligible candidates, return the existing `RECOMMENDED` home
section data as a fallback without changing that section.

**Rationale**: This is deterministic, testable, and uses the existing
curated relationship data. It requires no cross-member behavior, ML model,
new service, cache, or recommendation history table.

**Alternatives considered**: Collaborative filtering/ML or a third-party
recommendation service (unjustified by this capstone scope); persist generated
recommendation rows (unnecessary for request-time results); duplicate F-003's
curated section (risks changing its existing behavior).

##### D-4: Keep review records owner-scoped and public output non-identifying

**Decision**: Store one review per member/book with a database unique
constraint, a 1–5 rating constraint, and optional text limited to 100
characters. A duplicate submission is a conflict; F-008 does not add review
editing, deletion, or moderation. The public review response contains only
rating/text fields and an aggregate computed from current F-008 reviews; it
does not expose member IDs, usernames, or other private profile data.

**Rationale**: The database constraint protects the one-current-review
invariant under concurrent requests. The existing F-003 static display rating
remains unchanged; F-008's review aggregate is a separate response value
rather than an implicit rewrite of curated catalogue data.

**Plan-level interpretation to review**: Treat paid, non-cancelled order
states (`CONFIRMED`, `SHIPPED`, or `DELIVERED`) as a completed purchase.
`PENDING_PAYMENT`, `EXPIRED`, and `CANCELLED` do not qualify. A return does
not change the current order status, so a returned purchase remains eligible
under this interpretation. The specification does not settle this policy.

##### D-5: Use explicit join records and database constraints for member lists

**Decision**: Persist wishlist and followed-writer membership as explicit
member-owned rows with composite uniqueness, creation time, and indexed
reverse lookups. Add/remove uses idempotent `PUT`/`DELETE`; list queries always
derive the member from the session principal. Stale/unavailable items are
handled per row so one item does not fail the whole list.

**Rationale**: Explicit rows allow deterministic ordering and database
enforcement without loading large JPA `@ManyToMany` collections. PostgreSQL
constraints provide a race-safe uniqueness boundary.

##### D-6: Keep the runtime contract OpenAPI-first and reuse project controls

**Decision**: Add a feature contract excerpt, then reconcile its operations
into the root contract before implementation. Use generated interfaces,
explicit DTOs, shared Problem Details/correlation responses, session-cookie
security, CSRF on writes, request-boundary validation, bounded pagination,
and 404 responses for absent or inaccessible restricted resources.

**Rationale**: These are already established by F-003/F-005 and the
[engineering standards](../../../docs/engineering-standards.md). No runtime
dependency or UI change is needed; F-009 owns the screens.

#### Authoritative technical references

The references below were opened during planning on 2026-12-06. Where a
documentation URL redirects to a newer release line than this repository
uses, it supports the general design principle only; implementation must use
the versions resolved by the project's Boot 4.1.3 BOM and existing local
patterns.

| Source | Guidance applied | Version/scope caveat |
|---|---|---|
| [Spring Security 7.0 method security](https://docs.spring.io/spring-security/reference/7.0/servlet/authorization/method-security.html) | Method authorization can be enforced on Spring-managed service methods; `@EnableMethodSecurity` activates it and the starter does not enable it by default. | Page redirected to current stable 7.2.0. The repository already enables method security; verify exact APIs against the resolved 7.x dependency when coding. |
| [OWASP API1:2023 Broken Object Level Authorization](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/) | Every operation using a client-visible object ID needs an object-level permission check; UUIDs do not replace authorization. | General API security guidance, applied to this system's own-member resources. |
| [Spring Data JPA projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html) | Use narrow read models for response data instead of exposing/materializing full entities where not needed. | Repository uses JDBC projections in several catalogue queries; reuse local patterns as appropriate. |
| [Spring Framework `@Transactional`](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) | Put transaction semantics on Spring-managed services and distinguish read-only queries from mutations. | The page references a newer Framework line; the local service patterns are authoritative for implementation details. |
| [PostgreSQL 18 constraints](https://www.postgresql.org/docs/18/ddl-constraints.html) | Use `NOT NULL`, `CHECK`, `UNIQUE`, and foreign keys to enforce invariants at the database boundary. | PostgreSQL 18 matches the repository database target. |
| [OpenAPI 3.1.1](https://spec.openapis.org/oas/v3.1.1.html) | Treat the contract as a language-neutral interface description usable by code generators and contract tests. | The repository is pinned to 3.1.0 and restricts itself to its verified 3.0-compatible subset. |
| [Spring Boot database initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html) | Prefer one schema-initialization mechanism; retain Flyway as the schema owner and Hibernate validation. | Current Boot documentation may be newer than 4.1.3; the repository's existing Flyway configuration governs. |
| [Spring Boot Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html) | Use container-backed integration tests for database-dependent behavior. | The page redirects to a newer Boot line; use the repository's existing PostgreSQL 18 Testcontainers/Podman harness. |

No external source prescribes this bookstore's recommendation ranking, review
eligibility, or display-rating semantics. Those are product/design decisions,
not vendor best practices. No production performance target, scale, or
availability target is introduced.

## Data Models

### F-008 Personalisation & Engagement: data model

**Status**: Design proposal; no migration or application code created.  
**Spec**: [spec.md](requirements.md) | **Plan**: [plan.md](design.md)

#### Ownership

| Data | Owning module | Persistence/API boundary |
|---|---|---|
| Book access policy and member-to-book grants | Catalog | Catalog-owned records; no F-008 grant-issuance endpoint |
| Order purchase signals | Order | Narrow `order::engagement` API returns only the requesting member's qualifying book IDs and purchase eligibility |
| Reviews, wishlist, writer follows, recommendations | Engagement | New closed `engagement` module; uses only named Catalog/Order APIs and `MemberPrincipal` |
| Book, writer, and current availability summaries | Catalog | Narrow `catalog::engagement` API; no Catalog JPA entities cross the boundary |

Foreign keys may connect these tables to `member_account`, `book`, and
`author` for integrity, but Engagement does not import their entities or
repositories.

#### Entities

##### Book access policy — Catalog-owned

| Field | Type | Rule |
|---|---|---|
| `access_policy` | `VARCHAR(24)` | `PUBLIC` or `ENTITLEMENT_ONLY`; migration defaults existing books to `PUBLIC` |

The policy is not client-writable. There is no F-008 administration or
publication workflow for changing it.

##### Member book access grant — Catalog-owned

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

##### Review — Engagement-owned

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

##### Wishlist entry — Engagement-owned

| Field | Type | Rule |
|---|---|---|
| `member_id` | UUID | FK to the owning member |
| `book_id` | UUID | FK to a book |
| `created_at` | `TIMESTAMPTZ` | Server clock; stable list ordering |

Use composite primary key `(member_id, book_id)`, an index on `book_id` for
book-side cleanup/lookups, and `(member_id, created_at, book_id)` for stable
member-scoped pagination. Adding an existing entry and removing an absent
entry are no-ops.

##### Followed writer — Engagement-owned

| Field | Type | Rule |
|---|---|---|
| `member_id` | UUID | FK to the owning member |
| `author_id` | UUID | FK to the Catalog author/writer |
| `created_at` | `TIMESTAMPTZ` | Server clock; stable list ordering |

Use composite primary key `(member_id, author_id)`, an index on `author_id`
for author-side cleanup/lookups, and `(member_id, created_at, author_id)` for
stable member-scoped pagination. Adding an existing follow and removing an
absent follow are no-ops.

##### Recommendation — derived response, not persisted

The member's qualifying purchased book IDs come from `order::engagement`.
Catalog expands its existing `related_book` rows and returns only candidates
currently visible to that member. Exclude books already present in the
member's qualifying purchase history. Sort candidates by descending number
of distinct purchased books that point to them, then ascending minimum
configured related-book display order, then book UUID. If no candidates
remain, return the existing public `RECOMMENDED` curated items as a fallback.

No recommendation cache, profile inference, cross-member behavior, or
recommendation-history table is introduced.

#### Relationships and access rules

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

#### Migration and compatibility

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

## Interfaces

### specs/008-personalisation-engagement/contracts/engagement.yaml

Referenced by path only: 482 lines, over the 200-line limit.

## Testing Strategy

### Verification Plan

| Requirement / outcome | Planned verification |
|---|---|
| FR-001, FR-002, FR-009, SC-001, US1 | PostgreSQL integration tests with two members, distinct histories, same-history retries, no-history/no-match fallback, deterministic ranking, exclusion of purchased books, and no cross-member signal leakage. |
| FR-003, FR-004, FR-010, SC-002, US2 | Anonymous/public and authenticated catalogue tests for public default, active/expired/foreign grants, hidden restricted search/detail, related/home filtering, and unchanged F-003 results for existing public books. |
| FR-005, FR-006, SC-004, US3 | Eligibility tests for qualifying/non-qualifying order states; rating/text boundary validation; concurrent duplicate reviews; immediate visibility; accurate aggregate; no member identifiers in public output. |
| FR-007, FR-008, FR-009, FR-011, SC-003, US4 | Two-member wishlist/follow isolation, idempotent PUT/DELETE, stable paging, unavailable item handling, and continued retrieval of remaining entries. |
| Schema and compatibility | `PersonalisationMigrationTest` verifies V1–V10 from empty and an upgrade from V9; Hibernate schema validation; no edits to V1–V9. |
| API/security | OpenAPI parser/generator, contract conformance, 401/CSRF checks for member operations, 404 concealment for restricted resources, 403/409/400 review cases, and explicit optional-session semantics on public reads. |
| Constitution/module boundaries | Extend `ModuleBoundaryTest`; prove Engagement only uses `catalog::engagement`, `order::engagement`, `platform`, and `contract`; no cycles or entity/repository leakage. |
| Regression | Re-run the 40-test catalogue/member/order/contract/architecture selector documented in [research.md](#research), then run the full backend `clean verify`. |

The actual 40-test dependency baseline passed before F-008 work. All
F-008-specific selectors above are planned and have not yet been run.

### F-008 Personalisation & Engagement: validation guide

**Status**: Implementation checks and results are tracked in [tasks.md](tasks.md).  
**Plan**: [plan.md](design.md) | **Data model**: [data-model.md](#data-models)

#### Prerequisites

- Java 25 and the repository Maven Wrapper.
- PostgreSQL 18 Testcontainers using the existing Podman-compatible setup
  documented in [runbook.md](../../../docs/runbook.md).
- Run commands from `backend/`. Keep test output local; do not share raw
  Surefire reports without the repository's privacy review.

#### Focused acceptance checks

After implementation, run from `backend/`:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=EntitlementAccessIntegrationTest,EngagementRecommendationIntegrationTest,EngagementReviewIntegrationTest,EngagementWishlistIntegrationTest,EngagementWriterFollowIntegrationTest,PersonalisationMigrationTest,ContractValidityTest,ContractConformanceTest,ModuleBoundaryTest" test
```

Expected: contract generation/validation succeeds; all selected tests pass
with zero failures, errors, or skips. Tests should use PostgreSQL 18 rather
than H2.

The focused scenarios must prove:

- Existing public books retain F-003 search/detail behavior; an
  entitlement-only book is absent from public search, related, and home
  results, and direct access without a valid grant returns the shared
  not-found response.
- A member with an active grant can browse/read the restricted book; missing,
  expired, and another member's grants do not authorize it.
- Recommendations use only the requester's qualifying order history, are
  deterministically ranked, exclude already-purchased/inaccessible books,
  and fall back to the existing `RECOMMENDED` section without modifying it.
- Review submission rejects non-purchasers, cancelled/expired/unpaid orders,
  invalid ratings, overlong text, and duplicate member/book reviews. Accepted
  reviews appear in the public review projection without member identifiers.
- Wishlist and writer-follow reads/writes are isolated by member; repeated
  PUT/DELETE operations are idempotent and a missing list item does not fail
  other entries.
- A fresh migration through V10 and an upgrade from V9 both validate against
  Hibernate mappings. The module-boundary test accepts only the new named
  Catalog/Order interfaces.

#### Full backend verification

After focused checks pass, run:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Expected: full backend tests, generated API interfaces, migration checks,
contract checks, and architecture tests pass. Record the actual command,
result, and any unrun checks in `tasks.md` during implementation; do not mark
this planned guide as executed beforehand.

#### Planning baseline already run

The [research record](#research) contains the actual 40-test dependency
baseline. That run does not verify F-008 behavior and is not a substitute for
the post-implementation checks above.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Personalisation & Engagement

**Purpose**: Validate specification completeness and quality before proceeding to planning  
**Created**: 2026-12-06  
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
- [x] Scope is clearly bounded to the F-008 roadmap items
- [x] Dependencies and assumptions are identified

##### Feature Readiness

- [x] All functional requirements have clear acceptance criteria; entitlement,
  recommendation fallback, and review policies are recorded in Clarifications.
- [x] User scenarios cover the primary roadmap capabilities
- [x] Success criteria are verifiable without implementation details
- [x] No implementation details leak into the specification

##### Notes

- The specification policy questions are resolved in `spec.md` Clarifications
  and integrated into the requirements. The proposed completed-purchase status
  and review-aggregate relationship remain plan decisions for review before
  task generation.

## Unmapped Content

### Design Decisions

1. **Module ownership and calls**: Catalog owns `BookAccessPolicy` and
   `MemberBookAccessGrant`; Engagement owns `Review`, `WishlistEntry`, and
   `FollowedWriter`. A narrow `catalog::engagement` API returns only visible
   summaries, related candidates, and curated fallback data. A narrow
   `order::engagement` API returns only the requesting member's qualifying
   purchased book IDs and purchase eligibility. Engagement never accesses
   Catalog/Order persistence directly.
2. **Access policy**: Add `PUBLIC` / `ENTITLEMENT_ONLY` to `book`, default
   existing records to `PUBLIC`, and keep grant provisioning outside F-008.
   The existing public search/detail operations remain anonymous-capable;
   they return public books to visitors and include restricted books only for
   a member with an active explicit grant. Hide absent and unauthorized
   restricted details with the same 404 response. Filter restricted books
   from public related/home results as well. F-009's React screens are not
   part of this plan.
3. **Order-history eligibility and recommendations**: Read purchased book
   IDs through the Order named API, scoped by authenticated member. The plan
   proposes `CONFIRMED`, `SHIPPED`, and `DELIVERED` orders as paid/eligible;
   exclude `PENDING_PAYMENT`, `EXPIRED`, and `CANCELLED`. Expand the existing
   `RELATED` links, exclude already-purchased and inaccessible candidates,
   and rank by distinct matching purchases, configured display order, then
   UUID. Cap results at 100. If no eligible candidate remains, use curated
   `RECOMMENDED` books without changing the existing F-003 home section.
4. **Review policy**: Require a qualifying purchase, a rating from 1 through
   5, and optional text of at most 100 characters. Accept one current review
   per member/book; concurrent duplicate submissions are rejected by the
   database unique constraint and mapped to the shared conflict response.
   There is no edit, delete, or moderation flow. Public review projections
   omit member identifiers. Compute the current review aggregate from the
   F-008 table and keep F-003's curated `display_rating` unchanged.
5. **Member lists**: Use explicit join rows for wishlist and followed writers.
   List APIs are member-scoped, bounded (default 20, maximum 100), and ordered
   deterministically by saved time then UUID. PUT/DELETE are idempotent.
   Missing/unavailable Catalog items must not fail the remaining list.
6. **Persistence and time**: Add V10 after V9 with named constraints and
   foreign-key/query-path indexes. Use PostgreSQL `CHECK`/`UNIQUE` constraints
   as the final invariants, validate request data at the HTTP boundary, and
   use the injected UTC `Clock` for grant-window checks and timestamps. Do
   not introduce JPA `@ManyToMany` collections or mutable cross-module
   entities.
7. **API and errors**: Reconcile `contracts/engagement.yaml` into the root
   contract before implementation. Use generated interfaces and explicit
   DTOs. Public-book review reads permit anonymous callers; restricted-book
   review reads require an active grant. State-changing endpoints require
   the existing CSRF pair. Reuse shared 400/401/404/409 Problem responses and
   correlation headers. Bound recommendation, review, wishlist, and writer
   list responses.
8. **Operational scope**: No external recommendation provider, cache,
   scheduled job, grant issuance, admin tool, import workflow, customer UI,
   new runtime dependency, or AWS/deployment work is added.

### Public API Design

The feature contract excerpt is
[contracts/engagement.yaml](#interfaces); the root
`api/openapi.yaml` remains the only runtime source of truth.

| Operation | Access | Behavior |
|---|---|---|
| `GET /api/v1/books` and `GET /api/v1/books/{bookId}` | Optional session | Public books remain anonymous; entitlement-only books require an active grant. |
| `GET /api/v1/members/me/recommendations` | Member session | Requester's order-history candidates or the curated fallback. |
| `GET /api/v1/books/{bookId}/reviews` | Optional session | Public review summary/list for a visible book; no member identity in output. |
| `POST /api/v1/books/{bookId}/reviews` | Member session + CSRF | One purchase-eligible review; duplicate member/book submission conflicts. |
| `GET /api/v1/members/me/wishlist` | Member session | Paged books owned by the caller. |
| `PUT/DELETE /api/v1/members/me/wishlist/{bookId}` | Member session + CSRF for PUT/DELETE | Add/remove only the caller's entry; both methods are idempotent. |
| `GET /api/v1/members/me/writers` | Member session | Paged followed writer summaries owned by the caller. |
| `PUT/DELETE /api/v1/members/me/writers/{writerId}` | Member session + CSRF for PUT/DELETE | Follow/unfollow only the caller's entry; both methods are idempotent. |

The server derives the member from `MemberPrincipal`. Request DTOs never
accept owner, role, access policy, entitlement grant, or review-visibility
fields. OpenAPI optional-session security and the public-operation allowlist
must be checked by the existing contract tests when the excerpt is merged.

### Open Risks and Decisions for Review

- **Completed purchase semantics**: the specification does not identify which
  Order status qualifies. The plan proposes `CONFIRMED`, `SHIPPED`, and
  `DELIVERED`, excluding pending/expired/cancelled; a returned order remains
  eligible because returns do not change the order status. Confirm or revise
  before implementation.
- **Review aggregate vs curated rating**: F-003 has a static `display_rating`.
  This plan keeps that value unchanged and exposes a separate F-008 review
  aggregate. F-009 must present these distinctly; approve this separation or
  update the specification before implementation.
- **Grant provisioning**: F-008 intentionally adds no grant-issuance or
  administration workflow. A controlled source for preconfigured grants is
  outside this feature and must exist before restricted books can be granted
  in an operational environment.
- **Content delivery**: the current Catalog model has no downloadable
  e-book-content asset. This plan gates catalogue detail visibility only;
  actual file/content delivery requires a separately specified boundary.
- **Roadmap priority**: all F-008 items are Could and not ordered against one
  another. This plan gives the draft stories equal P2 priority but does not
  change roadmap sequencing.
- **No operational targets**: no throughput, availability, recommendation
  quality, moderation, or retention target is approved; the plan does not
  invent one.
