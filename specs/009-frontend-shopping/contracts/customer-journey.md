# F-009 Customer Journey and API Contract Map

This is a planning map, not an edited OpenAPI contract or a new API. Existing
operations are consumed as currently defined in `api/openapi.yaml`. The one
proposed contract delta is the additive book-format identifier below.

## Proposed contract delta: format identity

Current `BookFormat` requires `format` and `price`; `PUT /api/v1/cart/items/{bookFormatId}`
requires the UUID that the book-detail response currently omits. Add the
existing identifier to each format in `BookDetail.formats[]`:

```yaml
BookFormat:
  type: object
  additionalProperties: false
  required: [id, format, price]
  properties:
    id:
      type: string
      format: uuid
    format:
      type: string
      maxLength: 32
    price:
      $ref: '#/components/schemas/Price'
```

This proposal is limited to the public book-detail format schema/read
projection. It is not yet implemented. Preserve existing visibility checks,
format label, price and response meaning; do not expose exact stock. Verify
strict existing consumers because `additionalProperties` is false. No database
migration or new endpoint is proposed.

## Journey-to-contract mapping

| Journey / requirements | Existing API contract | Required UI behavior and verification |
|---|---|---|
| US1 discovery; FR-001, FR-002, FR-003, FR-004 | `GET /api/v1/home`, `/categories`, `/publishers`, `/books`, `/books/{bookId}`, `/books/{bookId}/related` | Keep filters/sort/page in the URL; search uses only supported query parameters. Preserve navigation state to/from detail. Handle absent optional values as unavailable and restricted/missing detail identically. Use `BookDetail.formats[].id` (proposed delta) for add-to-cart. |
| US2 session; FR-004, FR-005, FR-006, FR-018 | `GET /api/v1/csrf`, `POST /api/v1/members`, `POST /api/v1/auth/session`, `POST /api/v1/auth/logout`, `GET /api/v1/members/me` | Use the server session, bootstrap CSRF before unsafe calls, and submit the cookie/header pair. Registration is not sign-in. After sign-in, show the server's transferred basket once. On logout/expiry/account change, cancel private requests and clear cache/recovery metadata. Do not retain passwords or credentials. |
| US3 basket/benefits; FR-007, FR-008, FR-016 | `GET /api/v1/cart`, `PUT`/`DELETE /api/v1/cart/items/{bookFormatId}`, `PUT`/`DELETE /api/v1/cart/coupon`, `PUT`/`DELETE /api/v1/cart/points` | Display the returned basket and full server-calculated breakdown. Do not reserve stock or calculate totals locally. Preserve unavailable lines and make supported correction/removal available. Show member-only benefit eligibility as preview until the server confirms the operation. |
| US3 addresses/quote; FR-009, FR-010 | `GET`/`POST /api/v1/members/me/addresses`, `GET`/`PATCH`/`DELETE /api/v1/members/me/addresses/{addressId}`, `PUT /api/v1/members/me/addresses/{addressId}/default`, `GET /api/v1/checkout/quote` | Use only current-member addresses. Validate fields from typed errors and keep safe form input transiently. Require an address for physical formats only. Re-quote after changes and require fresh confirmation after stale-review rejection. |
| US4 placement; FR-010, FR-011 | `POST /api/v1/orders` with quoted UUID `Idempotency-Key` and the current review token/address instructions | Persist minimal same-intent metadata before sending; replay the same key/body after interruption. Never show an order success before an authoritative order response. A stale/invalid review requires a new quote and explicit user confirmation. |
| US4 mock payment; FR-011, FR-012, FR-013 | `POST /api/v1/orders/{orderId}/payments` with quoted UUID `Idempotency-Key`; `GET /api/v1/orders/{orderId}` for current order status | Only the existing four simulated methods and mock outcomes; no real payment fields. Same-key replay is the unresolved-status/recovery action. A replacement mock token is ignored by the existing contract. Distinguish success, decline, processing/unknown, expired, not-required and compensation; a new declined-payment attempt needs a new explicit user action/key. Zero-payable completion skips payment. |
| US5 history/detail/resume; FR-004, FR-013, FR-014 | `GET /api/v1/orders` (paginated), `GET /api/v1/orders/{orderId}`, and the existing payment operation for an eligible pending order | Render only owner-authorized order snapshots/status history and newest-first pages. Resume only when the server says payment is eligible; refresh status before offering recovery. Preserve F-007 status values as returned. |
| US5 Buy Again; FR-011, FR-015 | `POST /api/v1/orders/{orderId}/buy-again` with quoted UUID `Idempotency-Key`; `GET /api/v1/cart` | Same-key retry returns current basket without duplicate merge. Show all-or-nothing unavailable details. Today's prices/availability apply; do not copy order address, coupon, points, or payment. Do not create an order or payment. |
| All journeys; FR-016, FR-017, FR-018, FR-019 | Existing typed response and RFC 9457 Problem Details contracts; protected operations retain existing session/CSRF/ownership behavior | Represent loading, empty, validation, unauthorized/forbidden, unavailable-service, pending, success and failure distinctly. Do not hide malformed/unexpected responses. Meet accessibility and storage/privacy invariants. Existing endpoints/security remain intact except the narrow detail-format read addition. |

## Explicit non-contract changes

- No payment-status, generic recovery, frontend configuration, fixture, or
  deployment endpoint is added.
- No price, payable amount, owner, order status, eligibility, or stock
  authority moves to the browser.
- No raw payment credentials or real payment gateway are introduced.
- No wishlist, review submission/reading, recommendations, writer-follow,
  cancellation, return, operations/admin, or delivery workflow screen is
  added in this increment.

## Acceptance and regression mapping

| Acceptance target | Evidence required after implementation |
|---|---|
| US1/AC1–AC5; FR-001–FR-004; SC-002 | Browser search/filter/detail/back journey; correct UUID reaches the basket; empty/optional/restricted states; contract/provider regression keeps existing fields and visibility. |
| US2/AC1–AC5; FR-004–FR-006, FR-018; SC-004 | Registration/sign-in/sign-out/reload/account-switch/session-expiry journeys; one basket transfer; no stale private response or prohibited browser/log value. |
| US3/AC1–AC5; FR-007–FR-009, FR-016 | Basket/benefits/address journeys for guest/member, physical/digital-only cases, errors and server totals. |
| US4/AC1–AC5; FR-010–FR-013; SC-001, SC-003 | Physical, digital-only and zero-payable journeys; stale review; repeated click/interrupted response/reload with one original key; each mock result and compensation state; no false confirmation. |
| US5/AC1–AC4; FR-011, FR-014–FR-015; SC-002–SC-003 | Owner-only history/detail, eligible pending payment recovery and Buy Again with same-key interruption; unavailable line is all-or-nothing and no order/payment is created. |
| FR-017; SC-005 | Automated axe scans on every in-scope journey page and relevant interactive state plus manual keyboard/focus review, dark-theme contrast/target measurements and 320 CSS px reflow check. |
| FR-019; SC-006 | Run the selected full backend regression suite and link the existing-field/visibility/idempotency test evidence; report every unrun check explicitly. |
