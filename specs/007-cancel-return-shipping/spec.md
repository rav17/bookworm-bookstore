# Feature Specification: Cancel, Return & Shipping (F-007)

**Feature Branch**: Not created

**Created**: 2026-12-06

**Status**: Approved for implementation after cancellation idempotency clarification

**Input**: User direction to continue to the next requirement; delivery roadmap F-007 (ORD-04, ORD-05, SHP-01..03), existing Order/Payment behavior, and engineering standards.

## Clarifications

### Session 2026-12-06

- Q: How should the cash refund and points work for a partial return? → A: Pro-rate the cash refund and points re-credit across accepted returned units; allocate discounts, tax, and redeemed points proportionally; do not refund delivery.
- Q: Should cancellation include different client instructions to distinguish idempotency-key reuse? → A: Keep cancellation bodyless; matching retries replay the original result, and fingerprint-mismatch rejection is only a defensive guard if variable request data is introduced later.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Cancel an eligible order (Priority: P1)

A signed-in shopper cancels an order that is still eligible for cancellation and can see whether the cancellation and refund have completed.

**Why this priority**: A timely cancellation must stop fulfillment and avoid charging or refunding the same purchase more than once.

**Independent Test**: Use confirmed orders immediately before and after the cancellation cutoff, plus a shipped order. Verify owner access, cancellation outcome, order/benefit effects, and refund status.

**Acceptance Scenarios**:

1. **Given** the shopper owns a confirmed, not-yet-shipped order strictly before 48 hours after confirmation, **when** they request cancellation, **then** the order becomes cancelled once, stock and points are restored once, the coupon remains consumed, and at most one refund is started.
2. **Given** an order is beyond the cutoff, already shipped, already cancelled, or belongs to another shopper, **when** cancellation is requested, **then** it is rejected without changing the order, inventory, benefits, or refund state.
3. **Given** the same cancellation is submitted again after a timeout, **when** the original request has been accepted, **then** the original result is returned and no additional refund or reversal occurs.
4. **Given** the refund provider outcome is unknown, **when** the cancellation is revisited, **then** the original refund is reconciled and no second refund is initiated.

### User Story 2 - Review shipping cost and delivery estimate (Priority: P1)

A shopper can review the applicable delivery charge and an approximate delivery estimate for a physical purchase before committing to it.

**Why this priority**: The shopper needs to understand delivery cost and timing before accepting an order.

**Independent Test**: Compare quotes for physical and digital-only purchases, different supported destinations, and missing or unsupported destination data. Confirm the quoted amounts reconcile with the order's accepted terms.

**Acceptance Scenarios**:

1. **Given** a purchase containing physical items and a supported destination, **when** the shopper requests a delivery quote, **then** the existing F-004 delivery tariff is applied and the system returns a clearly approximate, deterministic local delivery estimate.
2. **Given** a digital-only purchase, **when** the shopper requests a delivery quote, **then** no physical delivery charge or shipment estimate is presented.
3. **Given** the shopper supplies or changes a destination, **when** a quote is calculated, **then** the server uses the saved/verified destination and current purchase details; client-supplied prices or delivery amounts cannot override the result.
4. **Given** a valid quote is used to place an order, **when** the order is confirmed, **then** its accepted delivery amount and estimate remain consistent with the quote unless the shopper is asked to review changed terms.

### User Story 3 - Request an eligible return (Priority: P2)

A signed-in shopper requests return of eligible items from a delivered order and can follow the return and refund outcome.

**Why this priority**: A clear return path lets a shopper resolve an eligible post-delivery issue without changing the original order record.

**Independent Test**: Use delivered and non-delivered orders, eligible and ineligible items, partial quantities, and repeated requests. Verify owner access, eligibility, one return request per selection, return-shipment progress, and refund reconciliation.

**Acceptance Scenarios**:

1. **Given** a shopper owns a delivered order and requests damaged, defective, or incorrect physical items within 7 calendar days of delivery, **when** they request a return, **then** eligible partial quantities are recorded once and the shopper receives the return status and shipment instructions.
2. **Given** an order is not delivered, the item or quantity is ineligible, or the request is outside the approved return window, **when** a return is requested, **then** it is rejected without changing the order, inventory, or refund state.
3. **Given** a return request or refund is retried after a timeout, **when** the original request exists, **then** its existing state is returned and no duplicate shipment or refund is created.
4. **Given** returned goods or a refund are still being processed, **when** the shopper checks the order, **then** the return and refund progress are distinguishable from the original payment and order history.
5. **Given** an eligible partial return is accepted, **when** its refund is calculated, **then** order-level discount, tax, and redeemed points are allocated proportionally to returned units, the attributable points are re-credited, and the delivery charge is not refunded.

### Edge Cases

