# Design Document

## Overview

Implement a server-owned, session-scoped guest basket and a persistent member basket, then calculate an itemised current-price preview from catalogue offers and configurable demo pricing rules. Sign-in merges guest selections once without silently discarding quantities. Coupon and points choices are previews; this feature does not place orders or consume benefits. Expose the behavior through the contract-first OpenAPI API, keep ownership and totals server-derived, and verify database and session behavior against PostgreSQL Testcontainers.

**Branch**: `004-cart-pricing` (directory selection only; workspace remains on `main`) | **Date**: 2026-12-04 | **Spec**: [spec.md](requirements.md)

**Input**: Approved F-004 requirements in [spec.md](requirements.md); the project roadmap and [standards](../../../docs/engineering-standards.md).

## Technical Context

**Language/Version**: Java 25.0.5.1; Spring Boot 4.1.x (constitution-mandated)  
**Primary Dependencies**: Existing Spring MVC, Spring Security 7, Spring Data JPA/Hibernate 7, OpenAPI Generator, Flyway, Spring Modulith, PostgreSQL JDBC, and Caffeine; no new dependencies proposed.  
**Storage**: PostgreSQL 18 for member carts, offers, and balances; current guest selections live in the server-side `HttpSession`. All money is INR `NUMERIC`/`BigDecimal`.  
**Testing**: JUnit 5, Mockito, Spring MVC security tests, PostgreSQL 18 Testcontainers via Podman; OpenAPI validity/drift/conformance and module-boundary tests. No H2.  
**Target Platform**: Existing Spring Boot backend; locally runnable on Windows and other supported Java 25 environments. No deployment topology change.  
**Project Type**: Existing modular monolith and OpenAPI 3.1 contract-first web API; no React UI in F-004.  
**Performance Goals**: No cart latency/throughput objective is approved. Avoid repeated queries per line; validate bounded request payloads and coupon attempts.  
**Constraints**: Preserve F-002 session/CSRF behavior and F-003 public price/availability contracts; derive identity from the authenticated principal or current server session; compute prices on the server; session fixation defense; append-only Flyway migration; no stock reservation, order, payment, PAN/CVV, new coupon administration, points earning, shipping service, or checkout UI.

## Project Structure

### Documentation (this feature)

```text
specs/004-cart-pricing/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── cart.openapi.yaml
└── tasks.md                     # Created only by /speckit-tasks
```

### Source Code (repository root)

```text
api/openapi.yaml                         # Canonical cart routes and schemas
backend/src/main/java/com/bookworm/
├── cart/                                # New closed module: web, service, model, persistence
├── catalog/                             # Internal cart-offer read projection; format delivery class
├── member/web/AuthenticationController.java  # Sign-in transfer seam
└── platform/security/SecurityConfig.java      # Explicit cart endpoint policy
backend/src/main/resources/
├── application.yml                      # Bound configurable demo pricing/rate-limit defaults
└── db/migration/V5__cart_pricing.sql    # Additive cart schema and format delivery class
backend/src/test/java/com/bookworm/
├── cart/                                # Unit, MVC/security, PostgreSQL integration tests
├── catalog/                             # Delivery-class migration/projection regression
├── member/                              # Session fixation and one-time merge regression
└── platform/                            # Module boundary and contract checks
```

**Structure Decision**: Extend the existing single backend and root OpenAPI contract. The repository currently has no cart implementation; `order` is only an empty module declaration. The architecture changes are limited to the explicit Cart↔Catalog and Member→Cart seams above. No UI, external service, database, or second deployable is added.

After implementation review and the architecture-diagrams workflow's approval checkpoint, update only affected current-state views and the index under `docs/architecture/solution/current/`; do not create or edit diagrams before that checkpoint.

## Constitution Check

**Initial gate (before research): PASS.** This brownfield plan follows an approved specification and preserves existing member and catalogue behavior. It uses only the constitution's mandated stack, contract-first API, package-by-feature architecture, service-owned transactions, `BigDecimal`, new additive migrations, explicit ownership, deny-by-default access policy, no client-authoritative totals, and focused verifiable tests. No performance target or hosting platform is invented.

**AI-codegen checklist — design commitments**

