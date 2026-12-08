# F-006 Payments: validation quickstart

This guide records verification for the backend-only F-006 slice. All user stories, focused regressions, and full backend verification passed; the manual UI journey is out of scope.

## Prerequisites

- JDK 25 and the repository Maven Wrapper.
- The PostgreSQL 18 Testcontainers/Podman setup documented in [docs/runbook.md](../../docs/runbook.md).
- A disposable test database only; do not point tests at a personal or shared database.
- The payment operation merged into [api/openapi.yaml](../../api/openapi.yaml), generated interfaces compiled, and additive V7 migration present.

## Completed validation to date

Run from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentReconciliationServiceTest,PaymentRefundTransactionServiceTest,PaymentTransactionServiceTest,PaymentServiceTest,ModuleBoundaryTest,ContractValidityTest" test
```

**Passed**: 26 tests, 0 failures/errors/skips. Covers bounded payment/refund reconciliation behavior, refund transaction outcomes, existing payment units, module boundaries, and OpenAPI validation.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentIntegrationTest" test
```

**Passed**: 7 PostgreSQL-backed tests, 0 failures/errors/skips. Includes decline replay/new-key retry, in-flight replay as HTTP 409, and late-capture compensation from `COMPENSATION_PENDING` to `COMPENSATED`, with duplicate outcome delivery and terminal order/inventory assertions.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest" test
```

**Passed**: 47 tests, 0 failures/errors/skips. Covers the payment-method/result/order-state matrix, concurrent same-key and distinct-key in-flight submissions, uniqueness-conflict recovery, and payment HTTP flows.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentReconciliationIntegrationTest,MockPaymentGatewayTest,PaymentReconciliationServiceTest,PaymentRefundTransactionServiceTest" test
```

**Passed**: 13 tests, 0 failures/errors/skips. Covers unknown-before-processing status progression, stable attempt references, exact-cutoff late-capture compensation, refund reconciliation primitives, and terminal order/inventory state.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentRefundIntegrationTest,PaymentRefundTransactionServiceTest,PaymentReconciliationIntegrationTest,PaymentReconciliationServiceTest,PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest,MockPaymentGatewayTest,ModuleBoundaryTest,ContractValidityTest" test
```

**Passed**: 79 tests, 0 failures/errors/skips. Covers all focused F-006 payment, reconciliation, refund, contract, and module-boundary selectors, including full/partial and concurrent refund reservations.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=PaymentRefundIntegrationTest,PaymentRefundTransactionServiceTest,PaymentReconciliationIntegrationTest,PaymentReconciliationServiceTest,PaymentConcurrencyIntegrationTest,PaymentFinalizationServiceTest,PaymentServiceTest,PaymentTransactionServiceTest,PaymentIntegrationTest,MockPaymentGatewayTest,PaymentMigrationTest,OrderPaymentContextIntegrationTest,OrderLifecycleIntegrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest,UnexpectedErrorLoggingTest,IdempotencyKeyNormalizerTest" test
```

**Passed**: 101 tests, 0 failures/errors/skips. Includes payment migration, contract conformance, and preserved Order lifecycle coverage.

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=OrderPaymentContextIntegrationTest,OrderLifecycleIntegrationTest" test
```

**Passed**: 8 PostgreSQL-backed tests, 0 failures/errors/skips. Confirms exact-cutoff expiry, one-time inventory/benefit restoration, and existing order lifecycle behavior.

From the repository root:

```powershell
graphify update .
```

**Passed**: refreshed the local AST graph after payment reconciliation and compensation changes.

```powershell
git diff --check
```

**Passed**: no whitespace errors.

## Cross-feature regression verification

The F-004 cart/pricing selector passed from `backend\`:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=CartServiceTest,CartControllerTest,CartControllerIntegrationTest,CartSessionMergeIntegrationTest,CartPricingServiceTest,CartResponseMapperTest,CartPricingIntegrationTest,CouponApplicationServiceTest,CouponAttemptRateLimiterTest,CartCouponIntegrationTest,GiftPointsServiceTest,CartPointsIntegrationTest,CartMigrationTest,ModuleBoundaryTest,ContractValidityTest,ContractConformanceTest" test
```

**Passed**: 107 tests, 0 failures/errors/skips. Includes cart/pricing, coupon, points, migration, API-conformance, and module-boundary coverage. `CartMigrationTest` verifies the additive V7 payment migration along with its existing cart schema checks.

The F-005 Orders regression selector passed:

```powershell
.\mvnw.cmd -B -ntp -o "-Dtest=BuyAgainIntegrationTest,OrderLifecycleIntegrationTest,OrderHistorySecurityTest,OrderPlacementIntegrationTest,CheckoutQuoteIntegrationTest,ContractValidityTest,OrdersMigrationTest,ModuleBoundaryTest,ProblemFactoryTest,ProblemFormatTest,UnexpectedErrorLoggingTest" test
```

**Passed**: 101 tests, 0 failures/errors/skips. Includes Buy Again, checkout/placement, order lifecycle/history, migration, contract, module-boundary, and error mapping coverage.

## Full verification

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

**Passed**: 547 tests, 0 failures/errors/skips; `BUILD SUCCESS`. This clean run includes all F-006 payment/refund/reconciliation scenarios and the F-004/F-005 regression suites.

From the repository root, `graphify update .` passed and rebuilt the local graph with 4,247 nodes, 12,911 edges, and 255 communities. `graphify path 'PaymentFinalizationService' 'OrderPaymentConfirmationService'` confirmed the extracted one-hop `references` edge. Eight SQL files were skipped because `tree_sitter_sql` is unavailable; AST extraction completed for all 39 code files.

No manual UI journey is part of F-006; customer-facing payment screens are deferred to F-009.
