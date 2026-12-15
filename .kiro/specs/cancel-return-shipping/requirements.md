# Requirements Document

## Introduction

Migrated from `specs/007-cancel-return-shipping/spec.md`. Feature title: Cancel, Return & Shipping (F-007).

**Feature Branch**: Not created

**Created**: 2026-12-06

**Status**: Approved for implementation after cancellation idempotency clarification

**Input**: User direction to continue to the next requirement; delivery roadmap F-007 (ORD-04, ORD-05, SHP-01..03), existing Order/Payment behavior, and engineering standards.

### Assumptions

- F-005 owns placement, immutable order snapshots, and the original 15-minute payment cutoff. F-006 owns payment outcomes and exposes a trusted refund capability.
- Cancellation is allowed only for confirmed, unshipped orders strictly before 48 hours after confirmation. The order becomes cancelled immediately; refund progress is tracked separately. Stock and points are restored once, and coupon redemption remains consumed.
- Return eligibility is limited to damaged, defective, or incorrect physical items requested within 7 calendar days after delivery. Partial quantities are allowed; after trusted operations accepts the returned goods, the corresponding cash value is refunded and redeemed points are proportionally re-credited; delivery charges are not refunded.
- F-004's existing INR 40 / INR 499 physical delivery tariff remains unchanged. F-007 adds a deterministic local, approximate destination-specific estimate and trusted manual shipment-progress updates; no live carrier integration is included.
- F-003's curated catalogue estimate remains unchanged; the destination-specific order estimate supplements it.
- F-007 is backend scope; shopper-facing screens belong to F-009. A trusted operational workflow records shipment and return progress.

## Glossary

- **Cancellation request**: A shopper's idempotent request to stop an eligible order, including its decision and resulting order effects.
- **Shipping quote**: The server-derived delivery charge and approximate estimate for a purchase and verified destination.
- **Return request**: A shopper's request for selected quantities from a delivered order, including policy decision and progress.
- **Return shipment**: The shipment that carries approved return items, with instructions and progress associated with one return request.
- **Refund outcome**: The durable result of reversing captured funds, including unresolved states that must be reconciled.
- **Order lifecycle event**: A dated status change that preserves the original order and payment facts.

## Requirements

### Requirement 1: Cancel an eligible order

**User Story:** As a signed-in shopper, I want to cancel an order that is still eligible and see whether the cancellation and refund have completed, so that fulfillment stops and I am not charged or refunded more than once.

**Priority:** P1

**Notes**

- A signed-in shopper cancels an order that is still eligible for cancellation and can see whether the cancellation and refund have completed.
- **Why this priority**: A timely cancellation must stop fulfillment and avoid charging or refunding the same purchase more than once.
- **Independent Test**: Use confirmed orders immediately before and after the cancellation cutoff, plus a shipped order. Verify owner access, cancellation outcome, order/benefit effects, and refund status.

#### Acceptance Criteria

