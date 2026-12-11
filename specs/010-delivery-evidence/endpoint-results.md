# F-010 API Endpoint Execution Results

- **Initial Inso run date**: 2026-12-10
- **Supplemental API run date**: 2026-12-11
**Environment**: run-owned PostgreSQL 18 container and backend started by
`frontend/e2e/environment.ps1`; synthetic data only.  
**Collection**: Insomnia v5 `Book Worm API`, Inso CLI 13.5.0. The CLI
successfully loaded the initial collection when `--workingDir` pointed
directly to `api/insomnia/.insomnia/bookworm-api.yaml`. Inso was unavailable
in the supplemental run, so those operations were called directly over HTTP
with PowerShell; the Insomnia response scripts were not executed for that run.

## Summary

- Current OpenAPI inventory: **47 method/path operations**.
- Collection cases: **47/47 represented (100%)**.
- Operation outcomes: **44 passed** (21 in the initial Inso run and 23 in the
  supplemental direct-HTTP run), **3 blocked** by the unavailable authorized
  operations role, and **0 operation-level not run**.
- Runner outcomes: 21 Insomnia cases passed, 3 privileged cases were blocked,
  and 23 cases were not run by Inso. Those 23 operations were exercised
  separately through PowerShell; this is not reported as an Inso run.
- The supplemental requests returned their expected HTTP statuses, produced
  parseable JSON where a response body was expected, and passed the
  operation-specific response/read-back assertions listed below. No failed
  result is reported as passed.

The complete operation-to-case mapping and per-operation outcome are in
[api-operation-coverage.md](./contracts/api-operation-coverage.md).

## Operations passed in the initial Inso run

The initial Inso run passed these 21 cases:

- Public/guest reads: `getHealth`, `getCsrfToken`, `listCategories`,
  `listPublishers`, `searchBooks`, `getBook`, `listBookReviews`,
  `listRelatedBooks`, `getCatalogueHome`, and `getCart`.
- Authenticated reads: `getCurrentMember`, `listMemberRecommendations`,
  `listMemberWishlist`, `listFollowedWriters`, `listMemberAddresses`,
  `getMemberAddress`, and `listOrders`.
- Controlled writes: `registerMember`, `createSession`,
  `createMemberAddress`, and `deleteMemberAddress`.

## Persistent-effect checks

- Initial Inso-run read groups left the observed database row counts
  unchanged. Registration changed the synthetic member count from **0 to 1**.
  Address creation changed the synthetic address count from **0 to 1**;
  deletion changed it from **1 to 0**.
- In the supplemental flow, API read-backs confirmed wishlist/follow
  add/remove, address update/default selection, cart quantity/removal,
  coupon/points selection and clearing, confirmed order status, cancellation,
  return listing, and logout invalidation.
- A read-only audit of the supplemental run's terminal database state found:
  two orders (one cancelled and one delivered), two captured payments, one
  cancellation, one return request and return shipment, one five-star review,
  two addresses with one default and the updated address, no remaining
  wishlist/follow rows, and a cart with no selected coupon, points, or lines.
- A targeted follow-up on 2026-12-11 reran the six cart mutation operation
  IDs in a fresh run-owned environment. Each expected HTTP 200 response had a
  parseable JSON object, followed immediately by a read-only database query:
  `setCartItemQuantity` persisted quantity 2; `setCartCoupon` selected the
  synthetic coupon; `setCartPoints` selected 10 while the available balance
  remained 50; `clearCartCoupon` left `coupon_id` NULL; `clearCartPoints`
  returned selected points to 0 without changing the balance; and
  `removeCartItem` left no matching cart line.
- This closes the intermediate SQL-evidence gap for those six cart writes.
  The remaining supplemental business writes were checked in a separate
  run-owned environment below.
