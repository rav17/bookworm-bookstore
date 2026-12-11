# Customer Order Lifecycle UI: Client Data Model

This design reuses the service-owned F-007 models. It introduces no database
entity, migration, or public API schema.

## Existing service models

| Model | Source | Client use |
|---|---|---|
| `Order` | OpenAPI `components/schemas/Order` | Existing immutable purchase snapshot, owner-visible order status/history, physical/digital line classification, optional approximate delivery date. |
| `OrderCancellation` | OpenAPI `components/schemas/OrderCancellation` | Accepted cancellation state and separate refund status, amount, and currency. |
| `OrderReturnPage` | OpenAPI `components/schemas/OrderReturnPage` | List of the owner's return requests; an empty `items` list means there is no return request to display. |
| `OrderReturn` | OpenAPI `components/schemas/OrderReturn` | Reason, requested/accepted quantities, return status, optional shipment progress, instructions, nullable refund amount/points, and refund status. |

The OpenAPI-generated TypeScript schema remains the source of client types.
Do not duplicate these service response structures in feature-local types.

## Client-only view state

### Return draft

- `reason`: one of `DAMAGED`, `DEFECTIVE`, or `INCORRECT`.
- `lines`: selected order line IDs (`bookFormatId`) and requested whole-number
  quantities.
- Draft validity requires at least one selected physical line and a quantity
  from 1 through that line's original purchased quantity.
- Draft values are not an eligibility decision. The service validates
  delivery date, cumulative prior returns, and current returnability.

### Recovery intent

Add discriminated variants to the existing `RecoveryOperation` union:

- Cancellation: `kind`, UUID `key`, UUID `orderId`.
- Return: `kind`, UUID `key`, UUID `orderId`, supported `reason`, and
  `{ bookFormatId, quantity }[]`.

Keep the existing versioned store and member identity boundary. Validate
allowed fields and value ranges; do not store API responses, full order data,
address/contact data, credentials, CSRF values, free-text notes, or payment
details. The same key cannot be associated with changed instructions. Remove
the operation after a definitive server outcome or existing session cleanup.

## State and validation rules

1. The authenticated member's existing order query must succeed before
   lifecycle data is displayed or action recovery is attempted.
2. Cancellation submission has no request body; it uses the stored key. A
   cancellation read returning 404 after a successful owner order read is
   treated as no cancellation yet. Other read failures are visible and keep
   any recovery operation intact.
3. Return submission requires a supported reason and one or more valid
   physical lines. Digital lines are excluded from selectable quantities.
4. `Order.status`, cancellation/return status, shipment status, and refund
   status remain separate dimensions. No status is inferred from another.
5. Null or missing amounts/points/estimates remain unavailable or pending;
   they are not rendered as zero.
6. The server owns cancellation/return eligibility, cumulative quantities,
   acceptance, delivery estimate, refund math, and points re-credit.

## Lifecycle transitions

For either write:

`idle → review → intent persisted → POST → authoritative response → refresh`

If the POST result is uncertain:

`POST uncertain → preserve exact intent → owner-scoped GET →`

- existing server operation found: render it and remove the saved intent;
- no operation found: offer retry with the exact same key and payload;
- read failed: keep intent and show an explicit reconciliation error.

A definitive service rejection is not success; refresh the order and present
the service error without fabricating a cancellation, return, refund, or
shipment result.
