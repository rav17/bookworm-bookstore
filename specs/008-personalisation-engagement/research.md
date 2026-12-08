# F-008 Personalisation & Engagement: research

**Status**: Planning research complete; no application code changed.  
**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

## Brownfield baseline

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

## Existing boundaries and reuse

- The root [OpenAPI contract](../../api/openapi.yaml) is OpenAPI 3.1.0,
  generates Spring interfaces, and intentionally remains within the
  repository's verified 3.0-compatible subset.
- The [Catalog module](../../backend/src/main/java/com/bookworm/catalog/package-info.java)
  owns book search, detail, related-book, and curated home reads. Existing
  public operations are explicitly allowed in
  [SecurityConfig](../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java).
  `BookSearchRepository`, `BookDetailRepository`, `RelatedBookRepository`, and
  `CatalogueHomeService` are the integration points for visibility filtering.
- The [Order module](../../backend/src/main/java/com/bookworm/order/package-info.java)
  owns orders and immutable book-line snapshots. Its current lifecycle includes
  `PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`, `SHIPPED`, `DELIVERED`, and
  `CANCELLED`. `OrderQueryService` already derives the member from
  `MemberPrincipal`; any F-008 history read must use a narrow named API rather
  than Order repositories or entities.
- The existing [member principal](../../backend/src/main/java/com/bookworm/platform/security/MemberPrincipal.java)
  contains the authenticated member UUID. `@EnableMethodSecurity` is already
  active, and member address services demonstrate service-layer authorization
  and owner-scoped repository queries.
- The existing `related_book` mapping and `RECOMMENDED` curated home section
  provide a bounded recommendation source and fallback. The F-003 display
  rating is curated static data, not a live review aggregate.
- `ModuleBoundaryTest` declares the exact current module set. A new
  `engagement` module requires an explicit addition to its module inventory
  and named-API assertions.

## Decisions and rationale

### D-1: Keep personalization separate from catalogue and order persistence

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

### D-2: Preserve existing public books and gate only explicitly restricted ones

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

### D-3: Use existing related-book data, not a new recommendation engine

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

### D-4: Keep review records owner-scoped and public output non-identifying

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

### D-5: Use explicit join records and database constraints for member lists

**Decision**: Persist wishlist and followed-writer membership as explicit
member-owned rows with composite uniqueness, creation time, and indexed
reverse lookups. Add/remove uses idempotent `PUT`/`DELETE`; list queries always
derive the member from the session principal. Stale/unavailable items are
handled per row so one item does not fail the whole list.

**Rationale**: Explicit rows allow deterministic ordering and database
enforcement without loading large JPA `@ManyToMany` collections. PostgreSQL
constraints provide a race-safe uniqueness boundary.

### D-6: Keep the runtime contract OpenAPI-first and reuse project controls

**Decision**: Add a feature contract excerpt, then reconcile its operations
into the root contract before implementation. Use generated interfaces,
explicit DTOs, shared Problem Details/correlation responses, session-cookie
security, CSRF on writes, request-boundary validation, bounded pagination,
and 404 responses for absent or inaccessible restricted resources.

**Rationale**: These are already established by F-003/F-005 and the
[engineering standards](../../docs/engineering-standards.md). No runtime
dependency or UI change is needed; F-009 owns the screens.

## Authoritative technical references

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
