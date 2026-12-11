# Feature Specification: Customer Order Lifecycle UI

**Feature Branch**: Not created

**Created**: 2026-12-10

**Status**: Specification, plan, tasks, and implementation scope approved;
implemented and regression-verified on 2026-12-11. Final reviewer acceptance
and publication remain pending.

**Input**: User selected the next bounded scope: the F-009 customer-facing cancellation, returns, and shipping UI increment, using the existing F-007 capabilities.

## Scope and Review Boundary

This is a follow-up increment to F-009, not a new numbered item in the
approved solution roadmap. It adds customer-facing order lifecycle actions
and progress to the existing order-history and order-detail journeys.

The user approved specification, planning, revised tasks/analysis, and then
implementation in sequence. This records the existing authorizations, not a
new approval of the finished code or architecture views. No additional
specification owner or reviewer assignment has been confirmed for this
increment.

In scope:

- Allow a signed-in shopper to request cancellation of an eligible confirmed
  order and review cancellation/refund progress.
- Allow a signed-in shopper to request a return of eligible physical items
  from a delivered order, including partial quantities, and review return,
  shipment, and refund progress.
- Present shipment status in understandable customer language and retain the
  clearly approximate delivery estimate already shown with the order.
- Preserve the existing order, payment, address, and line-item snapshots.

Out of scope:

- Changes to service behavior, eligibility rules, stored data, pricing,
  payment/refund processing, or shipment operations.
- Administrative shipment and return-decision screens, staff provisioning,
  or a live carrier integration.
- F-008 recommendations, review, wishlist, and writer-following screens.
- Production hosting, deployment, repository publication, or reviewer access.
- The separately observed basket-count display issue after checkout.

Eligibility and financial outcomes remain server-authoritative. The UI does
not calculate cancellation or return eligibility, refund amounts, or points
re-credits, and must not present an action as successful until the existing
service confirms it.

## User Scenarios & Testing

### User Story 1 - Cancel an eligible order (Priority: P1)

A signed-in shopper opens their order, requests cancellation while it is
eligible, confirms the intent, and sees that the order was cancelled and
whether its refund is pending, processing, unknown, failed, completed, or not
required.

**Why this priority**: Cancellation is a time-sensitive customer action, and
the order state and refund state must remain distinct and accurate.

**Independent Test**: Exercise an eligible confirmed order, a server-rejected
late or otherwise ineligible order, and a response-lost/retry case. Verify
that the displayed order and refund progress match the service state and that
the shopper cannot cause an accidental duplicate cancellation.

**Acceptance Scenarios**:

1. **Given** a signed-in shopper owns a confirmed order, **when** they choose
   cancellation and explicitly confirm it, **then** the interface submits the
   request once and displays the authoritative cancellation and refund result.
2. **Given** the server rejects cancellation because the order is late,
   shipped, or otherwise ineligible, **when** the shopper views the result,
   **then** the interface displays a clear non-success message, refreshes the
   order state, and does not claim that a refund or cancellation occurred.
3. **Given** a cancellation response is lost or its outcome is uncertain,
   **when** the shopper retries or reloads, **then** the interface reconciles
   the existing cancellation before permitting a new intent and does not
   represent an uncertain result as success.
4. **Given** an order is already cancelled or is not in a cancellable state,
   **when** its detail is displayed, **then** no new cancellation is offered
   and any existing refund progress remains visible.

### User Story 2 - Request and follow an eligible return (Priority: P2)

A signed-in shopper opens a delivered order, selects eligible physical
quantities and a return reason, submits the request, and can later review its
instructions, shipment progress, and refund status.

**Why this priority**: Shoppers need a clear self-service path for eligible
returns and an honest view of progress while goods or refunds are pending.

**Independent Test**: Exercise a delivered order with physical and digital
lines, submit a partial return for an allowed reason, and review the returned
request and its subsequent progress. Also test server rejection and an
uncertain submission outcome.

**Acceptance Scenarios**:

1. **Given** a signed-in shopper owns a delivered order with physical items,
   **when** they select a permitted reason and valid partial quantities and
   confirm, **then** the interface displays the return request returned by
   the service, including its selected quantities and instructions.
2. **Given** the order is not delivered, a line is digital, or requested
   quantities/reason are no longer eligible, **when** the shopper submits or
   reviews the request, **then** the interface does not claim success and
   presents the service's rejection without changing the order snapshot.
3. **Given** a return submission has an uncertain outcome, **when** the
   shopper retries or reloads, **then** the interface reconciles existing
   return requests and preserves the same user intent rather than creating a
   duplicate request.
4. **Given** a return is requested, in transit, received, accepted, rejected,
   awaiting refund, or refunded, **when** the shopper views the order,
   **then** return shipment progress and refund progress are shown separately
   from the original order and payment history.
5. **Given** a return has no refund yet or has no cash amount to refund,
   **when** its details are shown, **then** missing or not-yet-determined
   values are not presented as zero or as a completed refund.

### User Story 3 - Understand shipment progress (Priority: P2)

A shopper reviewing an order can understand whether it is awaiting
fulfillment, shipped, or delivered, and can distinguish an approximate
delivery estimate from a guarantee.

**Why this priority**: Clear shipment information reduces confusion without
promising a carrier-backed delivery date that the service does not provide.

**Independent Test**: Display order details for confirmed, shipped, delivered,
and digital-only orders; verify the customer-facing status, status history,
and estimate wording against the returned order data.

**Acceptance Scenarios**:

