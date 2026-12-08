# Orders: brownfield baseline

2026-12-05, before F-005 implementation. The [roadmap](../../docs/solution-plan.md#7-delivery-roadmap) assigns ORD-01 through ORD-03 and CAT-10 to Orders, separately from Payments. The [current architecture](../../docs/architecture/solution/current/index.md) ends at cart preview. F-004 completed its 439-test full build; its manual API journey remains unrun.

The local graph located the [Order module declaration](../../backend/src/main/java/com/bookworm/order/package-info.java); it is a placeholder, not a checkout service. The [canonical contract](../../api/openapi.yaml) defines the existing cart operations. [Cart](../../backend/src/main/java/com/bookworm/cart/service/CartService.java) owns price and benefit previews, [Catalog](../../backend/src/main/java/com/bookworm/catalog/book/BookStock.java) owns shared book stock, and [Member](../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java) restricts saved addresses to their owner. The [cart migration](../../backend/src/main/resources/db/migration/V5__cart_pricing.sql) enforces one coupon redemption per member and nonnegative points. These are integration boundaries, not permission to access another module's internal repositories.

Baseline command run from `backend/` with PostgreSQL Testcontainers and process-local JVM heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**BUILD SUCCESS: 26 tests, 0 failures, 0 errors, 0 skipped** (member addresses 5, pricing 12, coupons 4, points 5). Finished `2026-12-05T11:03:13Z`. No existing failure in this selector. It did not exercise order placement, concurrency, confirmation, history or Buy Again. The full suite was not rerun for this specification.

### Post-F-005 regression comparison

After implementation, the same selector was rerun from `backend/` with the same process-local JVM heap limits:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=MemberAddressIntegrationTest,CartPricingIntegrationTest,CartCouponIntegrationTest,CartPointsIntegrationTest" test
```

**BUILD SUCCESS: 26 tests, 0 failures, 0 errors, 0 skipped** (member addresses 5, pricing 12, coupons 4, points 5). The selector matches the pre-F-005 baseline. The full post-feature `.\mvnw.cmd -B -ntp -o clean verify` also passed with 469 tests and no failures, errors, or skips; this later full run includes these existing regression tests.

For planning, use the [engineering standards on idempotency and race safety](../../docs/engineering-standards.md#55-idempotency-consistency-and-business-logic) and their official sources. The API guidance distinguishes a missing key, changed instructions and an in-flight submission. The commercial choices about reservation expiry and ordering unavailable items are not dictated by those sources.

## Technical research and decisions

Research performed for the F-005 plan on 2026-12-05. The external references below are primary or authoritative sources, not implementation verification.

### Checkout pricing and reviewed terms

- **Decision**: Cart remains the owner of F-004 pricing, coupon selection and points balance. Expose a narrow named checkout API for Order to request the current member quote and apply/reverse benefits. Order must recalculate the same server-side quote when placing; it never trusts browser-supplied amounts.
- **Decision**: Use a deterministic review fingerprint for the server-derived basket, price/benefit snapshot and selected address. Compare it to a fresh server-derived fingerprint during placement. Treat it only as a stale-review check, not authorization or proof that a client displayed the quote.
- **Rationale**: OWASP's [Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) says to recompute prices/discounts and ownership from trusted server state, and to enforce multi-step workflows and concurrency on the server. The existing `CartPricingService` is the canonical implementation of INR tax, delivery, coupon and point arithmetic; duplicating its formulas in Order would invite drift.
- **Alternatives considered**: Persisting each review as a quote table would add lifecycle/cleanup policy not required by the spec; accepting client totals would violate the security standard. A deterministic fingerprint avoids mutable quote storage, but it does not prevent a custom client from skipping the display step. The server still recalculates every amount and rejects changed terms.

### Atomic order placement, stock, points, and coupon use

- **Decision**: One Spring `@Transactional` use case coordinates order, stock, Cart benefits, and cart clear through module APIs on the same datasource. The child module services use the default joining transaction; no network call or payment charge occurs inside it.
- **Decision**: Aggregate cart lines by shared `book_id`; use conditional `UPDATE book_stock SET available_quantity = available_quantity - :quantity WHERE book_id = :bookId AND available_quantity >= :quantity`, with a one-row result required per book. Process book IDs in deterministic order. Any failed line aborts the transaction.
- **Decision**: Cart owns coupon and points persistence. Debit points under a write lock, insert a unique coupon redemption linked to the placed order, and clear only the exact cart version/selections consumed. On expiry, the same Order transaction performs guarded stock release and calls Cart's order-linked benefit restoration.
- **Rationale**: Spring's [transaction annotation reference](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) places transaction semantics on Spring-managed service beans. Spring Data's [locking reference](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html) documents lock metadata on query methods. PostgreSQL's [UPDATE](https://www.postgresql.org/docs/18/sql-update.html), [row-level locking](https://www.postgresql.org/docs/18/explicit-locking.html), and [transaction isolation](https://www.postgresql.org/docs/18/transaction-iso.html) references support conditional updates and transaction serialization. PostgreSQL's [INSERT / ON CONFLICT](https://www.postgresql.org/docs/18/sql-insert.html) supports a narrowly targeted unique-key conflict path.
- **Alternatives considered**: A service-side “check stock then decrement” without a conditional update races under concurrent checkout. Direct Order access to Cart/Catalog repositories breaks the enforced module boundaries. A distributed transaction or payment call is unnecessary and forbidden by the F-005 payment boundary.
- **Caveat**: The conditional-update pattern is a project design decision based on PostgreSQL's atomic statement and locking behavior; the PostgreSQL documentation does not prescribe this exact bookstore query.

### Idempotent placement and safe retries

- **Decision**: Require a member-scoped `Idempotency-Key` for placement. Store its request fingerprint and resulting order reference in an Order-owned submission record with a unique `(member_id, operation, key)` constraint. The transaction inserts the key/order reference before mutating stock or benefits and commits all together. A matching completed key returns the original order before reading current basket state; a differing fingerprint returns 422. A missing key returns 400.
- **Decision**: If the unique-key insert encounters an in-flight transaction, allow the database uniqueness check to serialize it; after commit, return the original result, and after rollback, allow the retry to proceed. If a database lock timeout is configured later, map only that known contention case to a retryable 409.
- **Rationale**: The IETF [Idempotency-Key Internet-Draft](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-09) describes random client keys, optional request fingerprints, matching retry behavior, conflict handling for concurrent duplicates, and the need to document expiry. This is a work-in-progress Internet-Draft, not an RFC; the project contract remains authoritative. No retention period is specified, so keys remain tied to retained orders rather than being silently purged.
- **Alternatives considered**: Client-only retry logic cannot establish whether a timed-out request committed; keeping only an in-memory key fails across restart/instances; a separately committed `PROCESSING` row requires recovery from abandoned rows and is unnecessary for this one-database transaction.

### Confirmation, expiry, and exactly-once restoration

- **Decision**: Keep `PENDING_PAYMENT`, `CONFIRMED`, and `EXPIRED` as the only F-005 states. A trusted payment success may confirm only when `now < expires_at`; at or after the 15-minute deadline the order transitions to `EXPIRED`. Both paths lock the same order row and write state/history once. Expiry returns stock and points and removes only its own coupon redemption in that transaction.
- **Decision**: Add a bounded scheduled expiry sweep, using PostgreSQL row locks/`SKIP LOCKED`, plus synchronous due-order processing before confirmation and before a new checkout needs stock. Make restoration idempotent through the guarded state transition, not through an independently retryable “credit” call.
- **Rationale**: The specification requires a durable transition without shopper traffic and requires a late success not to reclaim inventory. Spring provides [task execution/scheduling abstractions](https://docs.spring.io/spring-framework/reference/integration/scheduling.html); PostgreSQL documents row locks and `SKIP LOCKED` in [SELECT](https://www.postgresql.org/docs/18/sql-select.html). Row-lock serialization ensures concurrent worker/confirmation attempts cannot both commit.
- **Alternatives considered**: Expiring only when the owner next reads their order would leave abandoned inventory and benefits reserved indefinitely. Confirming first and attempting a later compensating release could produce double restoration. Charging/payment-provider orchestration is outside F-005.
- **Operational risk**: A scheduled JVM task is not a hard real-time service; the business cutoff can be exact while the asynchronous database sweep runs later under scheduler or host delay. Request-time processing avoids allowing expired stock to block a later placement, but a strict maximum delay for idle-order row updates would require an explicit operational service-level decision not present in the spec.

### Module boundaries, snapshots, and Buy Again

- **Decision**: Add named APIs rather than repository/entity imports: `cart::order-checkout`, `catalog::order-stock`, `member::order-address`, and `order::payment-confirmation`. Keep the direction of dependencies acyclic; Order depends on the first three, and F-006 can later depend on the last.
- **Decision**: Persist original title/format/price/quantity/amount and delivery-address values in Order-owned snapshots. Keep the current address ID only as provenance; do not resolve order detail from a mutable address row.
- **Decision**: Buy Again verifies ownership and confirmation in Order, then delegates one atomic, member-scoped, idempotent basket merge to Cart. It validates all lines against current offers and aggregate stock before any write.
- **Rationale**: The existing architecture enforces closed Spring Modulith modules, and the spec requires immutable purchase history and all-or-nothing basket changes. OWASP's business-logic guidance supports checking ownership per operation and treating client-supplied state as untrusted.
- **Alternatives considered**: Copying the current price/address at read time would rewrite history; calling Cart's line mutation repeatedly could leave partial merges; trusting a browser-supplied order owner or product price would violate authorization/business rules.

### Selected official guidance and applicable limits

| Source | Finding applied | Limit |
|---|---|---|
| [Spring transaction annotations](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) | Put the transaction boundary on a Spring-managed use-case service. | Does not itself guarantee remote/distributed atomicity; F-005 stays on one datasource. |
| [Spring Data JPA locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html) | Apply explicit lock metadata to targeted repository reads where row serialization is needed. | The API documentation's example uses `READ`; the concrete write-lock mode remains implementation-specific and must be verified with PostgreSQL tests. |
| [PostgreSQL 18 UPDATE](https://www.postgresql.org/docs/18/sql-update.html), [locking](https://www.postgresql.org/docs/18/explicit-locking.html), and [isolation](https://www.postgresql.org/docs/18/transaction-iso.html) | Use an atomic predicate/update and serialize per-order/benefit state transitions. | The bookstore's multi-line order transaction is a design built on these primitives, not a verbatim vendor recipe. |
| [IETF Idempotency-Key draft -09](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-09) | Key, request fingerprint, duplicate retry, mismatch, concurrent-request, and expiry documentation behavior. | Internet-Draft only; it may change and is not an RFC. Keep behavior explicitly documented in our contract. |
| [OWASP Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) | Server recomputation, per-request ownership, workflow enforcement, and race-aware testing. | General application security guidance; map to F-005's own acceptance criteria. |
| [Spring task scheduling](https://docs.spring.io/spring-framework/reference/integration/scheduling.html) and [PostgreSQL SELECT](https://www.postgresql.org/docs/18/sql-select.html) | Use an idempotent bounded expiry worker and row-lock selection so duplicate workers are safe. | No hard real-time run guarantee or agreed maximum delay is established by these sources. |

## Requirements decisions (2026-12-05)

The user selected a 15-minute unpaid hold rather than 30 minutes, with stock, coupon use and points restored once at expiry. The shorter hold returns scarce copies sooner. They also selected all-or-nothing Buy Again rather than adding just the available lines, so a shopper never receives a partially reconstructed basket without choosing it. These choices resolve FR-006 and FR-009.

## Plan approval record (2026-12-05)

The user approved the F-005 plan to proceed to task generation. The tasks and cross-artifact analysis were subsequently reviewed and implementation was approved, accepting the documented eventual expiry-sweep limitation. The approval is limited to the F-005 scope; payment collection and the other deferred features remain out of scope.
