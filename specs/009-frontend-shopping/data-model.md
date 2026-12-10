# F-009 Shopping MVP Data Model

This is the planned frontend/API model, not a new database schema. The backend
and `api/openapi.yaml` remain authoritative. There is no migration or change to
business-data persistence.

## Server-owned entities and read models

| Entity/read model | Source and relationships | Validation/display invariants |
|---|---|---|
| Shopper session | Existing session/member endpoint; visitor is unauthenticated, member has a server-issued identity. | Never derive identity or ownership from URL/form/local state. On bootstrap, reload, logout, expiry or identity change, clear private cached views before rendering another identity. |
| Book detail and purchasable format | Catalogue detail response: book → `formats[]`; planned additive `id` on each format maps to the existing `book_format.id`. | Format selection uses this server UUID and server price. Do not infer identity, fabricate rating/stock/delivery data, or display inaccessible details. Optional values are unavailable when omitted, not zero. |
| Basket | Existing guest/member basket response with format lines and server summary. | Quantity is a positive whole number within API limits. Badge equals returned total quantity. Price/tax/delivery/discount/points/payable are display-only server values. Unavailable lines remain visible and correctable; basket is not stock reservation. |
| Benefit preview | Server-returned coupon/points selection and eligibility associated with the basket. | Preview is not redemption. Display the server's selected state, eligibility, available points and savings; do not calculate or claim benefits locally. |
| Saved address | Member-owned address returned by the existing address endpoints; checkout references an address UUID. | Only select an address returned for the current member. Keep address text only in transient form/query memory; do not put it in a URL or recovery envelope. Digital-only checkout needs no address. |
| Checkout review | Latest server-calculated basket, address, delivery estimate, totals and `reviewToken` fingerprint. | Require deliberate confirmation of current terms. A stale/invalid response invalidates the displayed review and requires a new quote and explicit confirmation. No client-side total or eligibility authority. |
| Order and payment result | Owner-authorized order list/detail and payment result/status from existing endpoints. | Render current status/history from server evidence. Only a definitive successful state is confirmed; declined, processing, unknown, expired and compensation states remain distinct. |
| Buy Again result | Existing all-or-nothing operation returns the current basket at current prices/availability. | A replay with the same key returns the current basket without re-applying additions. No source address, coupon, points, order or payment is copied. |

## Client-only state

| State | Location/lifetime | Rules |
|---|---|---|
| Catalogue search/filter/sort/page and return location; order-history page and size | URL query parameters/history. | Catalogue values are validated against supported API filters and preserved when opening/leaving a book detail. Order-history page/size are non-sensitive navigation state. Never serialize private order data or recovery metadata. |
| Open form values | React component/form memory. | Preserve safe values after validation errors where appropriate. Password and payment simulation values are transient and never logged or persisted. |
| Server query cache | TanStack Query memory. | Key private data by current member ID. Cancel in-flight queries and clear all private entries on logout, confirmed expiry or identity change. Propagate abort signals and ignore late responses from the previous identity. |
| Submission recovery envelope | Browser local storage, scoped under the current member UUID, only while that server session remains active. | Store only the fields below. Validate version/schema before use. If parsing, quota write or storage access fails, show an actionable error and do not send a protected write without its recovery record. Remove a record when its result is reconciled; remove all records for that owner on logout, detected expiry or identity mismatch. |

## Submission recovery record

The envelope is deliberately separate from server response/query data. The
canonical idempotency key is a UUID; serialize it as the quoted Structured
Fields string required by the existing contract.

```text
RecoveryStore
  version: 1
  memberId: UUID
  operations: RecoveryOperation[]

RecoveryOperation
  PlaceOrder
    kind: "place-order"
    key: UUID
    reviewToken: 64-character server fingerprint
    addressId?: UUID

  Payment
    kind: "payment"
    key: UUID
    orderId: UUID
    method: existing payment-method enum
    mockOutcome: approved | declined | processing | unknown

  Zero-payable Payment
    kind: "payment"
    key: UUID
    orderId: UUID
    notRequired: true

  BuyAgain
    kind: "buy-again"
    key: UUID
    orderId: UUID
```

The `reviewToken` is defined in OpenAPI as a stale-review fingerprint, not an
authorization credential. The optional address identifier and order
identifier are resource references, not private address/order contents. The
payment outcome is an enum, not the mock token. Generate the transient token
from the outcome only when sending the request.

For a zero-payable payment, persist the explicit `notRequired: true` variant
before the bodyless payment request. Do not add a method, mock outcome or
token; this record exists only to preserve the same idempotency key if the
response is interrupted.

**Never include** a password, session cookie/ID, CSRF token, mock payment
token, PAN/CVV, full API response, order/address contents, contact details,
price breakdown, or credentials. Do not log this envelope or the idempotency
header. Do not store a server response body to make a later screen appear
successful.

### Recovery lifecycle

1. Generate a new UUID only when the user deliberately starts a new protected
   action. Persist its envelope before making the request.
2. A timeout, reload, reopened page or interrupted response resumes the exact
   operation with the same key and same intent fields. Never convert an
   uncertain retry into a new key.
3. Keep the record while the server reports an unresolved state; provide a
   clear same-operation retry/status action. A definitive decline is
   reconciled; a new payment attempt requires an explicit new user action and
   key.
4. On logout, confirmed session expiry or a different authenticated member,
   clear the old owner's record and private query cache. A malformed record
   is never replayed; surface the problem and remove the invalid record.
5. On reload after a session has ended, do not resurrect that owner's browser
   state. Authenticate first and rebuild from owner-authorized server reads.

## State transitions

```text
Session: unknown -> guest | member(A)
         member(A) -> logging-out -> guest
         member(A) -> expired -> guest
         member(A) -> member(B) only after cache/recovery cleanup

Protected submission:
  no-intent -> persisted-intent -> sending -> unresolved
  unresolved -> same-key-retry -> definitive-result -> removed
  unresolved -> same-key-retry -> unresolved (retain intent)
  definitive decline -> user chooses new attempt -> new key/new intent
  session ends -> clear owner metadata; re-bootstrap from server reads
```

No client transition may mark an order paid or a Buy Again operation complete
without a matching authoritative response. Loading, empty, validation,
unauthorized/forbidden, unavailable-service, pending, success and failure are
separate visible states.

## Constraints and relationships

- One active session identity governs every private address, basket, benefit,
  order and recovery record.
- A `PlaceOrder` record refers to the current checkout fingerprint and, when
  required, one member-owned delivery address.
- A `Payment` record refers to one existing owner-authorized order; the
  server decides whether payment is currently eligible.
- A `BuyAgain` record refers to one existing owner-authorized order; the
  server decides current format availability and stock.
- The frontend does not persist catalogue, basket, address, checkout, order
  or payment response objects in application-managed persistent storage.