- A follow-up on 2026-12-11 used direct HTTP with one synthetic member; this
  was not an Inso run. Each listed successful business write was followed
  immediately by a read-only PostgreSQL query:
  - `registerMember` (201): one active member row.
  - `createMemberAddress` (201): one saved address; `updateMemberAddress`
    (200): the updated locality was present; `setDefaultMemberAddress` (200):
    exactly one default address.
  - `addBookToWishlist` / `removeBookFromWishlist` (204 each): row counts
    changed from 1 to 0. `followWriter` / `unfollowWriter` (204 each): row
    counts changed from 1 to 0.
  - `setCartItemQuantity` (200): one cart line with quantity 1, used as the
    order fixture.
  - `placeOrder` (201) and `payForOrder` (200): one order line persisted,
    followed by `CONFIRMED:CAPTURED`. `submitBookReview` (201): one five-star
    review row.
  - `buyAgain` (200): one cart line with quantity 1. `cancelOrder` (200):
    `CANCELLED` order status and one cancellation row.
  - A second `placeOrder` (201) and `payForOrder` (200) also produced one
    order line and `CONFIRMED:CAPTURED`. After the run directly set that
    disposable order and shipment to `DELIVERED` and inserted its history
    row as test-fixture setup, `requestOrderReturn` (201) persisted one
    `REQUESTED` return, one return line, and one return shipment.
  - `createSession` and `getCheckoutQuote` were exercised, but are excluded
    from SQL write snapshots: the quote is read-only and the session is
    maintained by the application's in-memory HTTP session configuration.
    No privileged shipment or return operation was called.
- The new follow-up closed the immediate-SQL-evidence gap for the remaining
  supplemental business writes. The delivered-order SQL was fixture setup,
  not evidence of the privileged delivery workflow.
- For the return-request scenarios, the delivered-order precondition was
  established by setting the synthetic order/shipment status and order
  history directly in the disposable database. No operations identity or
  shipment-event API was used; this validates the customer return request
  against delivered state, not the privileged delivery workflow.
- An earlier follow-up attempt stopped before scenario execution when
  synthetic registration returned HTTP 429. No registration retry or
  rate-limit workaround was attempted in that environment; the later targeted
  run used a fresh isolated environment and completed.
- Login authorized subsequent member reads. The application uses
  `HttpSessionSecurityContextRepository` and has no database-backed Spring
  Session configuration, so session creation has no expected business-database
  row effect. Logout returned 204 and a subsequent member request returned
  401. CSRF cookie values were not retained or emitted.

## Blocked operations

These three operations were blocked, not passed: `recordShipmentProgress`,
`recordReturnShipmentProgress`, and `decideReturnAcceptance`. The isolated run
did not provision an `ADMIN` with `shipping:manage`; no elevated identity was
created or assumed.

## Supplemental direct-HTTP execution

The 23 previously unrun, non-privileged operation IDs were exercised against
the OpenAPI paths using synthetic member, address, catalogue, coupon, points,
order, and return state:

- Orders and purchase state: `payForOrder`, `getCheckoutQuote`, `placeOrder`,
  `cancelOrder`, `getOrderCancellation`, `requestOrderReturn`,
  `listOrderReturns`, `getOrder`, `buyAgain`, and `submitBookReview`.
- Cart/benefit mutations: `setCartItemQuantity`, `removeCartItem`,
  `setCartCoupon`, `clearCartCoupon`, `setCartPoints`, and `clearCartPoints`.
- Member-state mutations: `logout`, `addBookToWishlist`,
  `removeBookFromWishlist`, `followWriter`, `unfollowWriter`,
  `updateMemberAddress`, and `setDefaultMemberAddress`.

All 23 returned their documented success status. The direct-HTTP run parsed
body-bearing responses and checked key response fields and state read-backs;
it did not execute the collection's Inso after-response scripts or perform a
full JSON Schema validation. The operation-to-case mapping records the
distinction between the manual API outcome and the Inso collection-run status.

## Iteration notes and cleanup

Before the final stable run, collection iterations exposed and corrected
duplicate request IDs, a registration body using the wrong local password
variable, and JSON `Accept` headers on bodyless 204 operations. The final
collection uses unique request IDs, the matching placeholder variable, and
`Accept: */*` where a response has no body. The final 21-operation run passed.

One initial supplemental `setDefaultMemberAddress` call returned 405. A
focused retry and the complete direct-HTTP flow returned the expected 200
using `Accept: */*`; no product code change was made and the initial response's
cause was not isolated.

The supplemental environment used backend PID 9924 and its run-owned
PostgreSQL container. The stop script reported that the backend and container
were stopped/removed. Post-cleanup verification found
`state_file_exists=False`, `port_8080_listeners=0`, and
`run_container_exists=False`. The separate startup shell then exited 1 because
its trailing `/api/v1/health` probe could no longer connect after cleanup;
the API requests and database audit had already completed.

The targeted per-write run used backend PID 40408 and container
`bw-e2e-12f6ea0cc22c40478f20dc512623013f`. The stop script reported the
backend stopped and container removed; verification found no run state file,
no listener on port 8080, and no run-owned container. Its temporary backend
logs were removed.
