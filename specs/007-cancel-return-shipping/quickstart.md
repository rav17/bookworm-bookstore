# F-007 Quickstart Validation

## Prerequisites

- Java 25 and the repository Maven Wrapper.
- PostgreSQL 18 Testcontainers support through the repository's approved Podman/Docker-compatible setup.
- Operators must provide supported shipping-estimate zones and return instructions before enabling production return intake; no real-world values are supplied by this feature.

## Contract and focused tests

From the repository root:

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml -Dtest=ContractValidityTest,ContractConformanceTest test
```

Result: passed; 14 tests, 0 failures, 0 errors, 0 skipped. The OpenAPI contract and generated API handlers conformed.

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml "-Dtest=PaymentRefundIntegrationTest,OrderCancellationIntegrationTest,ModuleBoundaryTest,CancelReturnShippingMigrationTest,ShippingEstimateServiceTest,OrderPlacementIntegrationTest,OrderLifecycleIntegrationTest,ReturnValueAllocatorTest,ReturnRequestIntegrationTest,ContractValidityTest,ContractConformanceTest" test
```

Result: passed; 57 tests, 0 failures, 0 errors, 0 skipped. This includes PostgreSQL-backed cancellation, return, migration, lifecycle, refund, quote, contract, and module-boundary coverage.

## Required behavior scenarios

1. **Estimate**: with a fixed clock, request checkout quote for a physical basket at two supported PIN prefixes; fee equals the unchanged F-004 tariff and the approximate dates follow the local mapping. A digital-only basket has neither physical fee nor delivery estimate. An unsupported prefix does not receive a fabricated ETA.
2. **Cancellation boundary**: a confirmed unshipped order cancels at `confirmedAt + 48 hours - 1 ns`; at exactly `confirmedAt + 48 hours` it is rejected. A zero-payable confirmed order reports `NOT_REQUIRED` and creates no Payment work. A shipped, expired, already-cancelled, or other member's order is rejected without side effects.
3. **Cancellation effects and retry**: matching key replay returns the original result; mismatched reuse is rejected. Stock and points restore once; coupon redemption remains consumed; cancellation status is immediate and refund status remains separate.
4. **Return eligibility and allocation**: delivered physical line(s) can be returned through the seventh UTC calendar date, with partial quantities. Digital items, excessive quantities, unsupported reasons, undelivered orders, and later dates are rejected. Concurrent identical return payloads with different idempotency keys create one request. No refund work or points re-credit exists until trusted operations accepts returned goods. Discount, tax, and redeemed points are allocated by returned merchandise subtotal/original subtotal; attributable points are re-credited, cash refund excludes delivery, and sequential partial returns cannot over-allocate original amounts.
5. **Refund recovery**: an UNKNOWN/PROCESSING gateway result retains the same action identity through retries and reconciliation. Concurrent cancellation/return refund work never exceeds remaining captured funds. A return fully covered by points creates no gateway refund work, but re-credits its allocated points and reports `NOT_REQUIRED` for cash refund.
6. **Operations and ownership**: a `CUSTOMER` cannot record shipment or return-receipt progress; a trusted `ADMIN` with `shipping:manage` can record only legal transitions. A member can read only their own cancellation and return records.
7. **Preserved behavior**: F-005 placement, 15-minute payment expiry, expiry coupon/points restoration, payment confirmation, and F-003 catalogue estimate retain their existing outcomes.

## Full regression verification

```powershell
.\backend\mvnw.cmd -B -ntp -o -f backend\pom.xml clean verify
```

Result: **BUILD SUCCESS**, 564 tests, 0 failures, 0 errors, 0 skipped. The full backend build, migrations, module boundaries, contract checks, and PostgreSQL Testcontainers suite passed.
