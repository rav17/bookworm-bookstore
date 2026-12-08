# Cart & Pricing: pre-plan research and baseline

**Date**: 2026-12-04. The baseline predates F-004 implementation; plan approval is a separate gate.

- The [requirements register and delivery roadmap](../../docs/solution-plan.md) assign CRT-01 to CRT-05 to F-004. The local brief's slide text mentions the basket (slides 3, 7) and gift points (slides 3, 8). The amounts and inconsistent payment total are documented in roadmap observations O-2/O-3; they are not a general tax rule.
- The [catalogue migration](../../backend/src/main/resources/db/migration/V3__catalogue.sql) records price per format and stock per book. [Member sign-in and logout](../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) use the existing session lifecycle. The [order module](../../backend/src/main/java/com/bookworm/order/package-info.java) is a declaration; the [canonical contract](../../api/openapi.yaml) has no cart operation. The [engineering standards](../../docs/engineering-standards.md) require owner checks and server-computed totals. No proposal here changes the current architecture baseline.
- **Command actually run** from `backend/`: `.\mvnw.cmd -B -ntp -o "-Dtest=CatalogueBookDetailIntegrationTest,MemberSessionIntegrationTest,ContractValidityTest" test`.
- **Result:** `BUILD SUCCESS`. Catalogue detail: 4; member sessions: 6; contract validity: 5. Total: 15 tests, 0 failures, 0 errors, 0 skipped. No failure observed in this focused baseline. The full suite was not rerun; these are tests of existing dependencies, not of cart functionality.

## Requirements decisions

On 2026-12-04 the user delegated the choice of guest transfer, demo pricing, and benefit handling. These decisions resolve open requirements; they are not approval of a plan or evidence of behavior already built.

| Decision | Rationale and alternative not selected |
|---|---|
| Merge once on sign-in and flag excess quantities. | Preserves both baskets and distinguishes what the shopper wanted from what is currently available. Silently capping to stock loses intent; keeping separate baskets makes the shopper reconstruct the order. |
| Configurable demo tax of 12.2%, rounded half up to whole rupees on the basket subtotal; INR 40 physical delivery through INR 499, free above. | Produces the example without special-casing either book. Digital-only and empty baskets have nothing to ship. Treating INR 62 as a fixture with no general rule would not let a shopper predict other totals. |
| One member coupon, then optional whole points at INR 1 each; both are previews until order placement. | A member can see the final amount without losing benefits on an abandoned cart. Making coupon and points mutually exclusive or consuming them at preview would prevent that journey. |

The user separately delegated the points-source decision during planning. This design therefore treats absent balances as zero and allows only tests to set a positive balance. There is no points-earning or granting endpoint in F-004.

## Brownfield design findings

- **Existing custom sign-in is security-sensitive.** [`AuthenticationController`](../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) manually authenticates, invokes the configured `SessionAuthenticationStrategy`, creates a `SecurityContext`, and explicitly saves it through `SecurityContextRepository`. [`SecurityConfig`](../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java) configures `SessionFixationProtectionStrategy`. The cart transfer belongs only on the successful-authentication path. The exact guest-attribute behavior across this strategy must be tested with the real Spring Security integration; the plan does not assume an HTTP session ID or client cart identifier is stable.
- **Cart and catalog are currently separate closed modules.** [`catalog/package-info.java`](../../backend/src/main/java/com/bookworm/catalog/package-info.java) declares a closed module. F-004 adds a public catalog read projection and explicit module dependencies, not access to `BookFormat`, `BookStock`, or catalog repositories from the Cart module. `order/package-info.java` is currently only a marker; no order behavior or API exists.
- **Physical/digital delivery cannot be inferred safely from current catalogue fields.** [`book_format`](../../backend/src/main/resources/db/migration/V3__catalogue.sql) stores format code, price and currency, while [the catalogue data model](../003-catalogue-discovery/data-model.md) defines no delivery class. The V4 sample vocabulary includes EBOOK, PAPERBACK and HARDCOVER. F-004 therefore needs an additive classification with an explicit digital EBOOK value and a physical default, exposed only by a Catalog-owned internal projection.
- **No points or coupon ledger exists.** The current repository search found no cart, coupon-redemption or gift-points code. F-004 introduces only the minimum balance/offer reads needed for previews and a durable one-use redemption uniqueness boundary for future order placement; it does not grant, accrue or consume points, manage coupons, place orders, reserve stock or charge payments.

## Technology and security research

The implementation stack below is fixed by the approved [constitution](../../.specify/memory/constitution.md) and existing app. The existing [engineering standards](../../docs/engineering-standards.md) apply; the official pages below were read to validate the plan's directly relevant claims.