1. **Given** a physical order has an approximate delivery date, **when** the
   shopper reviews its details, **then** the date is labelled as an estimate
   and not a guarantee.
2. **Given** shipment status changes to shipped or delivered, **when** the
   shopper reviews order history or details, **then** the current state and
   available status timeline are understandable and reflect the server data.
3. **Given** an order is digital-only or no delivery estimate is available,
   **when** the shopper views it, **then** no fabricated shipment date or
   physical-delivery promise is shown.
4. **Given** a shopper reviews order or return progress, **when** the
   available information is displayed, **then** no operational shipment or
   return-decision controls or unsupported carrier tracking are presented.

### Edge Cases

- The shopper's session expires while cancellation or return is being
  submitted; private order information is cleared and fresh sign-in is
  required before continuing.
- Two rapid submits occur, the page is rerendered, or the browser is
  refreshed after a timeout; the shopper must not be shown a false success or
  create a duplicate operation.
- Cancellation is rejected at the eligibility boundary or races with
  shipment; the server's final state is shown.
- A return contains both physical and digital lines, a partial quantity, an
  invalid reason, or quantities already committed to another return.
- Return shipment has no tracking reference; instructions and state remain
  visible without inventing a carrier or tracking link.
- Refund status is unknown, processing, failed, or not required; it remains
  distinct from order/return status and does not imply cash movement that has
  not been confirmed.
- A cancellation or return read yields not-found for a missing or
  non-owned order; no private data is revealed.

## Requirements

### Functional Requirements

- **FR-001**: The order lifecycle actions and private progress MUST be
  available only to the signed-in owner of the order. Guests MUST be directed
  to sign in before accessing private order information.
- **FR-002**: The shopper MUST explicitly confirm a cancellation before it is
  submitted. The displayed cancellation outcome MUST be based on the
  authoritative service response, not a client-side eligibility calculation.
- **FR-003**: The shopper MUST be able to distinguish the order's cancelled
  state from its refund state, including pending, processing, unknown, failed,
  succeeded, and not-required outcomes.
- **FR-004**: A rejected or uncertain cancellation MUST NOT be shown as
  successful. The shopper MUST be able to reconcile current order and
  cancellation state before retrying.
- **FR-005**: The shopper MUST be able to choose a supported return reason
  and request whole-number quantities for physical lines without exceeding
  the order's original line quantities.
- **FR-006**: The server MUST remain authoritative for return eligibility,
  cumulative quantities, acceptance, refund amounts, and points re-credits;
  the UI MUST display rejection and returned values without inventing or
  recalculating them.
- **FR-007**: The shopper MUST be able to distinguish each return's status,
  return-shipment instructions/progress, refund status, and any values the
  service has actually supplied.
- **FR-008**: A cancellation or return with an uncertain response MUST be
  reconciled using the existing order lifecycle information before a new
  intent is started; repeating the same intent MUST NOT result in a false
  success or duplicate customer action.
- **FR-009**: Order history and details MUST present confirmed, shipped,
  delivered, and cancelled states in clear customer language while preserving
  the server-provided status timeline.
- **FR-010**: Any delivery date shown MUST remain explicitly approximate.
  The UI MUST NOT invent a date, carrier, delivery promise, shipment event,
  refund amount, or return outcome when the service has not supplied it.
- **FR-011**: The original order, payment, address, and item snapshots MUST
  remain visible and unchanged by cancellation or return presentation.
- **FR-012**: The feature MUST NOT expose operational shipment/return
  controls, weaken existing sign-in, identity, and request-protection rules,
  or add a live carrier or payment integration.

### Key Entities

- **Order snapshot**: The immutable purchased items, address, totals, current
  status, and status history shown to its owner.
- **Cancellation outcome**: The accepted cancellation result and its separate
  refund status and confirmed amount.
- **Return request**: The shopper's selected reason and quantities together
  with the authoritative return status and instructions.
- **Return shipment progress**: The available state of instructions,
  transit, receipt, or closure for a return.
- **Refund progress**: The authoritative state and supplied amounts/points
  for cancellation or accepted-return refunds.

## Success Criteria

### Measurable Outcomes

- **SC-001**: In all tested cancellation cases, the final displayed order and
  refund states match the latest service response; a rejected or uncertain
  request produces zero false success messages.
- **SC-002**: In repeated-submit, refresh, and lost-response tests, one
  shopper intent produces no duplicate cancellation or return request.
- **SC-003**: Every supported return reason and valid partial-quantity
  selection can be submitted; invalid service outcomes are shown without
  claiming acceptance.
- **SC-004**: Shoppers can identify each return's shipment and refund
  progress separately from the original order and payment state in all
  covered status cases.
- **SC-005**: All covered physical-delivery dates are labelled approximate;
  digital-only orders and unavailable estimates show no invented date.
- **SC-006**: Unauthenticated and non-owner cases disclose no order,
  cancellation, return, address, or refund details.

## Assumptions

- Existing F-007 service behavior and its documented customer information are
  authoritative for eligibility, order/return status, shipment progress,
  refund outcomes, and monetary values.
- Existing signed-in session handling, order history/detail routes, shared
  error presentation, and session-expiry protections are reused.
- The UI may explain server rejection, but does not calculate the 48-hour
  cancellation window, seven-day return window, shipping, refund allocation,
  or points re-credit.
- A customer-facing return shipment view uses only instructions and progress
  supplied by the existing service; operational controls and carrier
  integrations remain excluded.
- Existing F-009 MVP behavior and the F-007 delivery tariff, backend
  workflows, and immutable purchase snapshots are preserved.
