# Requirements Document

## Introduction

Migrated from `specs/006-payments/spec.md`. Feature title: Payments (F-006).

**Feature Branch**: None created; requirements work on `main`.

**Created**: 2026-12-05

**Status**: Approved for planning.

**Input**: [Delivery roadmap, F-006](../../../docs/solution-plan.md#7-delivery-roadmap) and payment requirements PAY-01 through PAY-04. Build on the existing member and F-005 Orders behavior.

### Assumptions

- Approved decision D-7 governs this milestone: payment handling is mock-only, behind a replaceable payment boundary; the service receives a token rather than card fields. No live processor, settlement, or production payment credentials are in scope.
- Credit/debit card support is mandatory. UPI and external-wallet token methods are secondary. The PAY-02 wallet method does not implement the separate internal wallet-balance requirement PAY-05.
- F-005 remains the authority for order ownership, the 15-minute payment deadline, expiry, stock/benefit restoration, and order confirmation. A late gateway success does not reopen an expired order.
- When an owner enters the payment flow for a pending zero-payable order, F-006 completes it through the trusted order-confirmation flow without a gateway call or payment attempt.
- F-006 provides an internal refund capability for F-007 cancellation and return workflows. Shopper-facing cancellation, return eligibility, and refund initiation screens are out of scope.
- The existing member session, CSRF protections, shared error responses, server-side order amounts, and immutable order items remain in force.
- Customer-facing payment screens are delivered in F-009; F-006 supplies the payment and confirmation behavior those screens use.
- Unknown payment or refund outcomes must be reconciled using the same idempotency reference; retrying an uncertain outcome must never silently start a second charge or refund.

## Glossary

- **Payment attempt**: One member-authorized attempt to pay a specific order, with an idempotency reference, selected method, amount from the order, current outcome, and safe timestamps/reference.
- **Payment outcome**: The resolved or unresolved result of an attempt, such as successful, declined, or processing, and whether it confirmed the order.
- **Refund request**: A trusted request to return some or all of a captured amount, linked to the original payment, with its own idempotency reference and outcome.
- **Payment token**: A transient opaque value used to initiate a mock payment; it is not retained in payment records or logs.

## Requirements

### Requirement 1: Pay for my pending order

**User Story:** As a signed-in shopper, I want to complete payment for my own pending order using an approved payment method, or complete an order with nothing due, and receive a clear result identifying the order and items, so that I am charged only the amount I placed and only once.

**Priority:** P1

**Notes**

- A signed-in shopper completes payment for their own pending order using an approved payment method, or completes an order with nothing due, and receives a clear result that identifies the order and the items purchased.
- **Why this priority**: Payment is the step that turns an accepted order into a confirmed purchase. The shopper must not be charged a different amount from the order they placed or charged twice after a retry.
- **Independent Test**: Place a pending order, make a successful mock payment with a valid token, and compare the order amount, payment result, order status, and returned item list.

#### Acceptance Criteria

1. WHILE an authenticated order owner has an unexpired pending order, WHEN they submit a valid token and supported card method and the mock payment succeeds THEN THE System SHALL record one successful payment for exactly the order's recorded payable amount, confirm the order once, and return a receipt with the order reference and purchased items.
2. WHILE a card payment token is used, WHEN the shopper initiates payment THEN THE System SHALL NOT request or send a card number or security code to the bookstore service.
3. WHILE the mock payment flow runs, WHEN the shopper selects a supported UPI or external-wallet method THEN THE System SHALL follow the same authorization, idempotency, amount, and sensitive-data rules as card payments, and SHALL NOT create or debit an internal stored wallet balance.
4. WHILE a shopper submits a raw card number or security code instead of an opaque token, WHEN the mock payment flow validates the request THEN THE System SHALL reject the sensitive value without retaining or logging it.
5. WHILE an order owner starts the payment flow for a pending order whose recorded payable is zero, WHEN the payment flow checks the order THEN THE System SHALL confirm the order through the trusted order-confirmation flow without creating a payment attempt or contacting the gateway.
6. THE System SHALL allow only an authenticated member to initiate payment for an order they own while it is pending and before its existing payment deadline. Missing and inaccessible orders SHALL NOT disclose private information or initiate a charge. An order with a recorded payable of zero SHALL be completed through the trusted order-confirmation flow without a gateway call. (FR-001)
7. THE System SHALL take the amount and currency to be paid from the server-recorded order. A shopper SHALL NOT be able to supply or alter the payable amount, currency, order owner, or order status. (FR-002)
8. THE System SHALL support credit and debit card methods in the mock-only payment flow. UPI and external-wallet payment methods SHOULD be supported in that same flow. This does not add an internal stored-wallet balance. (FR-003)
9. THE System SHALL accept only an opaque payment token for card or external-wallet details and SHALL reject raw PAN or CVV/security codes even if submitted in place of a token. PAN and CVV/security codes SHALL NOT be requested, persisted, logged, or included in errors. Payment tokens and secrets SHALL NOT be persisted or logged. (FR-004)
10. THE System SHALL, for a successful payment received before the order deadline or a zero-payable completion, confirm the order through the trusted order-confirmation flow and return a confirmation containing the order reference and purchased items. A shopper SHALL NOT be able to set order status directly. (FR-007)
11. THE System SHALL limit persisted payment information to non-sensitive references and the minimum method, amount, currency, status, and time details needed to support payment history, reconciliation, and refunds. PAN, CVV/security codes, payment tokens, passwords, and secrets SHALL NOT appear in durable payment records, logs, or error responses. (FR-012)
12. IF the order is expired, already confirmed, missing, or owned by another member when payment starts THEN THE System SHALL NOT attempt a new charge. (Edge case)
13. IF the recorded payable is zero THEN THE System SHALL confirm the order without a gateway call or payment attempt. (Edge case)
14. THE System SHALL, in every approved mock-payment scenario, record a successful amount equal to the server-recorded order amount, create no payment attempt or gateway call for a zero-payable order, confirm the order no more than once, and list exactly the purchased order items in the receipt. (SC-001)
15. THE System SHALL, when scanning payment records, application logs, and error responses after the defined payment scenarios, find zero PAN, CVV/security codes, payment tokens, passwords, or secrets. (SC-005)

### Requirement 2: Recover safely from an unsuccessful payment

**User Story:** As a shopper, I want to distinguish a declined, still-processing, expired, or successful payment and retry only when the previous outcome is safe to retry, so that a repeated or uncertain request never creates a second charge and a failure never makes an order appear paid.

**Priority:** P1

**Notes**

- A shopper can distinguish a declined, still-processing, expired, or successful payment and retry only when the previous outcome is known to be safe to retry.
- **Why this priority**: A repeated or uncertain payment request must never create a second charge, and a payment failure must not make an order appear paid.
- **Independent Test**: Exercise declines, retries, repeated requests, concurrent submissions, an unknown result, and a success delivered after the order's payment deadline. Verify payment attempts and order state after each result.

#### Acceptance Criteria

1. WHILE a definitive decline occurred on an unexpired order, WHEN the shopper retries with a new request reference THEN THE System SHALL keep the order pending until a successful payment or its existing expiry, and SHALL NOT report a declined attempt as paid.
2. WHILE a repeated request has the same reference, order, and method and the earlier request has completed, WHEN it is received THEN THE System SHALL return the original result without another charge and ignore any replacement token; reusing that reference with a different order or method SHALL be rejected.
3. WHILE two payment submissions for the same order occur at the same time, WHEN both are processed THEN THE System SHALL allow no more than one to result in a successful charge for that order.
4. WHILE a request's outcome is still unknown, WHEN the shopper retries it THEN THE System SHALL resume the same attempt or report it as still processing, and SHALL NOT start a second charge until the first outcome is resolved.
5. WHILE a payment success arrives at or after the order's 15-minute deadline, WHEN the payment outcome is processed THEN THE System SHALL keep the order expired and void or refund any captured amount exactly once without reclaiming reserved stock.
6. WHILE the same success outcome is delivered more than once for one payment attempt, WHEN the duplicate is processed THEN THE System SHALL NOT create another charge, refund, or order-status change.
7. THE System SHALL give each payment submission a member- and operation-scoped idempotency reference. Replaying the same reference, order, and method SHALL return the original attempt result without another charge; a replacement token is transient, excluded from the replay fingerprint, and SHALL NOT be forwarded. Reusing the reference with a different order or method SHALL be rejected. A request still in progress SHALL NOT create another charge. (FR-005)
8. THE System SHALL, for an order with a positive payable amount, make at most one payment attempt eligible to capture funds at a time. A new attempt MAY follow a definitive failure only while the order remains pending and unexpired. Concurrent distinct attempts SHALL NOT produce more than one successful charge for the order. A zero-payable order SHALL NOT create a payment attempt. (FR-006)
9. THE System SHALL NOT confirm the order on a definitive declined payment. The order SHALL remain pending under the existing F-005 lifecycle until a successful payment or expiry. An unresolved payment result SHALL remain distinguishable from success and SHALL be reconciled before another charge can begin. (FR-008)
10. THE System SHALL, if a distinct captured payment attempt cannot confirm an order because it is expired or has an invalid transition, void or refund that payment exactly once. Repeated outcomes for the same attempt SHALL be deduplicated and SHALL NOT trigger another refund. The expired order SHALL stay expired and its released inventory or benefits SHALL NOT be reclaimed. (FR-009)
11. THE System SHALL make the payment result identify the order, amount, method, and outcome in a way that lets the shopper distinguish successful, declined, processing, expired, and refund-pending outcomes. The purchase confirmation SHALL include the items from the order snapshot. (FR-011)
12. IF a successful payment cannot confirm the order because the order has expired or transitioned THEN THE System SHALL compensate a distinct captured attempt once, and SHALL deduplicate repeated outcomes for the same attempt. (Edge case)
13. THE System SHALL, when payment requests for one order are replayed or submitted concurrently, produce no more than one successful mock capture and one order confirmation; the same idempotent replay SHALL return the original result. (SC-002)
14. THE System SHALL, for declined, unresolved, inaccessible, invalid, and expired attempts, produce zero false order confirmations. Every captured late success SHALL be compensated exactly once, with the original order remaining expired. (SC-003)
15. THE System SHALL, for each supported method and outcome, show the shopper an unambiguous result (successful, declined, still processing, expired, or refund pending), and the order state SHALL agree with that result. (SC-006)

### Requirement 3: Reverse a captured payment when authorized

**User Story:** As a trusted cancellation or return workflow, I want to request a refund for a captured payment and receive a reliable refund result without exposing a public payment-status override, so that later cancellation and return journeys can safely return money.

**Priority:** P2

**Notes**

- A trusted cancellation or return workflow can request a refund for a captured payment and receive a reliable refund result without exposing a public payment-status override.
- **Why this priority**: Later cancellation and return journeys depend on a safe way to return money, while the actual shopper-facing cancellation and return rules belong to a later feature.
- **Independent Test**: Submit authorized full and partial refund requests against a captured mock payment; verify amount limits, repeated requests, provider failures, and final refund totals.

#### Acceptance Criteria

1. WHILE a payment is captured, WHEN an authorized workflow requests a full or partial refund within the unrefunded captured amount THEN THE System SHALL refund the requested amount at most once and record the result against the original payment.
2. WHILE a refund request is greater than the remaining captured amount, WHEN it is submitted THEN THE System SHALL reject it without changing the payment or refund totals.
3. WHILE a refund attempt has an unresolved provider result, WHEN the trusted workflow retries the same request THEN THE System SHALL reconcile the original refund attempt rather than duplicate it, and the result SHALL remain visibly pending until confirmed.
4. THE System SHALL let a trusted workflow request a full or partial refund only against captured funds and only up to the remaining unrefunded amount. Each refund request SHALL be idempotent. An unresolved refund outcome SHALL be reconciled using the same request reference; a definitive failure MAY be retried only as a new request while still respecting the unrefunded amount. A refund SHALL remain visibly pending or failed until resolved, without duplicating a refund. (FR-010)
5. THE System SHALL keep the total refunded amount from exceeding the amount captured, and repeated or retried refund requests SHALL NOT increase the refund total more than once per request. (SC-004)
