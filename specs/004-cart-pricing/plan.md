# Implementation Plan: Cart & Pricing (F-004)

**Branch**: `004-cart-pricing` (directory selection only; workspace remains on `main`) | **Date**: 2026-12-04 | **Spec**: [spec.md](./spec.md)

**Input**: Approved F-004 requirements in [spec.md](./spec.md); the project roadmap and [standards](../../docs/engineering-standards.md).

## Summary

Implement a server-owned, session-scoped guest basket and a persistent member basket, then calculate an itemised current-price preview from catalogue offers and configurable demo pricing rules. Sign-in merges guest selections once without silently discarding quantities. Coupon and points choices are previews; this feature does not place orders or consume benefits. Expose the behavior through the contract-first OpenAPI API, keep ownership and totals server-derived, and verify database and session behavior against PostgreSQL Testcontainers.

## Technical Context

**Language/Version**: Java 25.0.5.1; Spring Boot 4.1.x (constitution-mandated)  
**Primary Dependencies**: Existing Spring MVC, Spring Security 7, Spring Data JPA/Hibernate 7, OpenAPI Generator, Flyway, Spring Modulith, PostgreSQL JDBC, and Caffeine; no new dependencies proposed.  
**Storage**: PostgreSQL 18 for member carts, offers, and balances; current guest selections live in the server-side `HttpSession`. All money is INR `NUMERIC`/`BigDecimal`.  
**Testing**: JUnit 5, Mockito, Spring MVC security tests, PostgreSQL 18 Testcontainers via Podman; OpenAPI validity/drift/conformance and module-boundary tests. No H2.  
**Target Platform**: Existing Spring Boot backend; locally runnable on Windows and other supported Java 25 environments. No deployment topology change.  
**Project Type**: Existing modular monolith and OpenAPI 3.1 contract-first web API; no React UI in F-004.  
**Performance Goals**: No cart latency/throughput objective is approved. Avoid repeated queries per line; validate bounded request payloads and coupon attempts.  
**Constraints**: Preserve F-002 session/CSRF behavior and F-003 public price/availability contracts; derive identity from the authenticated principal or current server session; compute prices on the server; session fixation defense; append-only Flyway migration; no stock reservation, order, payment, PAN/CVV, new coupon administration, points earning, shipping service, or checkout UI.

## Constitution Check

**Initial gate (before research): PASS.** This brownfield plan follows an approved specification and preserves existing member and catalogue behavior. It uses only the constitution's mandated stack, contract-first API, package-by-feature architecture, service-owned transactions, `BigDecimal`, new additive migrations, explicit ownership, deny-by-default access policy, no client-authoritative totals, and focused verifiable tests. No performance target or hosting platform is invented.

**AI-codegen checklist — design commitments**

| Checklist obligation | Plan decision |
|---|---|
| Requirement-linked, reviewed OpenAPI first | Extend root `api/openapi.yaml` from the reviewed [F-004 cart contract proposal](./contracts/cart.openapi.yaml) before controllers; generated server types, drift and response conformance remain gates. |
| Package-by-feature; constructor injection; module boundaries | Add a closed `cart` module with controller/service/repository/entities. Cart calls the Catalog's public read API, never its entities/repositories. Member invokes a narrow public Cart transfer API on successful custom sign-in; encode only this explicit `member -> cart` dependency and `cart -> catalog`. |
| Explicit edge DTOs; no entity exposure | Generated cart request/response DTOs contain format IDs, desired quantities, codes and derived prices only. No member/cart owner, stock quantity, price, balance, or total is writable from a request. |
| Additive schema and constraints | Add V5 `cart_pricing` migration; do not edit V1–V4. Use FK/unique/check constraints, index FK columns, make every JPA association lazy, and keep Hibernate `ddl-auto=validate`, `open-in-view=false`. |
| Money, ownership and totals | Store INR amounts as `NUMERIC`; use `BigDecimal` with explicit scale/rounding and never `double`; obtain eligibility time from an injected `Clock`. Resolve owner only from the session or principal. Recompute catalogue prices and all totals server-side. |
| Security and concurrency | Permit only the intended guest/member cart routes while keeping CSRF, then enforce ownership within the use case. Use optimistic cart versioning for concurrent writes. Treat cart-time stock as advisory; order placement must recheck and reserve stock later. Rate-limit coupon application and return safe Problem Details. |
| No order/payment credentials or secrets | No order/payment module calls, no PAN/CVV fields or logs, and no secret/config values committed. Coupon and points use are previews only; positive member points are fixtures until an approved points-issuance feature exists. |
| Verification evidence | Test pricing rules, merge/replay, ownership/CSRF, stale stock, module boundaries, migrations against PostgreSQL 18, and API responses. Record commands actually run and mark all unrun checks. |

**Gate after design: PASS WITH RECORDED FOLLOW-UP.** The artifact design retains those invariants. F-004 creates no points-issuance flow: absent a points-earning or granting feature, accounts default to zero and nonzero balances are test fixtures. An approved later requirement must establish how users receive points before a positive production balance is promised. This is a bounded dependency, not an unreviewed bonus feature.

## Design Decisions and Boundaries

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

## Complexity Tracking

No constitution violation or new dependency is proposed. The guest-session/member-database split is the least-complex design that meets the distinct guest expiry and persistent member requirements. The one additive Catalog format classification is required because the existing format model cannot distinguish physical shipping from digital delivery without a brittle format-code guess.

## Phase 0: Research

See [research.md](./research.md) for the brownfield evidence, official technology/security guidance, alternatives, remaining limits, and the actual focused baseline result. The pre-design clarifications were resolved in the approved specification. The only noted capability dependency is points issuance, explicitly out of F-004 scope.

## Phase 1: Design and Contracts

- [data-model.md](./data-model.md): member cart/line, guest session state, format delivery class, offer/redemption and points balance boundaries.
- [contracts/cart.openapi.yaml](./contracts/cart.openapi.yaml): feature-local contract proposal for optional member-cookie/guest access, CSRF-protected mutations, safe errors and derived price response.
- [quickstart.md](./quickstart.md): runnable local and Testcontainers validation scenarios, expected security and arithmetic outcomes.
- F-004 implementation extends the canonical root OpenAPI contract; the feature-local contract is a reviewable proposal, not a second production API source.

### Requirements Traceability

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

### Plan Review Notes / Open Risks

- **Points issuance remains unimplemented** by scope. F-004 can display/use a positive balance only if a future approved writer or manually administered balance exists. No current production balance or earning flow was observed. Do not mark the cart's points behavior as production-verified until that dependency is resolved.
- **Demonstration tax/delivery parameters** are configurable sample values selected at requirements clarification, not jurisdictional advice or legal tax configuration.
- **Cart stock checking is advisory** by requirement. The later order feature must atomically recheck and reserve stock; no cart-level availability check guarantees availability until checkout.
- **Coupon redemption** is only previewed here. The future order feature must atomically enforce one-use-per-member and consume balances; no “coupon applied” cart response means coupon is already redeemed.
- No migration, API, code, architecture diagram or runtime behavior was changed as part of this plan-writing stage.
