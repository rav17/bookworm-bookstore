# Customer Order Lifecycle UI Contract

## Routes and access

- `/orders`: retain the signed-in member's paginated order history and add
  customer-friendly order-status labels without changing the existing
  snapshot or route behavior.
- `/orders/:orderId`: retain the current order detail and immutable purchase
  snapshot; add lifecycle action/progress panels for the authenticated owner.
- Guests are directed to sign in before private order data is fetched or
  displayed. Missing and non-owned orders use the existing non-disclosing
  not-found behavior.
- Guest and non-owner attempts must reveal no order, address, cancellation,
  return, shipment, or refund details.

No new route, backend endpoint, or staff-facing UI is introduced.

## Customer-facing status labels

Keep the service enum as the source of truth and render these concise labels:

| Service state | Customer label |
|---|---|
| `PENDING_PAYMENT` | Payment pending |
| `CONFIRMED` | Confirmed |
| `SHIPPED` | Shipped |
| `DELIVERED` | Delivered |
| `CANCELLED` | Cancelled |
| `EXPIRED` | Payment window expired |
| Return `REQUESTED` | Return requested |
| Return `IN_TRANSIT` | Return in transit |
| Return `RECEIVED` | Return received |
| Return `ACCEPTED` | Return accepted |
| Return `REJECTED` | Return not accepted |
| Return `REFUND_PENDING` | Refund pending |
| Return `REFUNDED` | Refund completed |
| Refund `NOT_STARTED` | Refund not started |
| Refund `NOT_REQUIRED` | No refund required |
| Refund `PENDING` | Refund pending |
| Refund `PROCESSING` | Refund processing |
| Refund `UNKNOWN` | Refund outcome not confirmed |
| Refund `FAILED` | Refund failed |
| Refund `SUCCEEDED` | Refund completed |

For return-shipment status, use “Instructions issued”, “Return in transit”,
“Return received”, and “Return shipment closed” for
`INSTRUCTIONS_ISSUED`, `IN_TRANSIT`, `RECEIVED`, and `CLOSED`, respectively.
Do not collapse the return status, return-shipment status, and refund status
into one label.

## Existing service boundary

Use the shared authenticated API client and existing generated types:

| Purpose | Existing operation |
|---|---|
| Read owner order | `GET /api/v1/orders/{orderId}` |
| Read cancellation/refund | `GET /api/v1/orders/{orderId}/cancellation` |
| Request cancellation | `POST /api/v1/orders/{orderId}/cancellation` with the existing `Idempotency-Key`; no body |
| Read returns/shipment/refund | `GET /api/v1/orders/{orderId}/returns` |
| Request return | `POST /api/v1/orders/{orderId}/returns` with the existing `Idempotency-Key` and `reason` plus line quantities |

Operations endpoints for outbound shipment, return shipment, and return
decisions are test setup only and must never be exposed as customer controls.

## User interaction contract

### Cancellation

- Offer the action for a confirmed order without calculating the 48-hour
  eligibility window. The server remains authoritative and may reject it.
- Require a separate, clearly labelled confirmation before POST.
- Disable duplicate submission while the request is pending.
- Show the accepted order cancellation separately from refund state and
  service-supplied refund amount.
- On rejection, refresh order state and show an explicit non-success error.
- On uncertain outcome, retain the exact idempotency key, reconcile through
  the owner cancellation read, and retry only with the same key if no result
  is found.

### Returns

- Present a return request only for a delivered order with physical lines;
  the service still decides the 7-day window and cumulative eligibility.
- Allow only the service's supported reasons and whole-number physical line
  quantities within the original quantity.
- Present a review of reason and selected quantities before submission.
- Show each returned request's status, available shipment status and
  instructions, refund status, and only supplied amounts/points.
- Keep order, return-shipment, and refund progress distinct. Do not show
  null/missing amounts as zero.
- Reconcile uncertain submission through the return list before offering a
  same-key retry.

### Shipment and preserved detail

- Retain the current estimate disclaimer (“this is an estimate, not a
  guarantee”) and status history.
- Show no fabricated carrier, tracking reference, date, shipment event, or
  delivery promise. Digital-only orders have no physical shipment estimate.
- Keep purchased titles, formats, quantities, original prices, totals,
  address snapshot, payment history, and prior behavior unchanged.

## Loading and accessibility behavior

- Use the current order loading, error, and non-disclosing not-found
  conventions.
- Use semantic headings, labelled controls/fieldsets, associated field
  errors, keyboard-operable confirmation/review controls, and announced
  result/error status regions.
- Do not use a modal `aria-modal` pattern unless the implementation genuinely
  makes the background inert and provides correct focus management.
- The service response is the only success state; no optimistic state
  mutation or success toast before reconciliation.