1. WHILE the shopper owns a confirmed, not-yet-shipped order strictly before 48 hours after confirmation, WHEN they request cancellation THEN THE System SHALL make the order cancelled once, restore stock and points once, keep the coupon consumed, and start at most one refund.
2. WHILE an order is beyond the cutoff, already shipped, already cancelled, or belongs to another shopper, WHEN cancellation is requested THEN THE System SHALL reject it without changing the order, inventory, benefits, or refund state.
3. WHILE the same cancellation is submitted again after a timeout and the original request has been accepted, WHEN it is received THEN THE System SHALL return the original result and perform no additional refund or reversal.
4. WHILE the refund provider outcome is unknown, WHEN the cancellation is revisited THEN THE System SHALL reconcile the original refund and initiate no second refund.
5. THE System SHALL require the shopper to be authenticated, SHALL derive ownership from the authenticated identity, and SHALL NOT reveal another shopper's private order details. (FR-001)
6. THE System SHALL check cancellation eligibility using the server's clock and persisted order confirmation time; only a confirmed, not-yet-shipped order MAY be cancelled strictly before 48 hours after confirmation. (FR-002)
7. THE System SHALL, on an accepted cancellation, immediately mark the order cancelled, restore reserved stock and used points exactly once, leave the coupon redemption consumed, and request no more than one refund through the trusted payment-refund capability when captured funds exist. A zero-payable confirmed order SHALL report `NOT_REQUIRED` and create no Payment refund work. Processing or unknown refund outcomes SHALL remain visible separately from order status and SHALL be reconciled using the original refund reference. (FR-003)
8. THE System SHALL accept cancellation requests without a body. Repeated matching requests SHALL return the original outcome. Because callers cannot supply varying instructions, reuse of a key for the same member/order/operation is an identical replay; a fingerprint mismatch SHALL be rejected without additional state changes if variable request fields are introduced later. (FR-004)
9. THE System SHALL, on cancellation, immediately set the order status to cancelled while refund progress remains a distinct status. (FR-009)
10. THE System SHALL preserve the original order, payment, and item snapshots; a cancellation or return SHALL NOT rewrite the purchase facts shown in order history. (FR-012)
11. IF cancellation races with the order being marked shipped THEN THE System SHALL let exactly one valid transition take effect. (Edge case)
12. IF a cancellation is accepted but the refund remains processing or unknown THEN THE System SHALL NOT refund funds twice. (Edge case)
13. IF a confirmed order has zero payable THEN THE System SHALL restore points if applicable and report that no cash refund is required. (Edge case)
14. THE System SHALL, with a fixed clock, accept cancellation strictly before 48 hours after confirmation, reject it at or after the cutoff, and reject attempts after shipment. (SC-001)
15. THE System SHALL, when the same cancellation or return is repeated or submitted concurrently, create exactly one accepted request and at most one refund/shipment per accepted operation. (SC-002)
16. THE System SHALL, across accepted cancellation, restore stock and points exactly once and keep coupon redemption consumed; rejected requests SHALL cause zero order, inventory, benefit, or refund changes. (SC-003)

### Requirement 2: Review shipping cost and delivery estimate

**User Story:** As a shopper, I want to review the delivery charge and an approximate delivery estimate for a physical purchase before committing to it, so that I understand delivery cost and timing before accepting an order.

**Priority:** P1

**Notes**

- A shopper can review the applicable delivery charge and an approximate delivery estimate for a physical purchase before committing to it.
- **Why this priority**: The shopper needs to understand delivery cost and timing before accepting an order.
- **Independent Test**: Compare quotes for physical and digital-only purchases, different supported destinations, and missing or unsupported destination data. Confirm the quoted amounts reconcile with the order's accepted terms.

#### Acceptance Criteria

1. WHILE a purchase contains physical items and a supported destination, WHEN the shopper requests a delivery quote THEN THE System SHALL apply the existing F-004 delivery tariff and return a clearly approximate, deterministic local delivery estimate.
2. WHILE a purchase is digital-only, WHEN the shopper requests a delivery quote THEN THE System SHALL present no physical delivery charge or shipment estimate.
3. WHILE the shopper supplies or changes a destination, WHEN a quote is calculated THEN THE System SHALL use the saved/verified destination and current purchase details, and client-supplied prices or delivery amounts SHALL NOT override the result.
4. WHILE a valid quote is used to place an order, WHEN the order is confirmed THEN THE System SHALL keep its accepted delivery amount and estimate consistent with the quote unless the shopper is asked to review changed terms.
5. THE System SHALL use the existing F-004 tariff for delivery amounts: INR 40 for physical baskets whose pre-benefit merchandise subtotal is at or below INR 499, free delivery above INR 499, and no delivery charge for digital-only or empty baskets. Values SHALL be computed from server-owned order data; client-supplied delivery charges, totals, or owner identifiers SHALL NOT determine the result. (FR-005)
6. THE System SHALL give the shopper a deterministic, local, approximate delivery estimate for a supported physical destination. The estimate SHALL NOT be presented as a guaranteed arrival date. Trusted operations SHALL be able to record outbound shipment progress without a live carrier integration. (FR-006)
7. THE System SHALL leave the current F-004 delivery tariff unchanged and SHALL NOT replace F-003's general catalogue estimate; its destination-specific order estimate supplements that catalogue information. (FR-011)
8. THE System SHALL let a shopper distinguish an approximate delivery estimate from a guarantee, and each quote's delivery amount SHALL match the accepted order terms. (SC-004)

