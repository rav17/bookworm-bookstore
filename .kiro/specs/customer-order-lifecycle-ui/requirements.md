# Requirements Document

## Introduction

Migrated from `specs/011-customer-order-lifecycle-ui/spec.md`. Feature title: Customer Order Lifecycle UI.

**Feature Branch**: Not created

**Created**: 2026-12-10

**Status**: Specification, plan, tasks, and implementation scope approved;
implemented and regression-verified on 2026-12-11. Final reviewer acceptance
and publication remain pending.

**Input**: User selected the next bounded scope: the F-009 customer-facing cancellation, returns, and shipping UI increment, using the existing F-007 capabilities.

### Assumptions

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

## Glossary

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

## Requirements

### Requirement 1: Cancel an eligible order

**User Story:** As a signed-in shopper, I want to request cancellation of an eligible order and see the cancellation and refund result, so that I can cancel in time and know the state of my refund.

**Priority:** P1

**Notes**

- A signed-in shopper opens their order, requests cancellation while it is
  eligible, confirms the intent, and sees that the order was cancelled and
  whether its refund is pending, processing, unknown, failed, completed, or not
  required.
- **Why this priority**: Cancellation is a time-sensitive customer action, and
  the order state and refund state must remain distinct and accurate.
- **Independent Test**: Exercise an eligible confirmed order, a server-rejected
  late or otherwise ineligible order, and a response-lost/retry case. Verify
  that the displayed order and refund progress match the service state and that
  the shopper cannot cause an accidental duplicate cancellation.

#### Acceptance Criteria

1. WHILE a signed-in shopper owns a confirmed order, WHEN they choose cancellation and explicitly confirm it THEN THE System SHALL submit the request once and display the authoritative cancellation and refund result.
2. WHILE the server rejects cancellation because the order is late, shipped, or otherwise ineligible, WHEN the shopper views the result THEN THE System SHALL display a clear non-success message, refresh the order state, and not claim that a refund or cancellation occurred.
3. WHILE a cancellation response is lost or its outcome is uncertain, WHEN the shopper retries or reloads THEN THE System SHALL reconcile the existing cancellation before permitting a new intent and SHALL NOT represent an uncertain result as success.
4. WHILE an order is already cancelled or is not in a cancellable state, WHEN its detail is displayed THEN THE System SHALL NOT offer a new cancellation, and any existing refund progress SHALL remain visible.
5. THE System SHALL make the order lifecycle actions and private progress available only to the signed-in owner of the order, and SHALL direct guests to sign in before accessing private order information. (FR-001)
6. THE System SHALL require the shopper to explicitly confirm a cancellation before it is submitted, and SHALL base the displayed cancellation outcome on the authoritative service response, not a client-side eligibility calculation. (FR-002)
7. THE System SHALL let the shopper distinguish the order's cancelled state from its refund state, including pending, processing, unknown, failed, succeeded, and not-required outcomes. (FR-003)
8. THE System SHALL NOT show a rejected or uncertain cancellation as successful, and SHALL let the shopper reconcile current order and cancellation state before retrying. (FR-004)
9. THE System SHALL reconcile a cancellation or return with an uncertain response using the existing order lifecycle information before a new intent is started, and repeating the same intent SHALL NOT result in a false success or duplicate customer action. (FR-008)
10. IF the shopper's session expires while cancellation or return is being submitted THEN THE System SHALL clear private order information and require fresh sign-in before continuing. (Edge case)
11. IF two rapid submits occur, the page is rerendered, or the browser is refreshed after a timeout THEN THE System SHALL NOT show the shopper a false success or create a duplicate operation. (Edge case)
12. IF cancellation is rejected at the eligibility boundary or races with shipment THEN THE System SHALL show the server's final state. (Edge case)
13. IF a cancellation or return read yields not-found for a missing or non-owned order THEN THE System SHALL NOT reveal private data. (Edge case)
14. THE System SHALL, in all tested cancellation cases, display final order and refund states that match the latest service response, and a rejected or uncertain request SHALL produce zero false success messages. (SC-001)
15. THE System SHALL, in repeated-submit, refresh, and lost-response tests, produce no duplicate cancellation or return request from one shopper intent. (SC-002)
16. THE System SHALL, in unauthenticated and non-owner cases, disclose no order, cancellation, return, address, or refund details. (SC-006)

### Requirement 2: Request and follow an eligible return

**User Story:** As a signed-in shopper, I want to request a return of eligible physical items and follow its shipment and refund progress, so that I have a clear self-service path for returns and an honest view while goods or refunds are pending.

**Priority:** P2

**Notes**

- A signed-in shopper opens a delivered order, selects eligible physical
  quantities and a return reason, submits the request, and can later review its
  instructions, shipment progress, and refund status.
