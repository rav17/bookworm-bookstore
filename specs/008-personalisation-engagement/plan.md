# Implementation Plan: Personalisation & Engagement (F-008)

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-06 |
**Spec**: [spec.md](./spec.md)

**Input**: Approved F-008 scope from CAT-07, CAT-09, and ENG-01–03 in
`docs/solution-plan.md` section 7. The specification was approved for planning,
then re-approved after the public-versus-entitlement-only clarification.

**Plan status**: Approved for implementation. Deployment remains out of scope.

## Summary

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

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS.** This plan records no
constitution exception. The approved specification preceded planning; the
40-test brownfield baseline and its selector are documented in
[research.md](./research.md). The working tree was already dirty before this
planning work. No application code was changed.

| Principle | Result | Evidence / handling |
|---|---|---|
| I. Intent Before Implementation | PASS | The approved [specification](./spec.md) defines user stories, FRs, SCs, edge cases, and exclusions before application-code changes. |
| II. Evidence-Based Brownfield Changes | PASS | Inspected the constitution, engineering standards, root OpenAPI contract, Catalog and Order modules, security configuration, migration history, F-003/F-005 designs, tests, and Graphify results. The targeted baseline passed 40 tests; it is not represented as a full build. |
| III. Verifiable Outcomes | PASS | The [quickstart](./quickstart.md) maps acceptance behavior to contract, module, security, migration, and PostgreSQL checks. Only the baseline has been run; F-008 checks remain planned. |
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

## Design Decisions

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

## Public API Design

The feature contract excerpt is
[contracts/engagement.yaml](./contracts/engagement.yaml); the root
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

## Verification Plan

| Requirement / outcome | Planned verification |
|---|---|
| FR-001, FR-002, FR-009, SC-001, US1 | PostgreSQL integration tests with two members, distinct histories, same-history retries, no-history/no-match fallback, deterministic ranking, exclusion of purchased books, and no cross-member signal leakage. |
| FR-003, FR-004, FR-010, SC-002, US2 | Anonymous/public and authenticated catalogue tests for public default, active/expired/foreign grants, hidden restricted search/detail, related/home filtering, and unchanged F-003 results for existing public books. |
| FR-005, FR-006, SC-004, US3 | Eligibility tests for qualifying/non-qualifying order states; rating/text boundary validation; concurrent duplicate reviews; immediate visibility; accurate aggregate; no member identifiers in public output. |
| FR-007, FR-008, FR-009, FR-011, SC-003, US4 | Two-member wishlist/follow isolation, idempotent PUT/DELETE, stable paging, unavailable item handling, and continued retrieval of remaining entries. |
| Schema and compatibility | `PersonalisationMigrationTest` verifies V1–V10 from empty and an upgrade from V9; Hibernate schema validation; no edits to V1–V9. |
| API/security | OpenAPI parser/generator, contract conformance, 401/CSRF checks for member operations, 404 concealment for restricted resources, 403/409/400 review cases, and explicit optional-session semantics on public reads. |
| Constitution/module boundaries | Extend `ModuleBoundaryTest`; prove Engagement only uses `catalog::engagement`, `order::engagement`, `platform`, and `contract`; no cycles or entity/repository leakage. |
| Regression | Re-run the 40-test catalogue/member/order/contract/architecture selector documented in [research.md](./research.md), then run the full backend `clean verify`. |

The actual 40-test dependency baseline passed before F-008 work. All
F-008-specific selectors above are planned and have not yet been run.

## Open Risks and Decisions for Review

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

## Complexity Tracking

No constitution violations are proposed. The new Engagement module is
justified by separating member-oriented workflows from existing Catalog and
Order data owners. The Catalog and Order named interfaces avoid direct
repository/entity access and prevent a module cycle. No external service,
cache, or new runtime dependency is introduced.