| Topic | Decision / claim | Sources |
|---|---|---|
| Custom login and session | Use the existing authentication endpoint's `SessionAuthenticationStrategy` and explicit `SecurityContextRepository.saveContext`; call the cart transfer only after successful authentication. Keep the opaque guest state in the server session, and prove transfer behavior with integration tests instead of relying on a client-visible session identifier. Spring Security documents that custom authentication mechanisms must invoke the strategy and save the context. The exact session-attribute migration behavior remains a test obligation. | [Spring Security session management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html); [existing controller](../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java) |
| Transactions and concurrency | Put the whole member-cart read/validate/write inside a service transaction. Use an optimistic aggregate version and return conflict on concurrent writes. Do not rely on a read of stock during cart editing to reserve inventory: PostgreSQL Read Committed gives each command a fresh snapshot, and cart must not decrement stock. F-005 must recheck and reserve atomically. | [Spring `@Transactional`](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html); [Spring Data JPA locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html); [PostgreSQL 18 transaction isolation](https://www.postgresql.org/docs/18/transaction-iso.html) |
| Database invariants | Keep line uniqueness, positive quantity, valid discount fields, member ownership FKs, and nonnegative balances enforced in PostgreSQL as well as validated at the API/service boundary. | [PostgreSQL 18 constraints](https://www.postgresql.org/docs/18/ddl-constraints.html) |
| Pricing and ownership | Accept only selected format IDs, desired quantities, coupon codes and selected whole points. Resolve format price, member identity, coupon terms and available points on the server for every request. Never accept client totals or owner IDs. | [OWASP Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) |
| Sensitive flow abuse | Coupon checks can be automated business-flow abuse; add a bounded per-member limit for failed attempts and test 429 behavior. The five-per-15-minute setting reuses the scale of the existing sign-in limiter but remains configurable; OWASP does not prescribe that numeric threshold. | [OWASP API6:2023](https://api-security.owasp.org/editions/2023/en/0xa6-unrestricted-access-to-sensitive-business-flows/); [existing Caffeine sign-in limiter](../../backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java) |
| Object authorization | Derive the target cart from the authenticated principal or server session, never a request-supplied owner or cart ID; every member operation is scoped to the current account. | [OWASP API1:2023](https://api-security.owasp.org/editions/2023/en/0xa1-broken-object-level-authorization/); [Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) |

**Research limits:** The linked Spring Security reference confirms custom session strategy and explicit-save requirements but the session-fixation/attribute migration details were not used as a correctness guarantee. Spring Data's cited page documents lock metadata but not every `@Version` behavior. The optimistic-conflict mapping and actual guest merge rely on focused repository tests. OWASP provides abuse/ownership principles, not the chosen coupon limit or project pricing rules. No Spring Boot 4.1-specific cart implementation recipe is needed: the feature uses the project's existing dependencies and Java/Spring patterns.

## Implementation decisions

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

## US3 baseline and verification limits

- Before coupon changes: `.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartPricingServiceTest,CartResponseMapperTest" test` from `backend/` passed **24 tests**.
- After implementation, the expanded focused command recorded in [tasks.md](./tasks.md#us3-implementation-verification-2026-12-04) passed **87 tests**. The initial new-test compile failed on missing coupon implementation as expected; subsequent test-fixture errors were corrected without weakening validation.
- At that time, `.\mvnw.cmd -B -ntp -o "-Dtest=CartCouponIntegrationTest,CartMigrationTest" test` failed with **two class-initialization errors**, before database scenarios executed: `No container runtime is reachable`. `podman machine list` independently failed with `getpwnam(root) failed 5`. This was a continuation of the recorded runtime blocker, not evidence that the coupon database behavior passed or failed.
- At that time, no shared runtime repair/restart, new dependencies, production seed, deployment, or manual browser journey had been performed. The user later directed the Podman restart; T039 subsequently verified coupon migration/Hibernate mapping, HTTP persistence, and non-redemption assertions against PostgreSQL. The manual browser journey remains unrun.

## Full backend regression attempts (2026-12-05)

- **Command actually run** from `backend/`: `.\mvnw.cmd -B -ntp -o clean verify`.
- **Result:** `BUILD FAILURE` at Surefire; 369 tests reported, 0 assertion failures, 28 errors, 0 skipped. All 28 errors were `ContainerRuntimeGuard` failures because Testcontainers could not reach a Docker/Podman runtime. Database-backed scenarios did not execute; Maven did not complete `verify`.
- **Initial baseline comparison:** The pre-F-004 focused command above passed 15 tests (4 CatalogueBookDetail, 6 MemberSession, 5 ContractValidity). The first full run could not compare current catalogue/member behavior because their integration suites were blocked at class initialization by the container guard. The separate 77-test non-database unit/WebMvc/contract/security suite did not replace that database-backed comparison.
- Later `clean verify` retries were also blocked by Surefire output/disk limits, JVM paging-file limits, and a stopped Podman machine. These failures and their actual results are retained in [quickstart.md](./quickstart.md#full-backend-regression-and-contract-checks-t040).

### Successful full-regression comparison

- After a read-only check confirmed `podman-machine-default` was stopped, the user directed proceeding with the next step. The machine was started; `podman info` succeeded and the Docker-compatible named-pipe `/_ping` returned HTTP 200 / `OK`.
- **Command actually run** from `backend/` with process-local heap settings: `.\mvnw.cmd -B -ntp -o clean verify`.
- **Result:** `BUILD SUCCESS`; 439 tests, 0 failures, 0 errors, 0 skipped. All 69 Surefire XML reports agree.
- **Baseline comparison:** The same integration and contract suites now pass: `CatalogueBookDetailIntegrationTest` 4/4, `MemberSessionIntegrationTest` 6/6, and `ContractValidityTest` 5/5. The 15 tests and per-suite counts match the pre-F-004 baseline; no regression was observed in these suites.
- Full success completes T040. It does not claim the manual browser/API journey was run.