| Checklist obligation | Plan decision |
|---|---|
| Requirement-linked, reviewed OpenAPI first | Extend root `api/openapi.yaml` from the reviewed [F-004 cart contract proposal](#interfaces) before controllers; generated server types, drift and response conformance remain gates. |
| Package-by-feature; constructor injection; module boundaries | Add a closed `cart` module with controller/service/repository/entities. Cart calls the Catalog's public read API, never its entities/repositories. Member invokes a narrow public Cart transfer API on successful custom sign-in; encode only this explicit `member -> cart` dependency and `cart -> catalog`. |
| Explicit edge DTOs; no entity exposure | Generated cart request/response DTOs contain format IDs, desired quantities, codes and derived prices only. No member/cart owner, stock quantity, price, balance, or total is writable from a request. |
| Additive schema and constraints | Add V5 `cart_pricing` migration; do not edit V1–V4. Use FK/unique/check constraints, index FK columns, make every JPA association lazy, and keep Hibernate `ddl-auto=validate`, `open-in-view=false`. |
| Money, ownership and totals | Store INR amounts as `NUMERIC`; use `BigDecimal` with explicit scale/rounding and never `double`; obtain eligibility time from an injected `Clock`. Resolve owner only from the session or principal. Recompute catalogue prices and all totals server-side. |
| Security and concurrency | Permit only the intended guest/member cart routes while keeping CSRF, then enforce ownership within the use case. Use optimistic cart versioning for concurrent writes. Treat cart-time stock as advisory; order placement must recheck and reserve stock later. Rate-limit coupon application and return safe Problem Details. |
| No order/payment credentials or secrets | No order/payment module calls, no PAN/CVV fields or logs, and no secret/config values committed. Coupon and points use are previews only; positive member points are fixtures until an approved points-issuance feature exists. |
| Verification evidence | Test pricing rules, merge/replay, ownership/CSRF, stale stock, module boundaries, migrations against PostgreSQL 18, and API responses. Record commands actually run and mark all unrun checks. |

**Gate after design: PASS WITH RECORDED FOLLOW-UP.** The artifact design retains those invariants. F-004 creates no points-issuance flow: absent a points-earning or granting feature, accounts default to zero and nonzero balances are test fixtures. An approved later requirement must establish how users receive points before a positive production balance is promised. This is a bounded dependency, not an unreviewed bonus feature.

## Complexity Tracking

No constitution violation or new dependency is proposed. The guest-session/member-database split is the least-complex design that meets the distinct guest expiry and persistent member requirements. The one additive Catalog format classification is required because the existing format model cannot distinguish physical shipping from digital delivery without a brittle format-code guess.

## Research

### Cart & Pricing: pre-plan research and baseline

**Date**: 2026-12-04. The baseline predates F-004 implementation; plan approval is a separate gate.

- The [requirements register and delivery roadmap](../../../docs/solution-plan.md) assign CRT-01 to CRT-05 to F-004. The local brief's slide text mentions the basket (slides 3, 7) and gift points (slides 3, 8). The amounts and inconsistent payment total are documented in roadmap observations O-2/O-3; they are not a general tax rule.
- The [catalogue migration](../../../backend/src/main/resources/db/migration/V3__catalogue.sql) records price per format and stock per book. [Member sign-in and logout](../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) use the existing session lifecycle. The [order module](../../../backend/src/main/java/com/bookworm/order/package-info.java) is a declaration; the [canonical contract](../../../api/openapi.yaml) has no cart operation. The [engineering standards](../../../docs/engineering-standards.md) require owner checks and server-computed totals. No proposal here changes the current architecture baseline.
- **Command actually run** from `backend/`: `.\mvnw.cmd -B -ntp -o "-Dtest=CatalogueBookDetailIntegrationTest,MemberSessionIntegrationTest,ContractValidityTest" test`.
- **Result:** `BUILD SUCCESS`. Catalogue detail: 4; member sessions: 6; contract validity: 5. Total: 15 tests, 0 failures, 0 errors, 0 skipped. No failure observed in this focused baseline. The full suite was not rerun; these are tests of existing dependencies, not of cart functionality.

#### Requirements decisions

On 2026-12-04 the user delegated the choice of guest transfer, demo pricing, and benefit handling. These decisions resolve open requirements; they are not approval of a plan or evidence of behavior already built.

| Decision | Rationale and alternative not selected |
|---|---|
| Merge once on sign-in and flag excess quantities. | Preserves both baskets and distinguishes what the shopper wanted from what is currently available. Silently capping to stock loses intent; keeping separate baskets makes the shopper reconstruct the order. |
| Configurable demo tax of 12.2%, rounded half up to whole rupees on the basket subtotal; INR 40 physical delivery through INR 499, free above. | Produces the example without special-casing either book. Digital-only and empty baskets have nothing to ship. Treating INR 62 as a fixture with no general rule would not let a shopper predict other totals. |
| One member coupon, then optional whole points at INR 1 each; both are previews until order placement. | A member can see the final amount without losing benefits on an abandoned cart. Making coupon and points mutually exclusive or consuming them at preview would prevent that journey. |

The user separately delegated the points-source decision during planning. This design therefore treats absent balances as zero and allows only tests to set a positive balance. There is no points-earning or granting endpoint in F-004.

#### Brownfield design findings

- **Existing custom sign-in is security-sensitive.** [`AuthenticationController`](../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) manually authenticates, invokes the configured `SessionAuthenticationStrategy`, creates a `SecurityContext`, and explicitly saves it through `SecurityContextRepository`. [`SecurityConfig`](../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java) configures `SessionFixationProtectionStrategy`. The cart transfer belongs only on the successful-authentication path. The exact guest-attribute behavior across this strategy must be tested with the real Spring Security integration; the plan does not assume an HTTP session ID or client cart identifier is stable.
- **Cart and catalog are currently separate closed modules.** [`catalog/package-info.java`](../../../backend/src/main/java/com/bookworm/catalog/package-info.java) declares a closed module. F-004 adds a public catalog read projection and explicit module dependencies, not access to `BookFormat`, `BookStock`, or catalog repositories from the Cart module. `order/package-info.java` is currently only a marker; no order behavior or API exists.
- **Physical/digital delivery cannot be inferred safely from current catalogue fields.** [`book_format`](../../../backend/src/main/resources/db/migration/V3__catalogue.sql) stores format code, price and currency, while [the catalogue data model](../../../specs/003-catalogue-discovery/data-model.md) defines no delivery class. The V4 sample vocabulary includes EBOOK, PAPERBACK and HARDCOVER. F-004 therefore needs an additive classification with an explicit digital EBOOK value and a physical default, exposed only by a Catalog-owned internal projection.
- **No points or coupon ledger exists.** The current repository search found no cart, coupon-redemption or gift-points code. F-004 introduces only the minimum balance/offer reads needed for previews and a durable one-use redemption uniqueness boundary for future order placement; it does not grant, accrue or consume points, manage coupons, place orders, reserve stock or charge payments.

#### Technology and security research

The implementation stack below is fixed by the approved [constitution](../../../.specify/memory/constitution.md) and existing app. The existing [engineering standards](../../../docs/engineering-standards.md) apply; the official pages below were read to validate the plan's directly relevant claims.

| Topic | Decision / claim | Sources |
|---|---|---|
| Custom login and session | Use the existing authentication endpoint's `SessionAuthenticationStrategy` and explicit `SecurityContextRepository.saveContext`; call the cart transfer only after successful authentication. Keep the opaque guest state in the server session, and prove transfer behavior with integration tests instead of relying on a client-visible session identifier. Spring Security documents that custom authentication mechanisms must invoke the strategy and save the context. The exact session-attribute migration behavior remains a test obligation. | [Spring Security session management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html); [existing controller](../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) |
| Transactions and concurrency | Put the whole member-cart read/validate/write inside a service transaction. Use an optimistic aggregate version and return conflict on concurrent writes. Do not rely on a read of stock during cart editing to reserve inventory: PostgreSQL Read Committed gives each command a fresh snapshot, and cart must not decrement stock. F-005 must recheck and reserve atomically. | [Spring `@Transactional`](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html); [Spring Data JPA locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html); [PostgreSQL 18 transaction isolation](https://www.postgresql.org/docs/18/transaction-iso.html) |
| Database invariants | Keep line uniqueness, positive quantity, valid discount fields, member ownership FKs, and nonnegative balances enforced in PostgreSQL as well as validated at the API/service boundary. | [PostgreSQL 18 constraints](https://www.postgresql.org/docs/18/ddl-constraints.html) |
| Pricing and ownership | Accept only selected format IDs, desired quantities, coupon codes and selected whole points. Resolve format price, member identity, coupon terms and available points on the server for every request. Never accept client totals or owner IDs. | [OWASP Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) |
| Sensitive flow abuse | Coupon checks can be automated business-flow abuse; add a bounded per-member limit for failed attempts and test 429 behavior. The five-per-15-minute setting reuses the scale of the existing sign-in limiter but remains configurable; OWASP does not prescribe that numeric threshold. | [OWASP API6:2023](https://api-security.owasp.org/editions/2023/en/0xa6-unrestricted-access-to-sensitive-business-flows/); [existing Caffeine sign-in limiter](../../../backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java) |
| Object authorization | Derive the target cart from the authenticated principal or server session, never a request-supplied owner or cart ID; every member operation is scoped to the current account. | [OWASP API1:2023](https://api-security.owasp.org/editions/2023/en/0xa1-broken-object-level-authorization/); [Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) |

**Research limits:** The linked Spring Security reference confirms custom session strategy and explicit-save requirements but the session-fixation/attribute migration details were not used as a correctness guarantee. Spring Data's cited page documents lock metadata but not every `@Version` behavior. The optimistic-conflict mapping and actual guest merge rely on focused repository tests. OWASP provides abuse/ownership principles, not the chosen coupon limit or project pricing rules. No Spring Boot 4.1-specific cart implementation recipe is needed: the feature uses the project's existing dependencies and Java/Spring patterns.

#### Implementation decisions

These decisions were made while implementing approved tasks T015 and T021. Each stays within the approved plan. None was separately approved; review them with the F-004 implementation.

The subsequent US3 stale-coupon decision below was explicitly approved by the user; it is not covered by the preceding no-separate-approval statement.

| Decision | Rationale and alternative not selected |
|---|---|
| Set `spring.jackson.deserialization.accept-float-as-int: false` globally in `application.yml`. | `CartControllerTest` showed Jackson 3.1.8 truncating `{"quantity":1.5}` to 1 and passing it to the service. A shopper would get one copy without an error. Disabling the feature makes the request `400 MALFORMED_REQUEST`. The contract's only integer request-body fields are cart `quantity` and `points`, which must both be whole. Query and path parameters do not use Jackson. A per-field deserializer was not selected because it would duplicate the contract rule for each new integer field. |
| Until T026/T032, the generated coupon and points operations in `CartController` throw, so callers receive the generic `500 INTERNAL_ERROR`. | The generated `CartApi` has no default methods, so the controller must implement all seven operations. Failing closed avoids reporting a benefit that was not applied. A false success response and a `501` status were not selected: neither is declared by the contract, and the false success would mislead shoppers. |
| `CartService` returns a `CartQuote` (cart snapshot plus server-priced preview); `CartResponseMapper` only maps it. | Pricing stays in the service layer, which already loads current Catalog offers for validation. A mutation reuses those offers instead of reading Catalog twice. A mapper that called Catalog and pricing itself was not selected because it would place business rules in the web layer. |
| Retain stale selected coupons with zero savings and an explicit `couponEligible` response flag. | The specification required reporting stale benefits, but the reviewed response lacked an eligibility field. After reviewing that gap and the existing verification limits, the user explicitly selected `flag`. Eligible selections return true; guests and carts without a selection omit it. Blocking reads with a conflict was rejected because it prevents normal basket review/removal; silently removing the code was rejected because it hides the affected selection. The specification, plan, contracts, and US3 tests are reconciled before implementation. |
| Reuse the Caffeine reservation pattern inside Cart rather than importing Member internals. | A per-member atomic cache reservation bounds concurrent coupon checks; invalid eligibility keeps the reservation, successful/infrastructure-failed checks release it. Read-only offer/redemption repositories expose no preview writes. This preserves the closed-module boundary and needs no dependency change or distributed limiter. |

US3 replaces the coupon placeholders from T015. At that implementation checkpoint, only the gift-points routes still failed closed pending T032. The coupon-clear response declares the already-planned safe 409 for optimistic cart conflicts.

#### US3 baseline and verification limits

- Before coupon changes: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartPricingServiceTest,CartResponseMapperTest" test` from `backend/` passed **24 tests**.
- After implementation, the expanded focused command recorded in [tasks.md](tasks.md#us3-implementation-verification-2026-12-04) passed **87 tests**. The initial new-test compile failed on missing coupon implementation as expected; subsequent test-fixture errors were corrected without weakening validation.
- At that time, `.\mvnw.cmd -B -ntp -o "-Dtest=CartCouponIntegrationTest,CartMigrationTest" test` failed with **two class-initialization errors**, before database scenarios executed: `No container runtime is reachable`. `podman machine list` independently failed with `getpwnam(root) failed 5`. This was a continuation of the recorded runtime blocker, not evidence that the coupon database behavior passed or failed.
- At that time, no shared runtime repair/restart, new dependencies, production seed, deployment, or manual browser journey had been performed. The user later directed the Podman restart; T039 subsequently verified coupon migration/Hibernate mapping, HTTP persistence, and non-redemption assertions against PostgreSQL. The manual browser journey remains unrun.

#### Full backend regression attempts (2026-12-05)

- **Command actually run** from `backend/`: `.\mvnw.cmd -B -ntp -o clean verify`.
- **Result:** `BUILD FAILURE` at Surefire; 369 tests reported, 0 assertion failures, 28 errors, 0 skipped. All 28 errors were `ContainerRuntimeGuard` failures because Testcontainers could not reach a Docker/Podman runtime. Database-backed scenarios did not execute; Maven did not complete `verify`.
- **Initial baseline comparison:** The pre-F-004 focused command above passed 15 tests (4 CatalogueBookDetail, 6 MemberSession, 5 ContractValidity). The first full run could not compare current catalogue/member behavior because their integration suites were blocked at class initialization by the container guard. The separate 77-test non-database unit/WebMvc/contract/security suite did not replace that database-backed comparison.
- Later `clean verify` retries were also blocked by Surefire output/disk limits, JVM paging-file limits, and a stopped Podman machine. These failures and their actual results are retained in [quickstart.md](#testing-strategy).

##### Successful full-regression comparison

- After a read-only check confirmed `podman-machine-default` was stopped, the user directed proceeding with the next step. The machine was started; `podman info` succeeded and the Docker-compatible named-pipe `/_ping` returned HTTP 200 / `OK`.
- **Command actually run** from `backend/` with process-local heap settings: `.\mvnw.cmd -B -ntp -o clean verify`.
- **Result:** `BUILD SUCCESS`; 439 tests, 0 failures, 0 errors, 0 skipped. All 69 Surefire XML reports agree.
- **Baseline comparison:** The same integration and contract suites now pass: `CatalogueBookDetailIntegrationTest` 4/4, `MemberSessionIntegrationTest` 6/6, and `ContractValidityTest` 5/5. The 15 tests and per-suite counts match the pre-F-004 baseline; no regression was observed in these suites.
- Full success completes T040. It does not claim the manual browser/API journey was run.

## Data Models

### F-004 Cart & Pricing: data model

This is the plan-stage model, derived from [spec.md](requirements.md). It documents intended storage and invariants; no migration has been written or applied.

#### Entities and ownership

| Entity | Owner / storage | Fields and invariants |
|---|---|---|
| Member cart | Cart module, PostgreSQL | UUID `id`; unique `member_id` FK to `member_account`; selected coupon FK (nullable); `points_selected` nonnegative `BIGINT`; `version` for optimistic concurrency; created/updated timestamps. Member is derived from the authenticated principal, never supplied in JSON. |
| Member cart line | Cart module, PostgreSQL | `(cart_id, book_format_id)` unique key; positive `BIGINT` desired quantity. Cart FK cascades on deletion; book-format FK restricts deletion. Index reverse FK lookups as needed. Do not copy or trust catalogue price/stock in this table. |
| Guest basket | Cart module, `HttpSession` attribute | Opaque server-side map of book-format UUID to positive `long` quantity, plus a random guest-basket UUID for idempotent transfer. No price, member ID, client cart ID, session ID string, or coupon/points. Empty guest state is not persisted; HTTP session expiry clears it. Serialize mutation on the session object. |
| Guest-cart transfer marker | Cart module, PostgreSQL | Guest-basket UUID primary key, member UUID FK, transfer timestamp. Insert in the same transaction as the quantity merge. A repeated transfer for the same basket/member is a no-op; a token associated with a different member fails safely. Contains no session ID or cart contents. |
| Book format delivery class | Catalog module, existing `book_format` table | Add constrained `delivery_class` with `PHYSICAL` / `DIGITAL`, `PHYSICAL` default for pre-existing rows and `EBOOK` set to `DIGITAL`. Catalog exposes it only in its internal cart-read projection, alongside format price/currency and current book stock. Never return exact stock in the public cart response. |
| Coupon offer | Cart module, PostgreSQL | UUID ID; unique normalized code; kind (`FIXED` or `PERCENT`); exactly one of fixed INR amount or percentage; optional minimum merchandise subtotal and maximum discount; `starts_at` inclusive, `ends_at` exclusive; enabled flag. Require nonnegative bounds and percentage in `(0,100]`. Seed only explicit demo offers; no management endpoint. |
| Coupon redemption | Cart module, PostgreSQL | Coupon and member FKs; redemption timestamp; unique `(coupon_id, member_id)`. F-004 reads this to reject already-used one-use offers but never inserts a redemption. F-005 must insert it atomically with order placement. Order FK is deferred until the Order module owns an order table. |
| Member gift-points balance | Cart module, PostgreSQL | Member UUID primary/FK; nonnegative `BIGINT` available points; version. Treat an absent balance as zero and initialize it to zero when first created. F-004 reads and previews points only; no positive production grant source is in scope. Tests may seed a positive value. A later approved reward-granting design owns positive writes. |
| Cart response / price breakdown | Derived DTO; never persisted | Format ID, current format code and price, `long` quantity, calculated line subtotal, availability status, aggregate `long` count, merchandise subtotal, tax, delivery, coupon savings, applied point value, payable, currency, selected code/points, and the member's available points. Omit member-only balance for guests. Never expose a JPA entity. |

#### Relationships

```text
MemberAccount 1 ── 0..1 MemberCart 1 ── * MemberCartLine * ── 1 BookFormat
MemberCart * ── 0..1 CouponOffer
CouponOffer 1 ── * CouponRedemption * ── 1 MemberAccount
MemberAccount 1 ── 0..1 GiftPointsBalance
Guest HttpSession ── 0..1 GuestBasket (session-only; no database owner row)
GuestBasket.transferId ── 0..1 GuestCartTransfer (idempotency marker only)
```

#### Validation and calculation rules

1. A line is identified by the BookFormat ID, so two formats of the same book are separate lines but share one BookStock quantity. Adding/increasing checks the sum of all requested copies for that book. Reducing/removing a stale line remains allowed. Availability is advisory and does not reserve stock.
2. Resolve a format from Catalog on every read/mutation. Unknown format or unsupported currency is rejected without partial writes. For F-004, an unavailable existing line means its format remains resolvable but current stock is below its quantity; unknown format IDs are rejected on new additions. Catalog format deletion/deactivation is outside this feature, and any future removal must define guest-cart reconciliation first. Current scope supports INR; mixed currencies are not combined.
3. Use `BigDecimal`; line total is current unit price × desired quantity at scale 2. Merchandise subtotal is the sum of line totals. Tax is 12.2% of pre-benefit merchandise subtotal, rounded once to whole INR using `HALF_UP`, then represented at the API's two-decimal currency scale.
4. Physical delivery fee is INR 40 when at least one physical line exists and the pre-benefit merchandise subtotal is at most INR 499; above that it is zero. Digital-only and empty baskets have no fee. Tax, threshold, and fee are externalized configuration values, not constants in domain code.
5. Apply at most one valid member coupon to merchandise only. Fixed discount cannot exceed subtotal; percentage is capped by subtotal and rounds to paise `HALF_UP`. Coupon validity uses injected `Clock`; a coupon is active when `starts_at <= now < ends_at`, is enabled, meets the minimum subtotal, and is not redeemed by that member. The derived response retains an ineligible selected code with `couponEligible: false` and zero savings, rather than clearing it or blocking cart reads/edits. The flag is true for eligible selections and omitted when no coupon is selected.
6. Points are whole INR 1-per-point, applied after coupon to the remaining payable (including tax and delivery), bounded by the current member balance and remaining payable. A new request exceeding either bound fails without changing the prior valid selection. Guest points are always zero. Reads and selection changes do not debit points or redeem a coupon. If a previously valid selection becomes excessive after a price, cart, coupon or balance change, retain the count, apply zero points, and return `pointsEligible: false`; cart edits remain available. Omit the flag for zero selected points.
7. Final payable is `subtotal + tax + delivery - couponSavings - pointsValue`; it must never be negative. Empty basket totals and count are zero. On every response, recompute prices, eligibility, availability, count, and totals.
8. A sign-in merge combines identical format IDs and retains all quantities even if the result exceeds current stock. Insert the guest transfer marker and merge lines in one member-cart transaction; clear guest session state only after commit. A retry with the same transfer ID cannot duplicate quantities. The resulting line is returned as overstocked, not silently capped or dropped.

#### Migration and compatibility

- Add only `V5__cart_pricing.sql`; preserve V1–V4. Use PostgreSQL constraints, named FKs, and indexes for foreign keys without duplicating unique/primary-key indexes.
- The V5 migration adds `book_format.delivery_class` with a safe physical default and explicitly classifies existing `EBOOK` rows as digital. This is additive and does not change F-003 public representations.
- Hibernate remains `ddl-auto: validate`; `open-in-view=false`. Verify empty-database migration, upgrade from V4, and Hibernate validation under PostgreSQL 18 Testcontainers.
- Existing catalogue price/availability and member session semantics remain unchanged. No cart mutation changes `book_stock`; only the future order feature reserves stock.
- **Rollback**: V5 is additive. If the application must be rolled back, deploy the prior application and leave the V5 column, tables, and any cart data untouched; the prior application does not use them. Withdraw behavior by disabling cart routes and forward-fixing. Do not drop cart data after users have written it; restore a pre-V5 backup only before live cart writes or with explicit data-loss approval. No Flyway undo migration is planned.

## Interfaces

### specs/004-cart-pricing/contracts/cart.openapi.yaml

Referenced by path only: 384 lines, over the 200-line limit.

## Testing Strategy

### F-004 Cart & Pricing: validation guide

This guide records the intended verification and current evidence for F-004. Basket, pricing, coupon, and gift-points preview code is implemented. The focused F-004 PostgreSQL selector passed with 103 tests, and the full backend `clean verify` passed with 439 tests on 2026-12-05. The manual local API journey below has not been run. Verification uses the repository's existing [runbook](../../../docs/runbook.md) and PostgreSQL 18 Testcontainers conventions.

#### Prerequisites

- Java 25 and Podman with the Docker-compatible API configured, as documented in [runbook setup](../../../docs/runbook.md).
- No live database, production account, coupon, session, or secret is needed for automated tests; integration tests use isolated PostgreSQL 18 Testcontainers.

#### Earlier verification history (before PostgreSQL API recovery)

From `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartServiceTest,CartPricingServiceTest,CartResponseMapperTest,CartControllerTest,ContractValidityTest,ContractConformanceSliceTest,ModuleBoundaryTest,SecurityDenyByDefaultTest" test
```

Result: **BUILD SUCCESS; 87 tests, 0 failures, 0 errors**. This includes real coupon/cart/pricing services over stubbed repositories and a WebMvc controller slice over a stubbed service. It verifies the INR 470 service example, coupon rounding/eligibility/replacement, stale flags, concurrent failed-attempt limiting, guest/CSRF rejection, request validation, and contract-valid responses including 429. It does not establish PostgreSQL persistence, transactional rollback, or end-to-end cart behavior. See the [verification table](tasks.md#verification-table) for per-criterion evidence and the earlier 65-test result.

The historical pre-recovery PostgreSQL attempt for `CartPricingIntegrationTest` and `CartControllerIntegrationTest` failed before any test ran. Testcontainers reported `faccessat /usr/share/containers/seccomp.json: input/output error`, and `podman machine list` failed with `getpwnam(root) failed`. The runtime was later restored and the focused selector passed in T039; see [research.md](#research) for the earlier environment investigation.

Another pre-recovery US3 retry also failed before any scenario ran:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartCouponIntegrationTest,CartMigrationTest" test
```

Result: **BUILD FAILURE; 2 class-initialization errors** (`No container runtime is reachable`). A read-only `podman machine list` check still fails with `getpwnam(root) failed 5`. The shared machine was not restarted or modified.

US4 unit and service checks:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,GiftPointsServiceTest,CartControllerTest,CartResponseMapperTest,ModuleBoundaryTest,SecurityDenyByDefaultTest,ContractValidityTest,ContractConformanceSliceTest" test
```

Result: **BUILD SUCCESS; 77 tests, 0 failures, 0 errors, 0 skipped**. This covered point-balance defaulting and bounds, rejection of negative balances, stale selections, coupon-before-points arithmetic, member-only service access, points-route binding/delegation/response mapping, authentication and CSRF rejection, contract validity/conformance, module boundaries, and deny-by-default security. It does not establish PostgreSQL persistence or non-debit behavior against the database.

The pre-recovery US4 PostgreSQL acceptance tests were compiled but could not start:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartPointsIntegrationTest" test
```

Result: **BUILD FAILURE; 1 class-initialization error before any scenario ran**. `ContainerRuntimeGuard` reported `No container runtime is reachable`; Testcontainers could not connect to the configured Docker pipe (`The pipe has been ended`). No container settings or shared runtime were changed.

Initial full focused F-004 attempt (T033, before API recovery):

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD FAILURE; 72 tests reported, 0 assertion failures, 7 errors, 0 skipped**. The seven errors occurred during integration-test class initialization for `CartControllerIntegrationTest`, `CartCouponIntegrationTest`, `CartMigrationTest`, `CartPointsIntegrationTest`, `CartPricingIntegrationTest`, `CartSessionMergeIntegrationTest`, and `ContractConformanceTest`. Each was stopped by `ContainerRuntimeGuard` before its database-backed scenarios ran. The selected unit, WebMvc-slice, and service suites passed. This pre-recovery failure was superseded by the passing T039 focused rerun below.

#### Coupon behavior and configuration

- Members set/replace a coupon with `PUT /api/v1/cart/coupon` and `{"code":"..."}`; `DELETE` clears it. Both require the existing session and CSRF pair.
- Codes are trimmed and uppercased. Unknown, disabled, not-yet-active, expired, redeemed, or below-minimum attempts return generic `400 VALIDATION_FAILED` without replacing the prior selection.
- Every cart response rechecks the selected offer against current merchandise subtotal and eligibility. A stale selection retains `couponCode`, returns `couponEligible: false`, and has zero coupon savings; cart review and item removal still work. Eligible selections return true. Guests and carts without a selection omit the flag.
- `bookworm.cart.pricing.coupon-max-failed-attempts` defaults to 5; `coupon-attempt-window-seconds` defaults to 900. After five failures in that window, another application returns `429 TOO_MANY_REQUESTS` with `Retry-After`. Reads and clearing are not throttled. Successful checks and infrastructure failures release their attempt reservation.
- The bounded Caffeine limiter is per member and per application process, not distributed or restart-persistent. It stores no raw coupon code/session ID.
- Offers/redemptions are read-only to this feature. No coupon-management or redemption endpoint, production offer seed, or points-grant operation was added. Integration tests create their own offers.

#### Latest focused PostgreSQL verification (T039; 2026-12-05)

After the user-approved Podman machine restart restored Windows API forwarding, this focused command passed from `backend/`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

Result: **BUILD SUCCESS; 103 tests, 0 failures, 0 errors, 0 skipped**. This run exercised the F-004 PostgreSQL-backed cart, pricing, coupon, points, merge, migration, and API-conformance tests. The three directly affected test fixtures/conformance cases were corrected before this full selector passed.

Verified acceptance areas include:

- The service arithmetic returns subtotal INR 508, tax INR 62, coupon INR 100, delivery INR 0 and payable INR 470; adding ten points returns INR 460.
- Tax rounding and coupon paise rounding are half-up; delivery boundary values INR 498.99 / 499.00 / 499.01 yield INR 40 / 40 / 0 for physical items. Digital-only and empty carts have zero delivery fee.
- Two same-format guest/member quantities merge once; an over-stocked merged line is retained and flagged. Invalid credentials do not transfer, sign-out never exposes the member cart as guest state, and independent sessions/accounts remain isolated.
- Mutations require the existing CSRF pair. Cross-member IDs/requests cannot view or edit another cart. Client price, owner, total, stock and balance fields are rejected.
- Coupon and points preview does not create redemption/debit rows. Invalid coupon attempts reach 429 at the configured threshold. Stale stock never changes the inventory table.
- V5 migrates an empty database and a V4 database, and Hibernate validates the resulting PostgreSQL 18 schema. Catalog's public responses remain unchanged.

The earlier baseline command from [research.md](#research) passed 15 existing catalogue, member-session and contract tests before F-004; it did not exercise cart behavior. T040 later reran these same suites successfully as part of the full regression.

#### Full backend regression and contract checks (T040)

Run from `backend/` after the focused PostgreSQL-backed tests pass:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Expected result: `BUILD SUCCESS`, all tests pass, module boundaries and generated OpenAPI interfaces stay in sync, PostgreSQL migration/schema validation is green. The pre-recovery T034 attempt failed at Surefire with 28 container-initialization errors; its current catalogue/member integration scenarios did not execute then.

**First T040 post-recovery result (historical):** The first clean run exposed a duplicate V5 migration because the test-only failing fixture used the new production migration's version. The fixture was moved to V6 and `FailedMigrationTest` was updated to assert the V1–V5 history after the V6 failure. The clean targeted migration test passed: **1 test, 0 failures, 0 errors, 0 skipped**. On the subsequent `clean verify`, all 69 Surefire report files showed 0 failures and 0 errors, including the current catalogue/member integration tests. However, Maven exited 1 because Surefire could not write fork output: `There is not enough space on the disk`. The `verify` lifecycle did not complete at that time; T040 passed on the later rerun below.

**T040 host-resource reruns (2026-12-05):** Several `clean verify` attempts did not complete:

1. Without a heap cap, Surefire could not start its test JVM: `The paging file is too small for this operation to complete`.
2. With command-scoped `JAVA_TOOL_OPTIONS='-Xms64m -Xmx1g'` and `MAVEN_OPTS='-Xmx512m -Duser.timezone=UTC'`, the run reported **369 tests, 0 failures, 28 errors, 0 skipped** and `BUILD FAILURE`. All 28 errors were `No container runtime is reachable`; the Podman machine had stopped.
3. After the earlier user-approved Podman restart, `podman info` and a Docker API `/_ping` on `npipe:////./pipe/docker_engine` returned `200 OK`. A bounded-heap rerun still failed before any tests ran with the paging-file error.

No application assertion failed in those attempts.

##### Earlier authorized retry (2026-12-05, finished 10:48:44 UTC)

After the user selected another full-verification retry, the following command ran from `backend/` with process-local heap limits only:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o clean verify
```

An initial PowerShell logging invocation stopped on Java's informational `Picked up JAVA_TOOL_OPTIONS` stderr message and produced no usable log. The actual retry used native command redirection to capture stdout/stderr without treating that message as a terminating PowerShell error.

Actual Maven output:

```text
[ERROR] Tests run: 369, Failures: 0, Errors: 28, Skipped: 0
[INFO] BUILD FAILURE
[INFO] Total time:  01:39 min
[INFO] Finished at: 2026-12-05T10:48:44Z
```

Maven exited **1**. Testcontainers' `NpipeSocketClientProviderStrategy` failed with `The pipe has been ended`, followed by `No container runtime is reachable`. All 28 reported errors were container-runtime initialization errors; the PostgreSQL scenarios did not run. This retry did not report the earlier paging-file or disk-write errors, but it does not establish that those host limits are permanently resolved.

The 69 generated Surefire XML reports independently totaled **369 tests, 0 failures, 28 errors, 0 skipped**. `ContractValidityTest` passed all five tests; `CatalogueBookDetailIntegrationTest` and `MemberSessionIntegrationTest` each failed initialization. These reports have since been replaced by the successful rerun below.

That retry did not restart Podman or change persistent JVM settings, production code, or test behavior.

##### Successful full-regression verification (T040; 2026-12-05)

The read-only runtime check found `podman-machine-default` stopped. Starting that machine emitted a warning that Docker API forwarding could not be started because the expected pipe was unavailable, but the machine itself started. `podman info` then succeeded and a direct `GET /_ping` to `npipe:////./pipe/docker_engine` returned `HTTP/1.1 200 OK` and `OK`.

The full command ran from `backend/` with process-local heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o clean verify
```

Actual Maven output:

```text
[INFO] Tests run: 439, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  02:59 min
[INFO] Finished at: 2026-12-05T10:57:58Z
```

Maven exited **0**. All 69 Surefire XML reports confirm **439 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL 18.7 Testcontainers scenarios, migration/schema checks, contract checks, and module-boundary checks completed. The previously blocked regressions now pass: `CatalogueBookDetailIntegrationTest` 4/4, `MemberSessionIntegrationTest` 6/6, and `ContractValidityTest` 5/5, matching the same 15 tests and suite counts in the pre-F-004 baseline recorded in [research.md](#research). T040 is complete.

The local API journey below remains **not run**; the full automated suite does not claim that manual/browser procedure was executed. No cleanup or persistent JVM configuration change was made. The local Graphify update after the migration-fixture source correction reported 3,285 nodes, 9,181 edges, and 205 communities; six SQL files were skipped because `tree_sitter_sql` is unavailable. Graphify extraction remained local and code-only.

#### Manual local API journey

Not run in this implementation step. Points endpoints are implemented and the focused PostgreSQL-backed automated scenarios now pass; a manual database-backed journey has not been performed.

Use the [local profile instructions](../../../docs/runbook.md#4-run-the-backend). Obtain the existing CSRF cookie/header pair before each state-changing request. With two separate browser contexts:

1. In guest A, add one catalog format, read the cart, set the desired quantity to two, and read again. Confirm the count is two and the current format price is returned.
2. In guest B, read the cart; confirm it is empty and no guest A data appears.
3. Register/sign in member A, then add a second format. Sign out and sign in again; confirm the persistent member cart returns. A guest cart transferred during sign-in must not return on a retry.
4. Apply an eligible demo coupon and points selection in a test member. Read the cart repeatedly; confirm preview totals stay stable and no redemption/debit is persisted. An invalid coupon cannot replace the last valid selection.
5. Change stock or format price in an isolated test database, read the cart again, and confirm the current catalog data/availability appears without a stock decrement.
6. Attempt a cross-member cart mutation and a state-changing call without CSRF; confirm shared Problem Details and no state change.

Do not use production account data or actual payment credentials. F-004 has no checkout/payment endpoint.

## Quality Checklist

Note: for custom checklists, `[x]` means the requirement quality was reviewed, not that it was implemented.

### requirements.md

#### Specification Quality Checklist: Cart & Pricing

**Purpose**: Assess requirements readiness, not implementation or plan approval.  
**Created**: 2026-12-04  
**Feature**: [F-004 specification](requirements.md)

##### Content quality

- [x] No implementation design is prescribed.
- [x] Requirements focus on shopper value and business needs.
- [x] The stories and examples are written for non-technical stakeholders.
- [x] All mandatory sections are present.

##### Requirement completeness

- [x] No clarification markers remain.
- [x] Requirements are testable and unambiguous for the scoped policy cases.
- [x] Success criteria have measurable outcomes.
- [x] Success criteria do not depend on a particular implementation.
- [x] All acceptance scenarios have a determinate expected result.
- [x] Edge cases are identified.
- [x] Scope is bounded.
- [x] Dependencies and assumptions are identified.

##### Feature readiness

- [x] All functional requirements have definitive acceptance criteria.
- [x] User scenarios cover the primary flows.
- [x] Measurable outcomes are defined for those flows.
- [x] The specification contains no implementation prescriptions.

##### Review notes

- First review: 12 of 16 criteria satisfied. FR-003 (sign-in), FR-006 (pricing rules) and FR-008 (benefits) block the remaining four. The wireframe proves the example arithmetic, not the general tax or delivery policy.
- All five roadmap requirement IDs map to stories and outcomes. See the [pre-change baseline](#research) for what was actually tested.
- Second review: 16 of 16 criteria satisfied after the user delegated the policy choices. US1 now gives a 2 + 2 merge with only 3 in stock; US2 specifies both sides of the delivery threshold; US3/US4 distinguish coupon rounding, point selection, and actual redemption. Specification approval remains a separate gate.
- Gate outcome: the user selected “Approve specification for planning” on 2026-12-04. This accepts the requirements, not an implementation plan or cart behavior in the running system.

## Unmapped Content

### Design Decisions and Boundaries

1. **Guest and member storage**: keep only format IDs and quantities in a server-side guest-session attribute; session expiry discards it. Store member baskets durably by member account ID. On successful sign-in, read guest state through the existing custom authentication flow, merge under one member-cart transaction, and clear the guest attribute only after success. This relies on no client cart ID and preserves the user's basket through session fixation handling; an integration test must exercise the actual existing session strategy. Failed authentication never reaches the transfer call.
2. **Module seams**: introduce the closed `cart` package. Cart reads a narrow Catalog-owned price/availability/physical-kind projection through a Catalog public API. The custom Member sign-in calls a Cart public transfer API with the authenticated member identity and server session; it does not read cart tables. Add only the corresponding Modulith allowed-dependency declarations and verify the graph.
3. **Concurrency**: version the member cart aggregate; conflicting mutations return the shared safe `409` response. Serialize guest-session updates. At cart mutation/review, current stock is read for an advisory availability indicator. Cart never decrements/reserves stock. F-005 must recheck and reserve atomically at order placement.
4. **Format delivery class**: F-003's `book_format` stores codes but not whether a selection is digital. Add a constrained `delivery_class` to it in V5, default existing offers to `PHYSICAL`, and classify seeded `EBOOK` as `DIGITAL`. Add it to the Catalog-owned internal projection, not the public catalogue API. Unknown future formats remain physical by the explicit migration default until Catalog classifies them.
5. **Preview price**: use configurable demo defaults (12.2% tax on merchandise before benefits, once per basket rounded half-up to whole INR; INR 40 delivery for physical baskets at/below INR 499, free above; no fee for digital-only/empty). The catalogue format price is live on every calculation. Fixed/percentage coupon previews apply to merchandise only; points preview after coupon against the remaining payable. No balance or redemption is written by a preview.
6. **Offers and points**: the cart module owns the limited offer records needed to evaluate a code and a unique per-member redemption record for future atomic redemption. Seed only explicitly documented demo coupon fixtures (if a deterministic example needs them); do not add coupon-admin API. Keep member point balance in a constrained account/read model initialized to zero; test fixtures may set balances. No grant/earn operation is in F-004. F-005's future redemption must coordinate the coupon uniqueness and points balance atomically before an order is committed; this is an integration note, not permission to change F-005.
7. **Mutation API semantics**: use `PUT` on the selected format's cart-line resource with the desired final quantity, so a replay cannot double-increment it. The caller reads the basket and submits the intended total quantity. If two concurrent member changes conflict on the version, return conflict instead of silently losing an update. Coupon and points selections similarly use `PUT` to set/replace and `DELETE` to clear.
8. **Abuse and errors**: accept no owner ID, unit price, stock quantity, coupon discount, point balance, tax, shipping cost, or total in mutation requests. Validate formats, quantity, eligibility and nonnegative payable at the edge/domain. Rate-limit failed coupon applications to five per member per 15-minute window using the existing Caffeine-based pattern and safe `429` Problem Details; do not log raw coupon codes or session identifiers. Keep this default configurable; it is a capstone control, not a distributed rate-limiter guarantee.
9. **Migration rollback and catalogue lifecycle**: V5 is additive, so an application rollback leaves the new column/tables and any cart data in place; the previous application ignores them. Do not drop cart data in a routine rollback. If the feature must be withdrawn, disable its routes and forward-fix; restore a pre-V5 backup only before live cart writes or with explicit data-loss approval. F-004 does not add a format deletion/deactivation flow: an unavailable existing line means its format remains resolvable but current stock is below its quantity. Unknown format IDs are rejected for new additions; any future Catalog removal must define guest-cart reconciliation before deleting an offer.
10. **Stale coupon response (user-approved US3 clarification)**: retain the selected code, recompute eligibility, and return `couponEligible: false` with zero coupon savings when it becomes ineligible. Return true for an eligible selection and omit the field when no coupon is selected. This additive contract field keeps cart reads and item removal available and makes the stale benefit explicit. No persistence migration is needed.
11. **Stale points response (user-approved US4 clarification)**: retain the selected whole-point count if balance or current post-coupon payable later falls below it, apply zero points, and return `pointsEligible: false`. Omit the field for a zero selection. Continue to allow cart edits and clearing; reject a new selection above balance/payable without replacing the prior selection. No persistence migration is needed because V5 already stores the selection and balance.

### Phase 0: Research

See [research.md](#research) for the brownfield evidence, official technology/security guidance, alternatives, remaining limits, and the actual focused baseline result. The pre-design clarifications were resolved in the approved specification. The only noted capability dependency is points issuance, explicitly out of F-004 scope.

### Phase 1: Design and Contracts

- [data-model.md](#data-models): member cart/line, guest session state, format delivery class, offer/redemption and points balance boundaries.
- [contracts/cart.openapi.yaml](#interfaces): feature-local contract proposal for optional member-cookie/guest access, CSRF-protected mutations, safe errors and derived price response.
- [quickstart.md](#testing-strategy): runnable local and Testcontainers validation scenarios, expected security and arithmetic outcomes.
- F-004 implementation extends the canonical root OpenAPI contract; the feature-local contract is a reviewable proposal, not a second production API source.

#### Requirements Traceability

| Requirement | Design area | Required verification |
|---|---|---|
| FR-001 / CRT-01 | Guest/session and member cart persistence; format lookup | Guest/member add, repeat PUT, missing format, sign-in merge |
| FR-002 / CRT-02 | Quantity-set and remove operations; aggregate quantity count | Add/change/remove and empty-cart journey |
| FR-003 / D-5 | Session-scoped guest state and one-transaction merge | Auth failure, session-fixation sign-in, retries, sign-out, two-member isolation |
| FR-004 / CRT-01, CRT-02 | Current book-level stock projection; non-reserving cart check | Multi-format shared stock, overstock increase, reduce stale line; prove stock unchanged |
| FR-005 / CRT-03 | Price projection and pure pricing service | Tampered-field rejection; format-specific current price and recomputation |
| FR-006 / CRT-03 | Configuration-backed tax/delivery and currency arithmetic | ₹470 example; half-up rounding; below/at/above threshold; digital/empty |
| FR-007 / CRT-04 | Member-only offer preview and redemption lookup | Fixed/percentage coupon; one-use; expiry; replacement/removal; retry/rate limit |
| FR-008 / CRT-05 | Member balance read and preview selection | Zero/positive/insufficient balance; combined discounts; replay has no debit |
| FR-009 | Existing Catalog and Member contracts | Existing catalogue detail, member session, contract and module-boundary regression |
| SC-001 | Quickstart count journey | Returned count equals the sum of line quantities; empty-cart payable is zero |
| SC-002 | Guest merge and ownership journey | One-time sign-in transfer, no cross-shopper disclosure or mutation |
| SC-003 | Price preview journeys | INR 470 example, changed quantities, and delivery thresholds reconcile |
| SC-004 | Coupon and points journeys | Valid selections calculate correctly; invalid/repeated previews do not consume benefits |
| SC-005 | Live catalogue and regression journeys | Current price/availability appear; cart leaves stock/orders unchanged; catalogue and session regressions pass |

#### Plan Review Notes / Open Risks

- **Points issuance remains unimplemented** by scope. F-004 can display/use a positive balance only if a future approved writer or manually administered balance exists. No current production balance or earning flow was observed. Do not mark the cart's points behavior as production-verified until that dependency is resolved.
- **Demonstration tax/delivery parameters** are configurable sample values selected at requirements clarification, not jurisdictional advice or legal tax configuration.
- **Cart stock checking is advisory** by requirement. The later order feature must atomically recheck and reserve stock; no cart-level availability check guarantees availability until checkout.
- **Coupon redemption** is only previewed here. The future order feature must atomically enforce one-use-per-member and consume balances; no “coupon applied” cart response means coupon is already redeemed.
- No migration, API, code, architecture diagram or runtime behavior was changed as part of this plan-writing stage.