### Requirement 3: Request an eligible return

**User Story:** As a signed-in shopper, I want to request return of eligible items from a delivered order and follow the return and refund outcome, so that I can resolve an eligible post-delivery issue without changing the original order record.

**Priority:** P2

**Notes**

- A signed-in shopper requests return of eligible items from a delivered order and can follow the return and refund outcome.
- **Why this priority**: A clear return path lets a shopper resolve an eligible post-delivery issue without changing the original order record.
- **Independent Test**: Use delivered and non-delivered orders, eligible and ineligible items, partial quantities, and repeated requests. Verify owner access, eligibility, one return request per selection, return-shipment progress, and refund reconciliation.

#### Acceptance Criteria

1. WHILE a shopper owns a delivered order and requests damaged, defective, or incorrect physical items within 7 calendar days of delivery, WHEN they request a return THEN THE System SHALL record eligible partial quantities once and give the shopper the return status and shipment instructions.
2. WHILE an order is not delivered, the item or quantity is ineligible, or the request is outside the approved return window, WHEN a return is requested THEN THE System SHALL reject it without changing the order, inventory, or refund state.
3. WHILE a return request or refund is retried after a timeout and the original request exists, WHEN the retry is received THEN THE System SHALL return its existing state and create no duplicate shipment or refund.
4. WHILE returned goods or a refund are still being processed, WHEN the shopper checks the order THEN THE System SHALL make the return and refund progress distinguishable from the original payment and order history.
5. WHILE an eligible partial return is accepted, WHEN its refund is calculated THEN THE System SHALL allocate order-level discount, tax, and redeemed points proportionally to returned units, re-credit the attributable points, and not refund the delivery charge.
6. THE System SHALL let a shopper request a return for damaged, defective, or incorrect physical items from their own delivered order within 7 calendar days of delivery. Partial line quantities are allowed; unrequested items and quantities SHALL remain unchanged. (FR-007)
7. THE System SHALL give a return a traceable status and return-shipment instructions/progress. A refund SHALL be initiated only after trusted operations accepts the returned goods, and SHALL NOT exceed captured funds remaining after successful and unresolved refunds. For partial returns, order-level discount, tax, and redeemed points SHALL be allocated proportionally across accepted returned units; the attributable cash amount SHALL be refunded and attributable points SHALL be re-credited. Delivery charges SHALL NOT be refunded. (FR-008)
8. THE System SHALL associate return shipment instructions and progress with the accepted return request. No shipment or refund SHALL be created more than once for the same accepted return. (FR-010)
9. THE System SHALL accept return requests for damaged, defective, or incorrect physical items within 7 calendar days of delivery with partial quantities, and rejected requests SHALL create zero return shipments and refunds. (SC-005)
10. THE System SHALL keep successful plus unresolved refunds from exceeding the captured payment amount, including during concurrent requests and reconciliation. (SC-006)
11. THE System SHALL let a shopper read only their own cancellation and return details; all cross-shopper access attempts SHALL disclose no private order or address information. (SC-007)
12. THE System SHALL, for accepted partial returns, make the cash refund and points re-credit equal the returned units' proportional original value after discount/tax/points allocation, and no delivery charge SHALL be refunded. (SC-008)

## Unmapped Content

### Clarifications

#### Session 2026-12-06

- Q: How should the cash refund and points work for a partial return? → A: Pro-rate the cash refund and points re-credit across accepted returned units; allocate discounts, tax, and redeemed points proportionally; do not refund delivery.
- Q: Should cancellation include different client instructions to distinguish idempotency-key reuse? → A: Keep cancellation bodyless; matching retries replay the original result, and fingerprint-mismatch rejection is only a defensive guard if variable request data is introduced later.