- **Why this priority**: Shoppers need a clear self-service path for eligible
  returns and an honest view of progress while goods or refunds are pending.
- **Independent Test**: Exercise a delivered order with physical and digital
  lines, submit a partial return for an allowed reason, and review the returned
  request and its subsequent progress. Also test server rejection and an
  uncertain submission outcome.

#### Acceptance Criteria

1. WHILE a signed-in shopper owns a delivered order with physical items, WHEN they select a permitted reason and valid partial quantities and confirm THEN THE System SHALL display the return request returned by the service, including its selected quantities and instructions.
2. WHILE the order is not delivered, a line is digital, or requested quantities/reason are no longer eligible, WHEN the shopper submits or reviews the request THEN THE System SHALL NOT claim success and SHALL present the service's rejection without changing the order snapshot.
3. WHILE a return submission has an uncertain outcome, WHEN the shopper retries or reloads THEN THE System SHALL reconcile existing return requests and preserve the same user intent rather than creating a duplicate request.
4. WHILE a return is requested, in transit, received, accepted, rejected, awaiting refund, or refunded, WHEN the shopper views the order THEN THE System SHALL show return shipment progress and refund progress separately from the original order and payment history.
5. WHILE a return has no refund yet or has no cash amount to refund, WHEN its details are shown THEN THE System SHALL NOT present missing or not-yet-determined values as zero or as a completed refund.
6. THE System SHALL let the shopper choose a supported return reason and request whole-number quantities for physical lines without exceeding the order's original line quantities. (FR-005)
7. THE System SHALL treat the server as authoritative for return eligibility, cumulative quantities, acceptance, refund amounts, and points re-credits; the UI SHALL display rejection and returned values without inventing or recalculating them. (FR-006)
8. THE System SHALL let the shopper distinguish each return's status, return-shipment instructions/progress, refund status, and any values the service has actually supplied. (FR-007)
9. THE System SHALL keep the original order, payment, address, and item snapshots visible and unchanged by cancellation or return presentation. (FR-011)
10. IF a return shipment has no tracking reference THEN THE System SHALL keep instructions and state visible without inventing a carrier or tracking link. (Edge case)
11. IF a refund status is unknown, processing, failed, or not required THEN THE System SHALL keep it distinct from order/return status and SHALL NOT imply cash movement that has not been confirmed. (Edge case)
12. THE System SHALL let every supported return reason and valid partial-quantity selection be submitted, and SHALL show invalid service outcomes without claiming acceptance. (SC-003)
13. THE System SHALL let shoppers identify each return's shipment and refund progress separately from the original order and payment state in all covered status cases. (SC-004)

### Requirement 3: Understand shipment progress

**User Story:** As a shopper reviewing an order, I want to understand whether it is awaiting fulfillment, shipped, or delivered and to tell an approximate delivery estimate from a guarantee, so that I am not confused or promised a carrier-backed date the service does not provide.

**Priority:** P2

**Notes**

- A shopper reviewing an order can understand whether it is awaiting
  fulfillment, shipped, or delivered, and can distinguish an approximate
  delivery estimate from a guarantee.
- **Why this priority**: Clear shipment information reduces confusion without
  promising a carrier-backed delivery date that the service does not provide.
- **Independent Test**: Display order details for confirmed, shipped, delivered,
  and digital-only orders; verify the customer-facing status, status history,
  and estimate wording against the returned order data.

#### Acceptance Criteria

1. WHILE a physical order has an approximate delivery date, WHEN the shopper reviews its details THEN THE System SHALL label the date as an estimate and not a guarantee.
2. WHILE shipment status has changed to shipped or delivered, WHEN the shopper reviews order history or details THEN THE System SHALL make the current state and available status timeline understandable and reflect the server data.
3. WHILE an order is digital-only or no delivery estimate is available, WHEN the shopper views it THEN THE System SHALL NOT show a fabricated shipment date or physical-delivery promise.
4. WHILE a shopper reviews order or return progress, WHEN the available information is displayed THEN THE System SHALL NOT present operational shipment or return-decision controls or unsupported carrier tracking.
5. THE System SHALL present confirmed, shipped, delivered, and cancelled states in order history and details in clear customer language while preserving the server-provided status timeline. (FR-009)
6. THE System SHALL keep any delivery date shown explicitly approximate, and SHALL NOT invent a date, carrier, delivery promise, shipment event, refund amount, or return outcome when the service has not supplied it. (FR-010)
7. THE System SHALL NOT expose operational shipment/return controls, weaken existing sign-in, identity, and request-protection rules, or add a live carrier or payment integration. (FR-012)
8. THE System SHALL label all covered physical-delivery dates as approximate, and digital-only orders and unavailable estimates SHALL show no invented date. (SC-005)

## Unmapped Content

### Scope and Review Boundary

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
