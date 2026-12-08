# Feature Specification: Payments (F-006)

**Feature Branch**: None created; requirements work on `main`.

**Created**: 2026-12-05

**Status**: Approved for planning.

**Input**: [Delivery roadmap, F-006](../../docs/solution-plan.md#7-delivery-roadmap) and payment requirements PAY-01 through PAY-04. Build on the existing member and F-005 Orders behavior.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Pay for my pending order (Priority: P1)

A signed-in shopper completes payment for their own pending order using an approved payment method, or completes an order with nothing due, and receives a clear result that identifies the order and the items purchased.

**Why this priority**: Payment is the step that turns an accepted order into a confirmed purchase. The shopper must not be charged a different amount from the order they placed or charged twice after a retry.

**Independent Test**: Place a pending order, make a successful mock payment with a valid token, and compare the order amount, payment result, order status, and returned item list.

**Acceptance Scenarios**:

1. **Given** an authenticated order owner with an unexpired pending order, **when** they submit a valid token and supported card method and the mock payment succeeds, **then** the mock records one successful payment for exactly the order's recorded payable amount, the order is confirmed once, and a receipt returns the order reference and purchased items.
2. **Given** a card payment token, **when** the shopper initiates payment, **then** no card number or security code is requested by or sent to the bookstore service.
3. **Given** the mock payment flow, **when** the shopper selects a supported UPI or external-wallet method, **then** it follows the same authorization, idempotency, amount, and sensitive-data rules as card payments; it does not create or debit an internal stored wallet balance.
4. **Given** a shopper submits a raw card number or security code instead of an opaque token, **when** the mock payment flow validates the request, **then** it rejects the sensitive value without retaining or logging it.
5. **Given** an order owner starts the payment flow for a pending order whose recorded payable is zero, **when** the payment flow checks the order, **then** it confirms the order through the trusted order-confirmation flow without creating a payment attempt or contacting the gateway.

---

### User Story 2 - Recover safely from an unsuccessful payment (Priority: P1)

A shopper can distinguish a declined, still-processing, expired, or successful payment and retry only when the previous outcome is known to be safe to retry.

**Why this priority**: A repeated or uncertain payment request must never create a second charge, and a payment failure must not make an order appear paid.

**Independent Test**: Exercise declines, retries, repeated requests, concurrent submissions, an unknown result, and a success delivered after the order's payment deadline. Verify payment attempts and order state after each result.

**Acceptance Scenarios**:

1. **Given** a definitive decline on an unexpired order, **when** the shopper retries with a new request reference, **then** the order remains pending until a successful payment or its existing expiry, and no declined attempt is reported as paid.
2. **Given** a repeated request with the same reference, order, and method, **when** the earlier request has completed, **then** the original result is returned without another charge and any replacement token is ignored; reusing that reference with a different order or method is rejected.
3. **Given** two payment submissions for the same order at the same time, **when** both are processed, **then** no more than one can result in a successful charge for that order.
4. **Given** a request whose outcome is still unknown, **when** the shopper retries it, **then** the same attempt is resumed or reported as still processing; a second charge is not started until the first outcome is resolved.
5. **Given** a payment success arrives at or after the order's 15-minute deadline, **when** the payment outcome is processed, **then** the order stays expired and any captured amount is voided or refunded exactly once without reclaiming reserved stock.
6. **Given** the same success outcome is delivered more than once for one payment attempt, **when** the duplicate is processed, **then** it does not create another charge, refund, or order-status change.

---

### User Story 3 - Reverse a captured payment when authorized (Priority: P2)

A trusted cancellation or return workflow can request a refund for a captured payment and receive a reliable refund result without exposing a public payment-status override.

**Why this priority**: Later cancellation and return journeys depend on a safe way to return money, while the actual shopper-facing cancellation and return rules belong to a later feature.

**Independent Test**: Submit authorized full and partial refund requests against a captured mock payment; verify amount limits, repeated requests, provider failures, and final refund totals.

**Acceptance Scenarios**:

1. **Given** a captured payment, **when** an authorized workflow requests a full or partial refund within the unrefunded captured amount, **then** the requested amount is refunded at most once and the result is recorded against the original payment.
2. **Given** a refund request greater than the remaining captured amount, **when** it is submitted, **then** it is rejected without changing the payment or refund totals.
3. **Given** a refund attempt with an unresolved provider result, **when** the trusted workflow retries the same request, **then** the original refund attempt is reconciled rather than duplicated, and the result remains visibly pending until confirmed.

## Edge Cases

- The order is expired, already confirmed, missing, or owned by another member when payment starts; no new charge is attempted.
- The recorded payable is zero; the order is confirmed without a gateway call or payment attempt.
- A payment request omits a token, names an unsupported method, supplies raw card data instead of a token, reuses a request reference with a changed order or method, or includes a client-supplied amount.
- A definitive decline is followed by a retry; an unknown outcome is retried; or duplicate success notifications arrive.
- Two different payment attempts race for one order, or success arrives exactly at the F-005 15-minute cutoff.
- A successful payment cannot confirm the order because the order has expired or transitioned; compensate a distinct captured attempt once, but deduplicate repeated outcomes for the same attempt.
- A refund is requested for an uncaptured payment, exceeds the remaining captured amount, is repeated, or receives an unknown/failed provider result.
- Logs, error responses, or persisted payment details might contain a card number, security code, payment token, or secret.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001 (PAY-01)**: Only an authenticated member may initiate payment for an order they own while it is pending and before its existing payment deadline. Missing and inaccessible orders must not disclose private information or initiate a charge. An order with a recorded payable of zero is completed through the trusted order-confirmation flow without a gateway call.
- **FR-002 (PAY-01, PAY-02)**: The amount and currency to be paid MUST come from the server-recorded order. A shopper cannot supply or alter the payable amount, currency, order owner, or order status.
- **FR-003 (PAY-02, D-7)**: Credit and debit card methods MUST be supported in the mock-only payment flow. UPI and external-wallet payment methods SHOULD be supported in that same flow. This does not add an internal stored-wallet balance.
- **FR-004 (D-7, Principle VI)**: The bookstore service MUST accept only an opaque payment token for card or external-wallet details and MUST reject raw PAN or CVV/security codes even if submitted in place of a token. PAN and CVV/security codes MUST NOT be requested, persisted, logged, or included in errors. Payment tokens and secrets MUST NOT be persisted or logged.
- **FR-005 (PAY-01, PAY-03)**: Each payment submission MUST have a member- and operation-scoped idempotency reference. Replaying the same reference, order, and method MUST return the original attempt result without another charge; a replacement token is transient, excluded from the replay fingerprint, and MUST NOT be forwarded. Reusing the reference with a different order or method MUST be rejected. A request still in progress MUST NOT create another charge.
- **FR-006 (PAY-01, PAY-03)**: For an order with a positive payable amount, at most one payment attempt may be eligible to capture funds at a time. A new attempt may follow a definitive failure only while the order remains pending and unexpired. Concurrent distinct attempts MUST NOT produce more than one successful charge for the order. A zero-payable order MUST NOT create a payment attempt.
- **FR-007 (PAY-03, ORD-02)**: A successful payment received before the order deadline, or a zero-payable completion, MUST confirm the order through the trusted order-confirmation flow and return a confirmation containing the order reference and purchased items. A shopper MUST NOT be able to set order status directly.
- **FR-008 (PAY-03, ORD-02)**: A definitive declined payment MUST NOT confirm the order. The order remains pending under the existing F-005 lifecycle until a successful payment or expiry. An unresolved payment result MUST remain distinguishable from success and MUST be reconciled before another charge can begin.
- **FR-009 (PAY-03, PAY-04, ORD-02)**: If a distinct captured payment attempt cannot confirm an order because it is expired or has an invalid transition, that payment MUST be voided or refunded exactly once. Repeated outcomes for the same attempt MUST be deduplicated and MUST NOT trigger another refund. The expired order stays expired and its released inventory or benefits are not reclaimed.
- **FR-010 (PAY-04)**: A trusted workflow MUST be able to request a full or partial refund only against captured funds and only up to the remaining unrefunded amount. Each refund request MUST be idempotent. An unresolved refund outcome MUST be reconciled using the same request reference; a definitive failure may be retried only as a new request while still respecting the unrefunded amount. A refund MUST remain visibly pending or failed until resolved, without duplicating a refund.
- **FR-011 (PAY-01..04)**: The payment result MUST identify the order, amount, method, and outcome in a way that lets the shopper distinguish successful, declined, processing, expired, and refund-pending outcomes. The purchase confirmation MUST include the items from the order snapshot.
- **FR-012 (PAY-01..04, Principle VI)**: Persisted payment information MUST be limited to non-sensitive references and the minimum method, amount, currency, status, and time details needed to support payment history, reconciliation, and refunds. PAN, CVV/security codes, payment tokens, passwords, and secrets MUST NOT appear in durable payment records, logs, or error responses.

### Key Entities *(include if feature involves data)*

- **Payment attempt**: One member-authorized attempt to pay a specific order, with an idempotency reference, selected method, amount from the order, current outcome, and safe timestamps/reference.
- **Payment outcome**: The resolved or unresolved result of an attempt, such as successful, declined, or processing, and whether it confirmed the order.
- **Refund request**: A trusted request to return some or all of a captured amount, linked to the original payment, with its own idempotency reference and outcome.
- **Payment token**: A transient opaque value used to initiate a mock payment; it is not retained in payment records or logs.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In every approved mock-payment scenario, the successful amount recorded equals the server-recorded order amount; a zero-payable order creates no payment attempt or gateway call; the order is confirmed no more than once; and the receipt lists exactly the purchased order items.
- **SC-002**: Replaying or concurrently submitting payment requests for one order results in no more than one successful mock capture and one order confirmation; the same idempotent replay returns the original result.
- **SC-003**: Declined, unresolved, inaccessible, invalid, and expired attempts produce zero false order confirmations. Every captured late success is compensated exactly once, with the original order remaining expired.
- **SC-004**: The total refunded amount never exceeds the amount captured, and repeated or retried refund requests do not increase the refund total more than once per request.
- **SC-005**: Scanning payment records, application logs, and error responses after the defined payment scenarios finds zero PAN, CVV/security codes, payment tokens, passwords, or secrets.
- **SC-006**: For each supported method and outcome, the shopper sees an unambiguous result—successful, declined, still processing, expired, or refund pending—and the order state agrees with that result.

## Assumptions

- Approved decision D-7 governs this milestone: payment handling is mock-only, behind a replaceable payment boundary; the service receives a token rather than card fields. No live processor, settlement, or production payment credentials are in scope.
- Credit/debit card support is mandatory. UPI and external-wallet token methods are secondary. The PAY-02 wallet method does not implement the separate internal wallet-balance requirement PAY-05.
- F-005 remains the authority for order ownership, the 15-minute payment deadline, expiry, stock/benefit restoration, and order confirmation. A late gateway success does not reopen an expired order.
- When an owner enters the payment flow for a pending zero-payable order, F-006 completes it through the trusted order-confirmation flow without a gateway call or payment attempt.
- F-006 provides an internal refund capability for F-007 cancellation and return workflows. Shopper-facing cancellation, return eligibility, and refund initiation screens are out of scope.
- The existing member session, CSRF protections, shared error responses, server-side order amounts, and immutable order items remain in force.
- Customer-facing payment screens are delivered in F-009; F-006 supplies the payment and confirmation behavior those screens use.
- Unknown payment or refund outcomes must be reconciled using the same idempotency reference; retrying an uncertain outcome must never silently start a second charge or refund.
