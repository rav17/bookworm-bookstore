# F-006 Payments: data model

This design derives from the approved [specification](./spec.md) and the existing F-005 order schema. It is not an applied migration or implementation. Payment owns payment/refund records; Order remains authoritative for order state and immutable item/amount snapshots.

## Entities and ownership

| Entity | Owner / storage | Fields and invariants |
|---|---|---|
| Payment submission | Payment module, PostgreSQL `payment_submission` | UUID; member and order FKs; fixed operation `PAY_ORDER`; client idempotency key; fingerprint of member/order/method (never the token); result state (`NOT_REQUIRED`, `PROCESSING`, `UNKNOWN`, `DECLINED`, `SUCCEEDED`, `EXPIRED`, `COMPENSATION_PENDING`, `COMPENSATED`); created/updated times. Create only after authenticated owner-checked Order context; missing/inaccessible orders and malformed or unauthorized requests create no row. Unique `(member_id, operation, idempotency_key)`. A zero-payable request records `NOT_REQUIRED` with no attempt; an attempt, when present, references its submission. No raw or derived token value is stored. |
| Payment attempt | Payment module, PostgreSQL `payment_attempt` | UUID; unique submission FK; order/member FKs; method (`CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `EXTERNAL_WALLET`); positive INR `NUMERIC` amount copied from the server-owned order; gateway outcome (`PROCESSING`, `UNKNOWN`, `DECLINED`, `CAPTURED`); safe gateway reference; created/updated/completed times. No token, PAN, CVV, expiry, or client-supplied amount. |
| Refund request | Payment module, PostgreSQL `payment_refund` | UUID; captured-payment FK; idempotency key and fingerprint; positive INR amount; state (`PROCESSING`, `UNKNOWN`, `FAILED`, `SUCCEEDED`); safe refund reference; timestamps. Unique per payment/operation/key. Total `SUCCEEDED` plus unresolved refund amounts cannot exceed captured funds. |
| Order payment context | Order module, immutable in-process DTO | Owner-checked projection containing order ID/member ID, status, payable/currency, placed/expiry times, and the original item lines needed by the payment response. Never a JPA entity; no address or unrelated member data. |
| Gateway request/result | Payment module, transient values | Payment method, opaque token, server-calculated money, stable attempt/refund ID, and provider-neutral result. Request token and full adapter payload are never persisted or logged. |

## Relationships

```text
MemberAccount 1 ── * PaymentSubmission * ── 1 CustomerOrder
PaymentSubmission 1 ── 0..1 PaymentAttempt
CustomerOrder 1 ── * PaymentAttempt
PaymentAttempt 1 ── * PaymentRefund
```

Runtime calls cross only the named `order::payment-confirmation` interface. Payment does not access Order repositories/entities or Cart/Catalog/Member data. The Payment module exposes a narrow `payment::refunds` named interface for F-007.

## Validation and state rules

1. Member identity comes from the authenticated principal. The Order context API verifies ownership and returns the same absence result for missing and inaccessible orders.
2. The amount/currency come only from the order snapshot. Positive amounts are INR and use `BigDecimal`/PostgreSQL `NUMERIC`; zero payable creates no attempt and makes no gateway call.
3. Idempotency scope is member + operation + key. The fingerprint covers order ID and method and excludes the transient token. A matching replay returns or reconciles the original operation without forwarding a replacement token; changed order/method is rejected. A definitive decline can be retried only with a new key.
4. Payment attempt transitions are `PROCESSING → CAPTURED | DECLINED | UNKNOWN` and `UNKNOWN → CAPTURED | DECLINED | UNKNOWN`. A captured attempt remains captured even if later compensated; the linked refund record expresses the compensation.
5. Enforce at most one processing, unknown, or captured payment attempt per order with a partial unique index. A decline frees the order for a later attempt while the order remains pending and unexpired. A confirmed or expired order cannot start a new attempt.
6. The Payment submission, attempt, and initial amount snapshot are persisted before the adapter call. No database transaction spans gateway work. Finalization calls Order confirmation through the named interface in a short transaction.
7. If a distinct captured attempt cannot confirm because the order is expired or has transitioned, persist a refund request atomically with the outcome. Repeated notifications for the same attempt are deduplicated.
8. Refund reservation locks the payment attempt, includes successful and unresolved refund amounts, and rejects any request beyond the remaining captured amount. A definitive failure releases its reservation; an unknown outcome remains reserved until resolved.
9. Payment and refund references are stable for adapter retries. `UNKNOWN` outcomes are reconciled by a bounded job and never treated as declines. Terminal outcomes cannot be overwritten by late or duplicate results.
10. Store only non-sensitive references, method, amount/currency, state, and timestamps. Do not store/log PAN, CVV, tokens, passwords, secrets, or full gateway request/response payloads. Safe logs use operation/order/payment IDs and outcome codes only.

## Migration and compatibility

- Add `V7__payments.sql`; do not edit prior migrations.
- Use named foreign keys/checks/unique constraints and indexes on every FK. Use a partial unique index to guard one active/captured attempt per order.
- Keep payment idempotency records with associated payment/order records; no automatic key purge is introduced without an approved retention policy.
- Verify fresh V1–V7 migration, V6 upgrade, failed-migration rollback/retry, and Hibernate schema validation against PostgreSQL 18.
- Application rollback leaves additive V7 payment data in place. Do not drop payment/refund records after financial state has been written.
