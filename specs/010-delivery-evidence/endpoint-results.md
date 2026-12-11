# F-010 API Endpoint Execution Results

**Run date**: 2026-12-10  
**Environment**: run-owned PostgreSQL 18 container and backend started by
`frontend/e2e/environment.ps1`; synthetic data only.  
**Collection**: Insomnia v5 `Book Worm API`, Inso CLI 13.5.0. The CLI
successfully loaded the collection when `--workingDir` pointed directly to
`api/insomnia/.insomnia/bookworm-api.yaml`.

## Summary

- Current OpenAPI inventory: **47 method/path operations**.
- Collection cases: **47/47 represented (100%)**.
- Executed: **21 passed**; **3 blocked** by the unavailable authorized
  operations role; **23 not run** because the required operation-specific
  state or request sequence was not exercised.
- All executed requests passed their configured response status and shape
  checks. No failed result is reported as passed.

The complete operation-to-case mapping and per-operation outcome are in
[api-operation-coverage.md](./contracts/api-operation-coverage.md).

## Passed operations

The executed cases were:

- Public/guest reads: `getHealth`, `getCsrfToken`, `listCategories`,
  `listPublishers`, `searchBooks`, `getBook`, `listBookReviews`,
  `listRelatedBooks`, `getCatalogueHome`, and `getCart`.
- Authenticated reads: `getCurrentMember`, `listMemberRecommendations`,
  `listMemberWishlist`, `listFollowedWriters`, `listMemberAddresses`,
  `getMemberAddress`, and `listOrders`.
- Controlled writes: `registerMember`, `createSession`,
  `createMemberAddress`, and `deleteMemberAddress`.

## Persistent-effect checks

- Read groups left the observed database row counts unchanged.
- Registration changed the synthetic member count from **0 to 1**.
- Address creation changed the synthetic address count from **0 to 1**;
  deletion changed it from **1 to 0**.
- The login request established a session that authorized subsequent member
  reads. The application uses `HttpSessionSecurityContextRepository` and has
  no database-backed Spring Session configuration; session creation therefore
  has no expected business-database row effect. The logout case was not run.
- The CSRF bootstrap returned its documented 204 response with no body. Cookie
  values were not retained in the report or emitted in logs.

## Blocked operations

These three operations were blocked, not passed: `recordShipmentProgress`,
`recordReturnShipmentProgress`, and `decideReturnAcceptance`. The isolated run
did not provision an `ADMIN` with `shipping:manage`; no elevated identity was
created or assumed.

## Not-run operations and reasons

The following cases remain **not run**, not blocked:

- Order/payment and purchase-entitlement state: `payForOrder`, `getCheckoutQuote`,
  `placeOrder`, `cancelOrder`, `getOrderCancellation`, `requestOrderReturn`,
  `listOrderReturns`, `getOrder`, `buyAgain`, and `submitBookReview`. The Inso
  run did not set up the pending, eligible, delivered, returned, or purchased
  state required by these cases.
- Cart/benefit mutations: `setCartItemQuantity`, `removeCartItem`,
  `setCartCoupon`, `clearCartCoupon`, `setCartPoints`, and `clearCartPoints`.
  Their mutation sequences and eligible coupon/points fixtures were not run.
- Member-state mutations: `logout`, `addBookToWishlist`,
  `removeBookFromWishlist`, `followWriter`, `unfollowWriter`,
  `updateMemberAddress`, and `setDefaultMemberAddress`. The collection run
  did not execute those mutation sequences.

These 23 cases are evidence gaps, not claims that the operations are
unavailable or defective. The browser demonstration later exercised a normal
checkout separately; it does not change the Inso collection outcomes.

## Iteration notes and cleanup

Before the final stable run, collection iterations exposed and corrected
duplicate request IDs, a registration body using the wrong local password
variable, and JSON `Accept` headers on bodyless 204 operations. The final
collection uses unique request IDs, the matching placeholder variable, and
`Accept: */*` where a response has no body. The final 21-operation run passed.

The environment stop command reported that backend PID 29104 was stopped and
the isolated PostgreSQL container removed. Verification found no listener on
port 8080, no matching run-owned container, and no active run state file.