- Cancellation races with the order being marked shipped; exactly one valid transition takes effect.
- A cancellation is accepted but the refund remains processing or unknown; funds must not be refunded twice.
- A confirmed order has zero payable; cancellation restores points if applicable and reports no cash refund required.
- A return request asks for more units than were purchased or includes only some lines of a multi-item order.
- Delivery is unavailable for a destination or the postal/delivery-zone data is absent or invalid.
- A shipping estimate changes after the quote but before order placement.
- An order has a digital-only item, mixed physical/digital items, or no deliverable items.
- The same cancellation or return is submitted concurrently with different idempotency keys.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001 (ORD-04, ORD-05)**: The shopper MUST be authenticated, and ownership MUST be derived from the authenticated identity. Requests for another shopper's order MUST NOT reveal its private details.
- **FR-002 (ORD-04)**: Cancellation eligibility MUST be checked using the server's clock and persisted order confirmation time. Only a confirmed, not-yet-shipped order may be cancelled strictly before 48 hours after confirmation.
- **FR-003 (ORD-04, PAY-04)**: An accepted cancellation MUST immediately mark the order cancelled, restore reserved stock and used points exactly once, leave the coupon redemption consumed, and request no more than one refund through the trusted payment-refund capability when captured funds exist. A zero-payable confirmed order MUST report `NOT_REQUIRED` and create no Payment refund work. Processing or unknown refund outcomes MUST remain visible separately from order status and be reconciled using the original refund reference.
- **FR-004 (ORD-04)**: Cancellation requests MUST be bodyless. Repeated matching requests MUST return the original outcome. Because callers cannot supply varying instructions, reuse of a key for the same member/order/operation is an identical replay; a fingerprint mismatch MUST be rejected without additional state changes if variable request fields are introduced later.
- **FR-005 (SHP-01)**: Delivery amounts MUST use the existing F-004 tariff: INR 40 for physical baskets whose pre-benefit merchandise subtotal is at or below INR 499, free delivery above INR 499, and no delivery charge for digital-only or empty baskets. Values MUST be computed from server-owned order data; client-supplied delivery charges, totals, or owner identifiers MUST NOT determine the result.
- **FR-006 (SHP-02)**: The shopper MUST receive a deterministic, local, approximate delivery estimate for a supported physical destination. The estimate MUST NOT be presented as a guaranteed arrival date. Trusted operations MUST be able to record outbound shipment progress without a live carrier integration.
- **FR-007 (ORD-05)**: A shopper MUST be able to request a return for damaged, defective, or incorrect physical items from their own delivered order within 7 calendar days of delivery. Partial line quantities are allowed; unrequested items and quantities MUST remain unchanged.
- **FR-008 (ORD-05, PAY-04, SHP-03)**: A return MUST have a traceable status and return-shipment instructions/progress. A refund MUST be initiated only after trusted operations accepts the returned goods, and MUST NOT exceed captured funds remaining after successful and unresolved refunds. For partial returns, order-level discount, tax, and redeemed points MUST be allocated proportionally across accepted returned units; the attributable cash amount MUST be refunded and attributable points MUST be re-credited. Delivery charges MUST NOT be refunded.
- **FR-009 (ORD-04, PAY-04)**: Cancellation MUST immediately set the order status to cancelled while refund progress remains a distinct status.
- **FR-010 (SHP-03)**: Return shipment instructions and progress MUST be associated with the accepted return request. No shipment or refund may be created more than once for the same accepted return.
- **FR-011 (preservation)**: F-007 MUST leave the current F-004 delivery tariff unchanged and MUST NOT replace F-003's general catalogue estimate; its destination-specific order estimate supplements that catalogue information.
- **FR-012 (preservation)**: F-007 MUST preserve the original order, payment, and item snapshots; a cancellation or return MUST NOT rewrite the purchase facts shown in order history.

### Key Entities *(include if feature involves data)*

- **Cancellation request**: A shopper's idempotent request to stop an eligible order, including its decision and resulting order effects.
- **Shipping quote**: The server-derived delivery charge and approximate estimate for a purchase and verified destination.
- **Return request**: A shopper's request for selected quantities from a delivered order, including policy decision and progress.
- **Return shipment**: The shipment that carries approved return items, with instructions and progress associated with one return request.
- **Refund outcome**: The durable result of reversing captured funds, including unresolved states that must be reconciled.
- **Order lifecycle event**: A dated status change that preserves the original order and payment facts.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With a fixed clock, cancellation is accepted strictly before 48 hours after confirmation and rejected at or after the cutoff; attempts after shipment are rejected.
- **SC-002**: Repeating or concurrently submitting the same cancellation or return creates exactly one accepted request and at most one refund/shipment per accepted operation.
- **SC-003**: Across accepted cancellation, stock and points are restored exactly once and coupon redemption remains consumed; rejected requests cause zero order, inventory, benefit, or refund changes.
- **SC-004**: A shopper can distinguish an approximate delivery estimate from a guarantee, and each quote's delivery amount matches the accepted order terms.
- **SC-005**: Return requests for damaged, defective, or incorrect physical items within 7 calendar days of delivery may include partial quantities; rejected requests create zero return shipments and refunds.
- **SC-006**: Successful plus unresolved refunds never exceed the captured payment amount, including during concurrent requests and reconciliation.
- **SC-007**: A shopper can read only their own cancellation and return details; all cross-shopper access attempts disclose no private order or address information.
- **SC-008**: For accepted partial returns, the cash refund and points re-credit equal the returned units' proportional original value after discount/tax/points allocation; no delivery charge is refunded.

## Assumptions

- F-005 owns placement, immutable order snapshots, and the original 15-minute payment cutoff. F-006 owns payment outcomes and exposes a trusted refund capability.
- Cancellation is allowed only for confirmed, unshipped orders strictly before 48 hours after confirmation. The order becomes cancelled immediately; refund progress is tracked separately. Stock and points are restored once, and coupon redemption remains consumed.
- Return eligibility is limited to damaged, defective, or incorrect physical items requested within 7 calendar days after delivery. Partial quantities are allowed; after trusted operations accepts the returned goods, the corresponding cash value is refunded and redeemed points are proportionally re-credited; delivery charges are not refunded.
- F-004's existing INR 40 / INR 499 physical delivery tariff remains unchanged. F-007 adds a deterministic local, approximate destination-specific estimate and trusted manual shipment-progress updates; no live carrier integration is included.
- F-003's curated catalogue estimate remains unchanged; the destination-specific order estimate supplements it.
- F-007 is backend scope; shopper-facing screens belong to F-009. A trusted operational workflow records shipment and return progress.
