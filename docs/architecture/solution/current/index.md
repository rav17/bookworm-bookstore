# Book Worm - Shared Current-State Architecture

## Canonical scope and review status

This is the project's single shared current-state diagram set. The Stage 1
system context, use cases, and architecture overview were updated under the
user's Stage 1-only approval to include implemented **F-006 Payments** and
**F-007 Cancel, Return & Shipping** alongside F-001 through F-005. These three
updated views were accepted by the user on 2026-12-06. The Stage 2
logical-components view was also accepted through F-007 on 2026-12-06. The
existing Stage 2 sequence views remain unchanged at their prior accepted
scopes. The three feature-specific Stage 2 sequences for F-006/F-007 were
accepted by the user on 2026-12-06. The Stage 3 security viewpoint update for
F-006/F-007 was also accepted on 2026-12-06; architecture-on-a-page was
accepted through F-007 on 2026-12-06. The three Stage 1 views were updated for
F-008 and accepted by the user on 2026-12-07. The Stage 2 logical-components
view was updated for F-008 and accepted by the user on 2026-12-07; other Stage
2 sequence views remain unchanged. The F-008 recommendations and
entitlement-aware catalogue sequences and the US3 purchase-eligible review
sequence and the US4 member-list sequence were accepted by the user on
2026-12-07. The Stage 3 security viewpoint was updated for F-008 and accepted
by the user on 2026-12-07. Architecture-on-a-page and its README PNG preview
were updated for F-008 and accepted by the user on 2026-12-08. Every view
affected by F-008 is therefore accepted through F-008; unaffected views retain
their prior accepted scopes. The user approved Stage 1 reconciliation of the
System Context and Architecture Overview for implemented F-009 US1-US5; both
revised views were accepted by the user on 2026-12-09. The Use Cases view
remains unchanged because its existing visitor/member goals cover the
implemented storefront journeys. The user approved Stage 2 reconciliation of
the Logical Components view for F-009 US1-US5 on 2026-12-09; the user
accepted the revised view on 2026-12-09. That approval excluded other Stage 2
sequences, Stage 3, deployment/location, README/PNG, application code, and
tests.
The user separately approved a feature-specific F-009 US4 checkout/payment
recovery sequence on 2026-12-09 and accepted it on 2026-12-09.
The user approved and accepted a feature-specific F-009 US5 Buy Again
recovery sequence on 2026-12-09.
The user separately approved an F-009 US1-US5 update to the Stage 3 Security
viewpoint on 2026-12-09 and accepted the update on 2026-12-09.
The user approved the F-009 architecture-on-a-page update and accepted the
view and regenerated PNG preview on 2026-12-09; all other views retain their
recorded acceptance.
On 2026-12-11, the user selected **"Approve Stage 1 diagram reconciliation"**
for the converged customer order lifecycle UI follow-up. Only System Context,
Architecture Overview, and their related index entries were authorized.
The two revised views now include this implemented F-009 follow-up and were
**accepted by the user on 2026-12-11 with the noted limitations**; their
earlier acceptance remains historical.
Use Cases is unchanged. The Logical Components view was revised for the
customer lifecycle UI and accepted by the user on 2026-12-11. The Security
viewpoint was reconciled for the customer lifecycle UI under separate Stage 3
approval and accepted by the user on 2026-12-11 with the limitations below.
On 2026-12-11, the user separately approved a Stage 3 Architecture-on-a-page
reconciliation for the implemented customer lifecycle UI follow-up, including
the diagram, checked-in PNG, README architecture summary, and related index
records. The revised view includes that follow-up and was accepted by the user
on 2026-12-11. This approval did not authorize other views, Stage 2 sequences,
deployment/location changes, application code, or publication.
On 2026-12-11, the user approved Stage 1 reconciliation for converged F-012.
The System Context and Architecture Overview now include the member
recommendations UI and were accepted by the user on 2026-12-11 with the
limitations recorded below. Use Cases remains unchanged because its existing
member recommendations goal already covers this journey.
The Logical Components view also includes F-012 and was accepted on
2026-12-11 with the limitations recorded below. The new F-012 member
recommendations browser sequence was accepted on 2026-12-11 with the
limitations recorded below. A Stage 3 Architecture-on-a-page revision now
includes the F-012 storefront page and was accepted on 2026-12-11 with the
limitations recorded below; its PNG preview and README summary are updated.
Earlier acceptance details are recorded in the registry below. The
member sign-in/profile and catalogue-search sequences and deployment/location
views remain unchanged. The accepted local-development Location view documents
a workflow, not production placement. Earlier interactive-edit checks were
unverified; the latest bounded results are recorded below.

Only source-backed capabilities are included: public database-backed health,
local API documentation, shared request/security/error handling, public
catalogue browsing/search/details/curated sections, member registration and
sessions, profiles, owner-scoped saved addresses, guest/member cart and
pricing previews, member checkout/history/payment, pending-order expiry,
cancellation, shipping quotes and manual progress, returns, and refund
reconciliation, order-history recommendations, entitlement-aware reads using
preconfigured grants, purchase-eligible reviews, and member-owned wishlists
and writer follows. F-009 adds a separate React/TypeScript browser storefront,
implemented through Setup/Foundation and US1-US5: public discovery,
registration/sign-in/sign-out and session handling, basket/address management,
checkout with mock payment, order confirmation/history, and Buy Again. Backend
visibility, identity, authorization, availability, pricing, and basket/order
behavior remain authoritative. F-006 is mock-only: tokens are transient; no
live payment processor or raw card data is used. F-007 uses trusted manual
shipping and return operations, with no carrier integration. F-008 adds no
grant issuance, review moderation, or external recommendation provider.
The implemented F-009 customer lifecycle follow-up adds owner-only
cancellation confirmation, physical-return review, separate order/shipment/
refund progress, and explicit read-only refresh through the existing F-007
APIs. Eligibility, cumulative return quantities, and financial outcomes stay
server-owned; customer screens add no trusted operational controls.
F-012 adds a member-only recommendations route and page to the existing
storefront, using the existing ordered member API with no backend or schema
change. F-008 review, wishlist, and writer-follow screens remain deferred.
Production hosting and deployment topology remain unresolved.
The focused F-004 PostgreSQL selector passed 103 tests, and the full F-004
backend `clean verify` passed 439 tests (0 failures, errors, or skips) on
2026-12-05. The F-005 full backend `clean verify` passed 469 tests; F-006's
full clean verification passed 547 tests. F-007's full clean verification
passed 564 tests before the T034–T037 test additions; the subsequent focused
F-007 selector passed 13 tests with no failures, errors, or skips. The full
suite was not rerun after those test-only additions. The manual local API
journey remains unrun. See the
[F-004 verification evidence](../../../../specs/004-cart-pricing/quickstart.md#successful-full-regression-verification-t040-2026-12-05).
See the [F-005 verification evidence](../../../../specs/005-orders/quickstart.md#successful-full-regression-verification).
See the [F-006 verification evidence](../../../../specs/006-payments/quickstart.md#full-verification)
and [F-007 verification evidence](../../../../specs/007-cancel-return-shipping/tasks.md).
The F-008 focused selector passed 37 tests, the regression selector passed
43 tests, and the full backend `clean verify` passed 589 tests with no
failures, errors, or skips; see [F-008 verification evidence](../../../../specs/008-personalisation-engagement/tasks.md).
For F-009 US1-US5, the final full Playwright regression passed 28/28; focused
T051 passed 1/1 and the auth/cart journeys passed 4/4. Typecheck,
changed-test ESLint, PowerShell fixture parsing, and `git diff --check` passed;
see [F-009 verification evidence](../../../../specs/009-frontend-shopping/quickstart.md)
and [tasks](../../../../specs/009-frontend-shopping/tasks.md).
The customer lifecycle follow-up is implemented and converged in
[its specification](../../../../specs/011-customer-order-lifecycle-ui/spec.md)
and [verification table](../../../../specs/011-customer-order-lifecycle-ui/tasks.md#acceptance-verification-table).
Its final recorded regression passed 149 unit tests and 37 browser tests,
including nine lifecycle journeys; typecheck, lint, and build passed.
These are retained implementation results, not application tests rerun for
this diagram-only stage.
The diagrams reflect implementation, contract, and automated-test evidence;
they do not imply that a manual browser journey or deployment was performed.
No live payment processor, carrier integration, F-008 engagement UI,
production hosting topology, external identity provider,
email service, or self-service admin-provisioning procedure is implied.

## View registry

| View | Stage | Artifact | Acceptance status | Incorporated scope |
|---|---|---|---|---|
| System context | 1 | [system-context.drawio](./system-context.drawio) | F-001–F-003 accepted on 2026-12-04; F-004 accepted on 2026-12-05; F-005 accepted on 2026-12-05; F-006/F-007 accepted on 2026-12-06; F-008 accepted on 2026-12-07; F-009 US1-US5 accepted on 2026-12-09; customer lifecycle revision accepted with noted limitations on 2026-12-11; F-012 revision accepted with noted limitations on 2026-12-11 (authoring approved 2026-12-11) | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 + F-009 US1-US5 + customer lifecycle UI + F-012 member recommendations UI |
| Use cases | 1 | [use-cases.drawio](./use-cases.drawio) | F-001–F-003 accepted on 2026-12-04; F-004 accepted on 2026-12-05; F-005 accepted on 2026-12-05; F-006/F-007 accepted on 2026-12-06; F-008 accepted on 2026-12-07 | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 |
| Architecture overview | 1 | [architecture-overview.drawio](./architecture-overview.drawio) | F-001–F-003 accepted on 2026-12-04; F-004 accepted on 2026-12-05; F-005 accepted on 2026-12-05; F-006/F-007 accepted on 2026-12-06; F-008 accepted on 2026-12-07; F-009 US1-US5 accepted on 2026-12-09; customer lifecycle revision accepted with noted limitations on 2026-12-11; F-012 revision accepted with noted limitations on 2026-12-11 (authoring approved 2026-12-11) | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 + F-009 US1-US5 + customer lifecycle UI + F-012 member recommendations UI |
| Logical components | 2 | [logical-components.drawio](./logical-components.drawio) | F-001–F-003 accepted by user on 2026-12-04; F-004 accepted on 2026-12-05; F-005 accepted by user on 2026-12-05; F-006/F-007 accepted on 2026-12-06; F-008 accepted by user on 2026-12-07; F-009 US1-US5 accepted on 2026-12-09; customer lifecycle UI revision accepted by the user on 2026-12-11; F-012 revision accepted with noted limitations on 2026-12-11 (authoring approved 2026-12-11) | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 + F-009 US1-US5 + customer lifecycle UI + F-012 member recommendations UI |
| Member sign-in and profile sequence | 2 | [member-signin-profile-sequence.drawio](./member-signin-profile-sequence.drawio) | F-002 accepted by user on 2026-12-03; F-004 update accepted by user on 2026-12-05 | F-002 + F-004 |
| Catalogue search sequence | 2 | [catalogue-search-sequence.drawio](./catalogue-search-sequence.drawio) | Accepted by user on 2026-12-04 | F-003 anonymous book search: matching page, empty results, and invalid price range |
| Member recommendations sequence | 2 | [recommendations.drawio](../../features/008-personalisation-engagement/recommendations.drawio) | F-008 accepted by user on 2026-12-07 | F-008 US1: member-scoped order-history recommendations and curated fallback |
| Member recommendations storefront sequence | 2 | [member-recommendations-sequence.drawio](../../features/012-member-recommendations-ui/member-recommendations-sequence.drawio) | F-012 sequence accepted by user on 2026-12-11 (authoring approved 2026-12-11) | F-012 FR-001-FR-005 / SC-001-SC-003: member route, guest no-request branch, ordered list rendering, and identity-change/late-response behavior |
| Entitlement-aware catalogue sequence | 2 | [entitlement-aware-catalogue.drawio](../../features/008-personalisation-engagement/entitlement-aware-catalogue.drawio) | F-008 accepted by user on 2026-12-07 | F-008 US2: public/entitlement-aware search and concealed restricted details |
| Purchase-eligible review sequence | 2 | [purchase-eligible-review.drawio](../../features/008-personalisation-engagement/purchase-eligible-review.drawio) | F-008 accepted by user on 2026-12-07 | F-008 US3: purchase-eligible review submission and public-safe review reads |
| Member lists sequence | 2 | [member-lists.drawio](../../features/008-personalisation-engagement/member-lists.drawio) | F-008 accepted by user on 2026-12-07 | F-008 US4: member-owned wishlist and followed-writer lists |
| Checkout, mock payment and recovery sequence | 2 | [checkout-payment-recovery.drawio](../../features/009-frontend-shopping/checkout-payment-recovery.drawio) | F-009 US4 approved for authoring and accepted by user on 2026-12-09 | F-009 US4: reviewed order placement, mock/zero-payable completion, and same-key recovery after interruption |
| Buy Again and recovery sequence | 2 | [buy-again-recovery.drawio](../../features/009-frontend-shopping/buy-again-recovery.drawio) | F-009 US5 approved for authoring and accepted by user on 2026-12-09 | F-009 US5 AC3-AC4: current-term all-or-nothing basket merge and same-key recovery after interruption |
| Payment confirmation and reconciliation sequence | 2 | [payment-confirmation-reconciliation.drawio](../../features/006-payments/payment-confirmation-reconciliation.drawio) | Accepted by user on 2026-12-06 | F-006 member payment, order confirmation, and scheduled reconciliation of uncertain outcomes |
| Cancellation and refund sequence | 2 | [cancellation-refund.drawio](../../features/007-cancel-return-shipping/cancellation-refund.drawio) | Accepted by user on 2026-12-06 | F-007 eligible cancellation and later asynchronous cash-refund processing |
| Return acceptance and refund sequence | 2 | [return-acceptance-refund.drawio](../../features/007-cancel-return-shipping/return-acceptance-refund.drawio) | Accepted by user on 2026-12-06 | F-007 member return request, trusted manual progress/decision, and asynchronous refund |
| Security viewpoint | 3 | [security-viewpoint.drawio](./security-viewpoint.drawio) | F-001–F-003 accepted by user on 2026-12-04; F-004 update accepted on 2026-12-05; F-005 update accepted on 2026-12-05; F-006/F-007 update accepted on 2026-12-06; F-008 update accepted on 2026-12-07; F-009 US1-US5 update accepted by user on 2026-12-09; customer lifecycle UI revision accepted by user with noted limitations (2026-12-11) | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 + F-009 US1-US5 + customer lifecycle UI |
| Architecture-on-a-page | 3 | [architecture-on-a-page.drawio](./architecture-on-a-page.drawio) ([PNG preview](./architecture-on-a-page.png)) | F-001–F-003 accepted by user on 2026-12-04; F-004 update accepted by user on 2026-12-05; F-005 update accepted by user on 2026-12-05; F-006/F-007 update accepted by user on 2026-12-06; F-008 update accepted by user on 2026-12-08; F-009 US1-US5 update accepted by user on 2026-12-09; customer lifecycle UI follow-up update accepted by user on 2026-12-11; F-012 revision accepted by user on 2026-12-11 (authoring approved 2026-12-11) | F-001 + F-002 + F-003 + F-004 + F-005 + F-006 + F-007 + F-008 + F-009 US1-US5 + customer lifecycle UI follow-up + F-012 member recommendations UI |
| Deployment units | 3 | [deployment-units.drawio](./deployment-units.drawio) | Accepted by user on 2026-12-03 | F-001 + F-002 |
| Local development location | 3 | [local-development-location.drawio](./local-development-location.drawio) | Accepted by user on 2026-12-03 | Documented local workflow only; database is a configurable endpoint with unresolved physical placement |

These are logical responsibility and interaction views, not deployment
diagrams. The F-009 storefront is a separate browser client to the existing
backend; local Vite `/api` proxying is documented, but production hosting and
origin remain unresolved. ADMIN includes member permissions; trusted ADMIN
operations are limited to manual shipping/return progress and return
decisions. No self-service admin provisioning is shown.

## Feature/bug-to-view mapping and source evidence

| Feature / requirements | Views and cell IDs | Implementation evidence |
|---|---|---|
| F-012 member recommendations UI, FR-001-FR-006 and SC-001-SC-004 | System Context changed: `title`, `storefront`, `scope-note`, `legend`; existing `visitor-storefront` and `storefront-backend` relationships retained. Architecture Overview changed: `title`, `storefront`, `module-note`, `legend`; existing storefront/security and API relationships retained. Logical Components changed: `title`, `storefront-boundary`, `frontend-features`, `frontend-state`, `frontend-api`, `scope-note`; existing routing, feature/state/API, and backend relationships retained. F-012 storefront sequence added: `title`, `subtitle`, `browser`, `router`, `session`, `page`, `query`, `endpoint`, `alt-session`, `alt-result`, `m01`-`m18`, `scope-note`, `baseline-link`; shows guest no-request, member ordered read/render, and identity-change cleanup. Existing F-008 server-side recommendations sequence remains unchanged. Use Cases is unchanged: the existing `member` actor and `uc-recommendations` goal already cover this journey. No backend, schema, deployment, or external integration boundary changed. | [F-012 specification](../../../../specs/012-member-recommendations-ui/spec.md), [approved plan](../../../../specs/012-member-recommendations-ui/plan.md), [tasks and convergence evidence](../../../../specs/012-member-recommendations-ui/tasks.md), [verification guide](../../../../specs/012-member-recommendations-ui/quickstart.md), [RecommendationsPage.tsx](../../../../frontend/src/features/catalog/RecommendationsPage.tsx), [catalogApi.ts](../../../../frontend/src/features/catalog/catalogApi.ts), [AppShell.tsx](../../../../frontend/src/app/AppShell.tsx), [router.tsx](../../../../frontend/src/app/router.tsx), [providers.tsx](../../../../frontend/src/app/providers.tsx), [queryClient.ts](../../../../frontend/src/shared/api/queryClient.ts), [F-012 storefront sequence](../../features/012-member-recommendations-ui/member-recommendations-sequence.drawio), [existing F-008 server sequence](../../features/008-personalisation-engagement/recommendations.drawio), [OpenAPI contract](../../../../api/openapi.yaml) |
| F-012 Stage 3 Architecture-on-a-page summary | Architecture-on-a-page changed: `title`, `storefront`, and `scope-note`; existing API/security/domain/persistence relationships retained. Explicitly identifies the member recommendations UI while preserving the existing ordered API and server-side selection/fallback; the Security viewpoint remains unchanged because its accepted controls already cover this flow. | [F-012 specification](../../../../specs/012-member-recommendations-ui/spec.md), [approved plan](../../../../specs/012-member-recommendations-ui/plan.md), [RecommendationsPage.tsx](../../../../frontend/src/features/catalog/RecommendationsPage.tsx), [AppShell.tsx](../../../../frontend/src/app/AppShell.tsx), [catalogApi.ts](../../../../frontend/src/features/catalog/catalogApi.ts), [RecommendationController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/RecommendationController.java), [Architecture-on-a-page](./architecture-on-a-page.drawio) |
| F-009 customer lifecycle UI follow-up (specs/011), Stage 3 Architecture-on-a-page reconciliation | Architecture-on-a-page changed: `title`, `storefront`, and `scope-note`; existing `visitor-storefront` and `api-request` relationships retained. Backend API/security, domain, persistence, and deployment boundaries are unchanged; no new component or integration is implied. | [Specification](../../../../specs/011-customer-order-lifecycle-ui/spec.md), [approved plan](../../../../specs/011-customer-order-lifecycle-ui/plan.md), [tasks and convergence evidence](../../../../specs/011-customer-order-lifecycle-ui/tasks.md), [OrderLifecyclePanel.tsx](../../../../frontend/src/features/orders/OrderLifecyclePanel.tsx), [orderLifecycleApi.ts](../../../../frontend/src/features/orders/orderLifecycleApi.ts), [OrderCancellationService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationService.java), [OrderReturnService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnService.java) |
| F-009 customer lifecycle UI follow-up (specs/011), FR-001-FR-012 and SC-001-SC-006: owner-only cancellation, physical returns, separate shipment/refund progress, recovery, and server authority | Context changed: `title`, `visitor`, `storefront`, `visitor-storefront`, `scope-note`; existing `storefront-backend` API relationship retained. Overview changed: `title`, `storefront`, `module-note`; existing `storefront-security` API/security relationship retained. Logical Components changed: `title`, `storefront-boundary`, `frontend-features`, `frontend-state`, `frontend-api`, `scope-note`; existing `frontend-features-state`, `frontend-features-api`, `client-security`, and `security-order` relationships retained. Security viewpoint changed: `title`, `browser-state`, `scope-note`; existing `order-access`, `api-exchange`, `recovery-lifecycle`, and `filter-orders` retained. No backend security filter, API, database, or trust-boundary change. Unchanged Use Cases goals `uc-orders`, `uc-cancel-order`, `uc-request-return` already cover these customer actions. Other Stage 2 sequences remain separately gated. | [Specification](../../../../specs/011-customer-order-lifecycle-ui/spec.md), [approved plan](../../../../specs/011-customer-order-lifecycle-ui/plan.md), [tasks and convergence evidence](../../../../specs/011-customer-order-lifecycle-ui/tasks.md), [OrderDetailPage.tsx](../../../../frontend/src/features/orders/OrderDetailPage.tsx), [OrderLifecyclePanel.tsx](../../../../frontend/src/features/orders/OrderLifecyclePanel.tsx), [orderLifecycleApi.ts](../../../../frontend/src/features/orders/orderLifecycleApi.ts), [recovery.ts](../../../../frontend/src/shared/api/recovery.ts), [lifecycle browser assertions](../../../../frontend/e2e/order-lifecycle.spec.ts), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [OrderCancellationService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationService.java), [OrderReturnService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnService.java), [providers.tsx](../../../../frontend/src/app/providers.tsx), [existing F-007 contract and rules](../../../../specs/007-cancel-return-shipping/plan.md) |
| F-006 implemented-scope summary | Architecture-on-a-page: `security-controls`, `api-surface`, `payment-domain`, `order-domain`, `data-boundary`, `persistence`, `api-payment`, `api-order`, `order-persistence`, `scope-note`. | [F-006 specification](../../../../specs/006-payments/spec.md), [PaymentController.java](../../../../backend/src/main/java/com/bookworm/payment/web/PaymentController.java), [PaymentApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentApplicationService.java), [MockPaymentGateway.java](../../../../backend/src/main/java/com/bookworm/payment/adapter/mock/MockPaymentGateway.java), [PaymentOrderRefundJob.java](../../../../backend/src/main/java/com/bookworm/payment/job/PaymentOrderRefundJob.java), [PaymentOrderRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java), [V7__payments.sql](../../../../backend/src/main/resources/db/migration/V7__payments.sql), [F-006 verification](../../../../specs/006-payments/quickstart.md) |
| F-007 implemented-scope summary | Architecture-on-a-page: `security-controls`, `api-surface`, `shipping-domain`, `order-domain`, `data-boundary`, `persistence`, `api-order`, `order-persistence`, `scope-note`. | [F-007 specification](../../../../specs/007-cancel-return-shipping/spec.md), [OrderCancellationController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderCancellationController.java), [OrderReturnController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderReturnController.java), [ShipmentOperationsController.java](../../../../backend/src/main/java/com/bookworm/order/web/ShipmentOperationsController.java), [ReturnOperationsController.java](../../../../backend/src/main/java/com/bookworm/order/web/ReturnOperationsController.java), [ShippingFulfillmentService.java](../../../../backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java), [V8__cancel_return_shipping.sql](../../../../backend/src/main/resources/db/migration/V8__cancel_return_shipping.sql), [V9__return_decision_idempotency.sql](../../../../backend/src/main/resources/db/migration/V9__return_decision_idempotency.sql), [F-007 verification](../../../../specs/007-cancel-return-shipping/tasks.md) |
| F-008 implemented-scope summary | Architecture-on-a-page: `title`, `security-controls`, `api-surface`, `catalogue-domain`, `engagement-domain`, `data-boundary`, `persistence`, `api-engagement`, `engagement-persistence`, `scope-note`. | [F-008 specification](../../../../specs/008-personalisation-engagement/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [RecommendationController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/RecommendationController.java), [BookReviewController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/BookReviewController.java), [WishlistController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WishlistController.java), [WriterFollowController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WriterFollowController.java), [BookAccessService.java](../../../../backend/src/main/java/com/bookworm/catalog/access/BookAccessService.java), [V10__personalisation_engagement.sql](../../../../backend/src/main/resources/db/migration/V10__personalisation_engagement.sql), [F-008 tasks and verification](../../../../specs/008-personalisation-engagement/tasks.md) |
| F-009 US1-US5: public discovery, account/session, basket/address, checkout/mock payment, order history and Buy Again | Context: `visitor`, `storefront`, `visitor-storefront`, `storefront-backend`, `backend`, `database`, `scope-note`. Overview: `storefront`, `storefront-security`, `backend-boundary`, `security`, `api-adapters`, `catalogue-usecases`, `member-usecases`, `cart-usecases`, `cart-persistence`, `order-usecases`, `payment-usecases`, `module-note`. Logical Components: `title`, `client`, `storefront-boundary`, `frontend-routing`, `frontend-features`, `frontend-state`, `frontend-api`, `browser-storefront`, `frontend-routing-features`, `frontend-features-state`, `frontend-features-api`, `client-security`, `application-boundary`, `security`, `scope-note`. Use Cases is unchanged: existing goal cells `uc-catalogue-home`, `uc-catalogue-browse`, `uc-book-details`, `uc-register`, `uc-signin`, `uc-logout`, `uc-addresses`, `uc-cart`, `uc-benefits`, `uc-checkout`, `uc-orders`, `uc-buy-again`, and `uc-pay-order` already represent these interactions. | [F-009 specification (US1-US5, FR-001-FR-019)](../../../../specs/009-frontend-shopping/spec.md), [approved plan](../../../../specs/009-frontend-shopping/plan.md), [tasks and convergence evidence](../../../../specs/009-frontend-shopping/tasks.md), [router.tsx](../../../../frontend/src/app/router.tsx), [AppShell.tsx](../../../../frontend/src/app/AppShell.tsx), [providers.tsx](../../../../frontend/src/app/providers.tsx), [sessionContext.ts](../../../../frontend/src/app/sessionContext.ts), [queryClient.ts](../../../../frontend/src/shared/api/queryClient.ts), [recovery.ts](../../../../frontend/src/shared/api/recovery.ts), [HomePage.tsx](../../../../frontend/src/features/catalog/HomePage.tsx), [CatalogPage.tsx](../../../../frontend/src/features/catalog/CatalogPage.tsx), [catalogApi.ts](../../../../frontend/src/features/catalog/catalogApi.ts), [ProductDetailPage.tsx](../../../../frontend/src/features/product/ProductDetailPage.tsx), [AddToBasketForm.tsx](../../../../frontend/src/features/product/AddToBasketForm.tsx), [SignInPage.tsx](../../../../frontend/src/features/auth/SignInPage.tsx), [RegisterPage.tsx](../../../../frontend/src/features/auth/RegisterPage.tsx), [CartPage.tsx](../../../../frontend/src/features/cart/CartPage.tsx), [AddressBook.tsx](../../../../frontend/src/features/cart/AddressBook.tsx), [CheckoutQuote.tsx](../../../../frontend/src/features/cart/CheckoutQuote.tsx), [OrderHistoryPage.tsx](../../../../frontend/src/features/orders/OrderHistoryPage.tsx), [BuyAgainButton.tsx](../../../../frontend/src/features/orders/BuyAgainButton.tsx), [PaymentPage.tsx](../../../../frontend/src/features/payment/PaymentPage.tsx), [client.ts](../../../../frontend/src/shared/api/client.ts), [OpenAPI contract](../../../../api/openapi.yaml), [F-009 verification](../../../../specs/009-frontend-shopping/quickstart.md) |
| F-009 US4 / AC1-AC5, FR-010-FR-013, SC-001/SC-003: member order placement, mock payment, zero-payable completion and interrupted-response recovery | Sequence: `title`, `member`, `checkout-ui`, `recovery-store`, `http-client`, `order-api`, `payment-api`, `mock-gateway`, `postgres`, `positive-label`, `zero-label`, `recovery-label`, `m01`-`m56`, `placement-note`, `scope-note`, `baseline-link`. The existing F-006 sequence remains the backend payment/reconciliation view; this F-009 view adds browser placement and recovery. | [F-009 US4 and acceptance scenarios](../../../../specs/009-frontend-shopping/spec.md), [customer journey contract map](../../../../specs/009-frontend-shopping/contracts/customer-journey.md), [approved plan](../../../../specs/009-frontend-shopping/plan.md), [CheckoutQuote.tsx](../../../../frontend/src/features/cart/CheckoutQuote.tsx), [PlaceOrderAction.tsx](../../../../frontend/src/features/cart/PlaceOrderAction.tsx), [placeOrder.ts](../../../../frontend/src/features/cart/placeOrder.ts), [PaymentPage.tsx](../../../../frontend/src/features/payment/PaymentPage.tsx), [paymentApi.ts](../../../../frontend/src/features/payment/paymentApi.ts), [ordersApi.ts](../../../../frontend/src/features/orders/ordersApi.ts), [recovery.ts](../../../../frontend/src/shared/api/recovery.ts), [client.ts](../../../../frontend/src/shared/api/client.ts), [OrderController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderController.java), [OrderPlacementService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderPlacementService.java), [OrderPlacementTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java), [PaymentController.java](../../../../backend/src/main/java/com/bookworm/payment/web/PaymentController.java), [PaymentApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentApplicationService.java), [PaymentTransactionService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentTransactionService.java), [PaymentFinalizationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentFinalizationService.java), [OpenAPI order/payment operations](../../../../api/openapi.yaml), [accepted F-006 payment sequence](../../features/006-payments/payment-confirmation-reconciliation.drawio) |
| F-009 US5 AC3-AC4, FR-011, FR-015: Buy Again current-term atomic basket merge and same-key recovery | Sequence: `title`, `member`, `orders-ui`, `recovery-store`, `http-client`, `order-api`, `order-service`, `cart-service`, `offers-service`, `postgres`, `success-label`, `unavailable-label`, `recovery-label`, `m01`-`m42`, `recovery-note`, `scope-note`, `baseline-link`. | [F-009 US5 and acceptance scenarios](../../../../specs/009-frontend-shopping/spec.md), [customer journey contract map](../../../../specs/009-frontend-shopping/contracts/customer-journey.md), [BuyAgainButton.tsx](../../../../frontend/src/features/orders/BuyAgainButton.tsx), [buyAgainApi.ts](../../../../frontend/src/features/orders/buyAgainApi.ts), [recovery.ts](../../../../frontend/src/shared/api/recovery.ts), [OrderController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderController.java), [OrderBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderBuyAgainService.java), [CartBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/cart/order/CartBuyAgainService.java), [OpenAPI Buy Again operation](../../../../api/openapi.yaml), [US5 frontend verification](../../../../specs/009-frontend-shopping/tasks.md) |
| F-009 US1-US5 security: FR-004, FR-006, FR-011, FR-013, FR-015, FR-018-FR-019; SC-003/SC-004 | Security viewpoint: `title`, `browser-boundary`, `client`, `browser-state`, `security-filter`, `api-exchange`, `server-session`, `order-access`, `database`, `backend-data`, `recovery-lifecycle`, `scope-note`. | [F-009 specification security/privacy requirements](../../../../specs/009-frontend-shopping/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [client.ts](../../../../frontend/src/shared/api/client.ts), [csrf.ts](../../../../frontend/src/shared/api/csrf.ts), [providers.tsx](../../../../frontend/src/app/providers.tsx), [sessionActions.ts](../../../../frontend/src/features/auth/sessionActions.ts), [queryClient.ts](../../../../frontend/src/shared/api/queryClient.ts), [recovery.ts](../../../../frontend/src/shared/api/recovery.ts), [OrderBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderBuyAgainService.java), [CartBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/cart/order/CartBuyAgainService.java), [OpenAPI contract](../../../../api/openapi.yaml), [F-009 tasks and verification](../../../../specs/009-frontend-shopping/tasks.md) |
| F-009 architecture-on-a-page summary | Architecture-on-a-page: `title`, `visitor`, `storefront`, `visitor-storefront`, `backend`, `api-request`, `security-controls`, `filter-api`, `api-surface`, `scope-note`. | [F-009 specification](../../../../specs/009-frontend-shopping/spec.md), [approved plan](../../../../specs/009-frontend-shopping/plan.md), [tasks and convergence evidence](../../../../specs/009-frontend-shopping/tasks.md), [AppShell.tsx](../../../../frontend/src/app/AppShell.tsx), [router.tsx](../../../../frontend/src/app/router.tsx), [client.ts](../../../../frontend/src/shared/api/client.ts), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [OpenAPI contract](../../../../api/openapi.yaml), [F-009 verification](../../../../specs/009-frontend-shopping/quickstart.md) |
| F-001 FR-004: anonymous database-backed health | Context: `backend`, `client-backend`, `backend-database`. Use cases: `uc-health`, `visitor-health`. Overview: `health`, `security-health`, `health-database`. | [HealthController.java](../../../../backend/src/main/java/com/bookworm/platform/health/HealthController.java), [HealthService.java](../../../../backend/src/main/java/com/bookworm/platform/health/HealthService.java), [DatabaseProbe.java](../../../../backend/src/main/java/com/bookworm/platform/health/DatabaseProbe.java) |
| F-001 FR-010: local contract documentation | Context: `developer`, `developer-docs`. Use cases: `developer`, `uc-docs`, `developer-docs`. Overview: `docs`, `security-docs`. | [DocsResourceConfig.java](../../../../backend/src/main/java/com/bookworm/platform/docs/DocsResourceConfig.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [pom.xml](../../../../backend/pom.xml) (build-time contract copy) |
| F-001 FR-005, FR-009, FR-011-FR-018: platform boundaries, persistence and cross-cutting controls | Overview: `backend-boundary`, `security`, `module-note`, `migrations`, `migrations-database`. Components: `security`, `platform-adapters`, `platform-services`, `database`, `platform-database`. | [F-001 specification](../../../../specs/001-platform-foundation/spec.md), [BookWormApplication.java](../../../../backend/src/main/java/com/bookworm/BookWormApplication.java), [application.yml](../../../../backend/src/main/resources/application.yml), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [runbook](../../../runbook.md) |
| F-002 FR-001-FR-006, FR-010-FR-012: registration, profile, sessions and access controls | Context: `client`, `backend`, `client-backend`. Use cases: `uc-csrf`, `uc-register`, `uc-signin`, `uc-profile`, `uc-logout`, `admin-note`. Overview: `security`, `api-adapters`, `member-usecases`. | [F-002 specification](../../../../specs/002-member-access/spec.md), [AuthenticationController.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java), [MemberController.java](../../../../backend/src/main/java/com/bookworm/member/web/MemberController.java), [MemberRegistrationService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberRegistrationService.java), [MemberProfileService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberProfileService.java) |
| F-002 FR-007-FR-009, FR-013: addresses and additive migration | Use cases: `uc-addresses`, `csrf-note`. Overview: `member-usecases`, `persistence`, `database`, `migrations`, `persistence-database`. | [MemberAddressController.java](../../../../backend/src/main/java/com/bookworm/member/web/MemberAddressController.java), [MemberAddressService.java](../../../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java), [V2__member_access.sql](../../../../backend/src/main/resources/db/migration/V2__member_access.sql), [OpenAPI contract](../../../../api/openapi.yaml) |
| F-002 member responsibilities and persistence dependencies | Components: `member-adapters`, `identity`, `member-services`, `member-persistence`, `adapter-identity`, `identity-services`, `member-repository`. | [MemberController.java](../../../../backend/src/main/java/com/bookworm/member/web/MemberController.java), [AuthenticationController.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java), [MemberRegistrationService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberRegistrationService.java), [MemberProfileService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberProfileService.java), [MemberAddressService.java](../../../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java), [MemberAccountRepository.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberAccountRepository.java) |
| F-003 FR-001–FR-014, SC-001–SC-005: public catalogue discovery and curated reads | Context: `client`, `backend`, `database`, `client-backend`, `backend-database`, `scope-note`. Use cases: `visitor`, `member`, `system-boundary`, `uc-catalogue-browse`, `uc-book-details`, `uc-catalogue-home`. Overview: `api-adapters`, `catalogue-usecases`, `catalogue-persistence`, `database`, `migrations`, `api-catalogue-usecases`, `catalogue-usecases-persistence`, `catalogue-persistence-database`. Components: `catalogue-adapters`, `catalogue-services`, `catalogue-persistence`, `database`, `security-catalogue`, `adapter-catalogue`, `catalogue-usecases-persistence`, `catalogue-persistence-database`. Security: `security-filter`, `catalogue-access`, `data-boundary`, `database`, `api-exchange`, `filter-catalogue`, `backend-data`. Architecture-on-a-page: `security-controls`, `api-surface`, `catalogue-domain`, `data-boundary`, `persistence`, `api-catalogue`, `catalogue-persistence`. | [F-003 specification](../../../../specs/003-catalogue-discovery/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [CatalogueController.java](../../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java), [BookSearchService.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java), [BookSearchRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [V3__catalogue.sql](../../../../backend/src/main/resources/db/migration/V3__catalogue.sql), [V4__catalogue_demo_data.sql](../../../../backend/src/main/resources/db/migration/V4__catalogue_demo_data.sql), [F-003 tasks and verification](../../../../specs/003-catalogue-discovery/tasks.md) |
| F-004 FR-001–FR-009: guest/member baskets, sign-in transfer, current-price and benefit previews, and preservation of existing behavior | Context: `client`, `backend`, `database`, `client-backend`, `backend-database`, `scope-note`. Use cases: `visitor`, `member`, `system-boundary`, `uc-cart`, `uc-benefits`, `visitor-cart`, `member-cart`, `member-benefits`, `csrf-note`. Overview: `api-adapters`, `cart-usecases`, `cart-persistence`, `database`, `migrations`, `api-cart-usecases`, `member-cart-transfer`, `cart-usecases-persistence`, `cart-catalogue-read`, `cart-persistence-database`. Components: `cart-adapters`, `cart-services`, `cart-persistence`, `security-cart`, `adapter-cart`, `member-cart-transfer`, `cart-catalogue-offer`, `cart-services-persistence`, `cart-persistence-database`. Member sequence: `session-strategy`, `context-repository`, `cart-transfer-service`, `guest-cart-session-store`, `cart-repositories`, `m28`–`m37`. Security: `security-filter`, `cart-access`, `server-session`, `database`, `filter-cart`. Architecture-on-a-page: `security-controls`, `api-surface`, `cart-domain`, `persistence`, `api-cart`, `cart-persistence`. | [F-004 specification](../../../../specs/004-cart-pricing/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [CartController.java](../../../../backend/src/main/java/com/bookworm/cart/web/CartController.java), [CartService.java](../../../../backend/src/main/java/com/bookworm/cart/service/CartService.java), [CartTransferService.java](../../../../backend/src/main/java/com/bookworm/cart/service/CartTransferService.java), [GuestCartSessionStore.java](../../../../backend/src/main/java/com/bookworm/cart/session/GuestCartSessionStore.java), [GuestCartTransferRepository.java](../../../../backend/src/main/java/com/bookworm/cart/persistence/GuestCartTransferRepository.java), [MemberCartRepository.java](../../../../backend/src/main/java/com/bookworm/cart/persistence/MemberCartRepository.java), [CartOfferReadService.java](../../../../backend/src/main/java/com/bookworm/catalog/book/CartOfferReadService.java), [AuthenticationController.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [V5__cart_pricing.sql](../../../../backend/src/main/resources/db/migration/V5__cart_pricing.sql), [F-004 verification status](../../../../specs/004-cart-pricing/tasks.md) |
| F-005 FR-001–FR-009, SC-001–SC-005: member checkout and placement, immutable private order history, pending-payment expiry, and all-or-nothing Buy Again | Context: `client`, `backend`, `database`, `client-backend`, `backend-database`, `scope-note`. Use cases: `member`, `system-boundary`, `uc-checkout`, `uc-orders`, `uc-buy-again`, `member-checkout`, `member-orders`, `member-buy-again`, `csrf-note`. Overview: `backend-boundary`, `api-adapters`, `order-usecases`, `order-persistence`, `database`, `migrations`, `api-order-usecases`, `order-member-address`, `order-catalogue-stock`, `order-cart`, `order-usecases-persistence`, `order-persistence-database`, `module-note`, `legend`. Components: `application-boundary`, `security`, `order-adapters`, `order-services`, `order-persistence`, `member-services`, `catalogue-services`, `cart-services`, `database`, `security-order`, `adapter-order`, `order-member-address`, `order-catalogue-stock`, `order-cart`, `order-services-persistence`, `order-persistence-database`. Security: `security-filter`, `order-access`, `data-boundary`, `database`, `filter-orders`. Architecture-on-a-page: `security-controls`, `api-surface`, `order-domain`, `data-boundary`, `persistence`, `api-order`, `order-persistence`, `scope-note`. | [F-005 specification](../../../../specs/005-orders/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [OrderController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderController.java), [OrderPlacementTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderPlacementTransactionService.java), [OrderQueryService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderQueryService.java), [OrderBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderBuyAgainService.java), [OrderExpiryJob.java](../../../../backend/src/main/java/com/bookworm/order/job/OrderExpiryJob.java), [OrderPaymentConfirmationService.java](../../../../backend/src/main/java/com/bookworm/order/payment/OrderPaymentConfirmationService.java), [CartOrderCheckoutService.java](../../../../backend/src/main/java/com/bookworm/cart/order/CartOrderCheckoutService.java), [CartBuyAgainService.java](../../../../backend/src/main/java/com/bookworm/cart/order/CartBuyAgainService.java), [CatalogOrderStockService.java](../../../../backend/src/main/java/com/bookworm/catalog/order/CatalogOrderStockService.java), [OrderAddressService.java](../../../../backend/src/main/java/com/bookworm/member/order/OrderAddressService.java), [V6__orders.sql](../../../../backend/src/main/resources/db/migration/V6__orders.sql), [F-005 verification status](../../../../specs/005-orders/tasks.md), [OrderHistorySecurityTest.java](../../../../backend/src/test/java/com/bookworm/order/OrderHistorySecurityTest.java) |
| F-006 FR-001–FR-012, SC-001–SC-006: owner-authorized mock token payments, safe idempotency/reconciliation, confirmation and trusted refunds | Context: `client`, `backend`, `database`, `client-backend`, `backend-database`, `scope-note`. Use cases: `member`, `system-boundary`, `uc-pay-order`, `uc-orders`, `member-pay-order`, `member-orders`, `csrf-note`. Overview: `backend-boundary`, `api-adapters`, `order-usecases`, `payment-usecases`, `database`, `migrations`, `security-api`, `payment-order-context`, `module-note`. Components: `payment-module`, `payment-order-apis`, `payment-database`, `database`. Security: `client`, `backend-boundary`, `security-filter`, `order-access`, `payment-mock`, `data-boundary`, `database`, `api-exchange`, `filter-orders`, `order-payment-mock`, `backend-data`. | [F-006 specification](../../../../specs/006-payments/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [PaymentRequestDeserializer.java](../../../../backend/src/main/java/com/bookworm/payment/web/PaymentRequestDeserializer.java), [OpenAPI contract](../../../../api/openapi.yaml), [PaymentController.java](../../../../backend/src/main/java/com/bookworm/payment/web/PaymentController.java), [PaymentApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentApplicationService.java), [PaymentFinalizationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentFinalizationService.java), [PaymentReconciliationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentReconciliationService.java), [PaymentOrderRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java), [PaymentRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentRefundApplicationService.java), [MockPaymentGateway.java](../../../../backend/src/main/java/com/bookworm/payment/adapter/mock/MockPaymentGateway.java), [PaymentGatewayRequest.java](../../../../backend/src/main/java/com/bookworm/payment/gateway/PaymentGatewayRequest.java), [PaymentAttempt.java](../../../../backend/src/main/java/com/bookworm/payment/model/PaymentAttempt.java), [ModuleBoundaryTest.java](../../../../backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java), [V7__payments.sql](../../../../backend/src/main/resources/db/migration/V7__payments.sql), [F-006 verification](../../../../specs/006-payments/quickstart.md) |
| F-007 FR-001–FR-012, SC-001–SC-008: eligible cancellation/returns, shipping quotes, trusted manual shipment progress and refund reconciliation | Context: `client`, `backend`, `database`, `client-backend`, `backend-database`, `scope-note`. Use cases: `member`, `operations-admin`, `system-boundary`, `uc-checkout`, `uc-orders`, `uc-cancel-order`, `uc-request-return`, `uc-shipment-progress`, `uc-return-decision`, `member-checkout`, `member-orders`, `member-cancel-order`, `member-request-return`, `admin-shipment-progress`, `admin-return-decision`, `csrf-note`, `admin-note`. Overview: `api-adapters`, `order-usecases`, `order-persistence`, `shipping-usecases`, `database`, `migrations`, `module-note`, `order-shipping`, `order-usecases-persistence`, `order-persistence-database`. Components: `order-adapters`, `order-services`, `order-persistence`, `payment-module`, `payment-order-apis`, `shipping-module`, `order-shipping`, `shipping-database`, `database`. Security: `client`, `backend-boundary`, `security-filter`, `order-access`, `operations-access`, `data-boundary`, `database`, `api-exchange`, `filter-orders`, `backend-data`. | [F-007 specification](../../../../specs/007-cancel-return-shipping/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [OpenAPI contract](../../../../api/openapi.yaml), [OrderReturnController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderReturnController.java), [OrderCancellationController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderCancellationController.java), [OrderCancellationService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationService.java), [OrderCancellationTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationTransactionService.java), [OrderReturnService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnService.java), [OrderReturnOperationsService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnOperationsService.java), [ShipmentOperationsController.java](../../../../backend/src/main/java/com/bookworm/order/web/ShipmentOperationsController.java), [ReturnOperationsController.java](../../../../backend/src/main/java/com/bookworm/order/web/ReturnOperationsController.java), [MemberAuthorizationConfiguration.java](../../../../backend/src/main/java/com/bookworm/member/security/MemberAuthorizationConfiguration.java), [FulfillmentService.java](../../../../backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java), [ShippingFulfillmentService.java](../../../../backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java), [PaymentOrderRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java), [ModuleBoundaryTest.java](../../../../backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java), [V8__cancel_return_shipping.sql](../../../../backend/src/main/resources/db/migration/V8__cancel_return_shipping.sql), [V9__return_decision_idempotency.sql](../../../../backend/src/main/resources/db/migration/V9__return_decision_idempotency.sql), [CancelReturnShippingMigrationTest.java](../../../../backend/src/test/java/com/bookworm/persistence/CancelReturnShippingMigrationTest.java), [F-007 verification](../../../../specs/007-cancel-return-shipping/tasks.md) |
| F-008 FR-001–FR-011, SC-001–SC-004: member-specific recommendations, entitlement-aware catalogue reads, purchase-eligible reviews, and private wishlists/writer follows | Context: `backend`, `database`, `scope-note`. Use cases: `visitor-catalogue-browse`, `visitor-book-details`, `member`, `uc-catalogue-browse`, `uc-book-details`, `member-catalogue-browse`, `member-book-details`, `uc-recommendations`, `uc-submit-review`, `uc-wishlist`, `uc-follow-writers`, `csrf-note`, `member-recommendations`, `member-submit-review`, `member-wishlist`, `member-follow-writers`. Overview: `api-adapters`, `catalogue-usecases`, `engagement-usecases`, `persistence`, `database`, `module-note`, `api-engagement-usecases`, `engagement-catalogue-boundary`, `engagement-order-boundary`, `engagement-persistence`. Components: `security-engagement`, `catalogue-adapters`, `catalogue-services`, `order-services`, `engagement-adapters`, `engagement-services`, `engagement-persistence`, `adapter-engagement`, `engagement-catalogue-api`, `engagement-order-api`, `engagement-services-persistence`, `engagement-persistence-database`, `database`. Recommendations sequence: `client`, `security`, `controller`, `recommendation-service`, `order-api`, `order-repository`, `catalog-api`, `catalog-repositories`, `postgres`, `m01`–`m26`, `opt-history`, `alt-results`, `ranking-note`, `personalized-branch`, `fallback-note`, `baseline-link`. Entitlement catalogue sequence: `client`, `security`, `controller`, `search-service`, `access-service`, `search-repository`, `detail-service`, `detail-repository`, `postgres`, `m01`–`m27`, `detail-result`, `search-policy-note`, `policy-note`, `baseline-link`. | [F-008 specification](../../../../specs/008-personalisation-engagement/spec.md), [F-008 plan](../../../../specs/008-personalisation-engagement/plan.md), [OpenAPI contract](../../../../api/openapi.yaml), [RecommendationController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/RecommendationController.java), [RecommendationService.java](../../../../backend/src/main/java/com/bookworm/engagement/recommendation/RecommendationService.java), [OrderEngagementService.java](../../../../backend/src/main/java/com/bookworm/order/engagement/OrderEngagementService.java), [OrderRepository.java](../../../../backend/src/main/java/com/bookworm/order/persistence/OrderRepository.java), [CatalogRecommendationService.java](../../../../backend/src/main/java/com/bookworm/catalog/engagement/CatalogRecommendationService.java), [CatalogRecommendationRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/engagement/CatalogRecommendationRepository.java), [CatalogueController.java](../../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java), [BookSearchService.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java), [BookSearchRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java), [BookDetailService.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java), [BookDetailRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java), [BookAccessService.java](../../../../backend/src/main/java/com/bookworm/catalog/access/BookAccessService.java), [BookAccessSql.java](../../../../backend/src/main/java/com/bookworm/catalog/access/BookAccessSql.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [EntitlementAccessIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/catalog/EntitlementAccessIntegrationTest.java), [HomeSectionRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/home/HomeSectionRepository.java), [EngagementRecommendationIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/engagement/EngagementRecommendationIntegrationTest.java), [ReviewService.java](../../../../backend/src/main/java/com/bookworm/engagement/review/ReviewService.java), [WishlistService.java](../../../../backend/src/main/java/com/bookworm/engagement/wishlist/WishlistService.java), [WriterFollowService.java](../../../../backend/src/main/java/com/bookworm/engagement/writer/WriterFollowService.java), [V10__personalisation_engagement.sql](../../../../backend/src/main/resources/db/migration/V10__personalisation_engagement.sql), [ModuleBoundaryTest.java](../../../../backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java), [F-008 tasks and verification](../../../../specs/008-personalisation-engagement/tasks.md) |
| F-008 US3 FR-005, FR-006, SC-004: purchase-eligible review submission and public-safe review reads | Purchase-eligible review sequence: `client`, `security`, `controller`, `review-service`, `catalog-api`, `book-access`, `order-api`, `order-repository`, `review-repository`, `postgres`, `m01` to `m40`, `review-outcomes`, `baseline-link`. | [F-008 specification](../../../../specs/008-personalisation-engagement/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [BookReviewController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/BookReviewController.java), [ReviewService.java](../../../../backend/src/main/java/com/bookworm/engagement/review/ReviewService.java), [CatalogVisibilityService.java](../../../../backend/src/main/java/com/bookworm/catalog/engagement/CatalogVisibilityService.java), [BookAccessService.java](../../../../backend/src/main/java/com/bookworm/catalog/access/BookAccessService.java), [OrderEngagementService.java](../../../../backend/src/main/java/com/bookworm/order/engagement/OrderEngagementService.java), [ReviewRepository.java](../../../../backend/src/main/java/com/bookworm/engagement/review/ReviewRepository.java), [V10__personalisation_engagement.sql](../../../../backend/src/main/resources/db/migration/V10__personalisation_engagement.sql), [EngagementReviewIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/engagement/EngagementReviewIntegrationTest.java) |
| F-008 US4 FR-007-FR-009, FR-011, SC-003: member-owned wishlist and followed-writer lists | Member lists sequence: `client`, `security`, `wishlist-controller`, `wishlist-service`, `catalog-api`, `wishlist-repository`, `writer-controller`, `writer-service`, `follow-repository`, `postgres`, `m01` to `m38`, `ownership-note`, `catalogue-note`, `baseline-link`. | [F-008 specification](../../../../specs/008-personalisation-engagement/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [WishlistController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WishlistController.java), [WishlistService.java](../../../../backend/src/main/java/com/bookworm/engagement/wishlist/WishlistService.java), [WishlistRepository.java](../../../../backend/src/main/java/com/bookworm/engagement/wishlist/WishlistRepository.java), [WriterFollowController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WriterFollowController.java), [WriterFollowService.java](../../../../backend/src/main/java/com/bookworm/engagement/writer/WriterFollowService.java), [FollowedWriterRepository.java](../../../../backend/src/main/java/com/bookworm/engagement/writer/FollowedWriterRepository.java), [CatalogEngagementApi.java](../../../../backend/src/main/java/com/bookworm/catalog/engagement/CatalogEngagementApi.java), [V10__personalisation_engagement.sql](../../../../backend/src/main/resources/db/migration/V10__personalisation_engagement.sql), [EngagementWishlistIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/engagement/EngagementWishlistIntegrationTest.java), [EngagementWriterFollowIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/engagement/EngagementWriterFollowIntegrationTest.java) |
| F-008 FR-001–FR-011, SC-001–SC-004: Stage 3 security controls for entitlement-aware reads, public-safe reviews, and member-owned recommendations/lists | Security: `title`, `client`, `backend-boundary`, `security-filter`, `member-access`, `catalogue-access`, `data-boundary`, `database`, `scope-note`, `filter-members`, `filter-catalogue`, `backend-data`. | [F-008 specification](../../../../specs/008-personalisation-engagement/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [RecommendationController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/RecommendationController.java), [BookReviewController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/BookReviewController.java), [WishlistController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WishlistController.java), [WriterFollowController.java](../../../../backend/src/main/java/com/bookworm/engagement/web/WriterFollowController.java), [ReviewService.java](../../../../backend/src/main/java/com/bookworm/engagement/review/ReviewService.java), [BookAccessService.java](../../../../backend/src/main/java/com/bookworm/catalog/access/BookAccessService.java), [V10__personalisation_engagement.sql](../../../../backend/src/main/resources/db/migration/V10__personalisation_engagement.sql), [EntitlementAccessIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/catalog/EntitlementAccessIntegrationTest.java), [EngagementReviewIntegrationTest.java](../../../../backend/src/test/java/com/bookworm/engagement/EngagementReviewIntegrationTest.java) |
| F-006 FR-001–FR-012: payment confirmation/reconciliation interaction | Payment sequence: `client`, `controller`, `application`, `order-api`, `transactions`, `gateway`, `finalization`, `reconciliation`, `m01`–`m20`, `outcome-note`, `baseline-link`. | [PaymentController.java](../../../../backend/src/main/java/com/bookworm/payment/web/PaymentController.java), [PaymentApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentApplicationService.java), [OrderPaymentContextTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderPaymentContextTransactionService.java), [PaymentTransactionService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentTransactionService.java), [MockPaymentGateway.java](../../../../backend/src/main/java/com/bookworm/payment/adapter/mock/MockPaymentGateway.java), [PaymentFinalizationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentFinalizationService.java), [OrderPaymentConfirmationTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderPaymentConfirmationTransactionService.java), [PaymentReconciliationJob.java](../../../../backend/src/main/java/com/bookworm/payment/job/PaymentReconciliationJob.java), [PaymentReconciliationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentReconciliationService.java) |
| F-007 FR-001–FR-012: cancellation/refund and return acceptance/refund interactions | Cancellation sequence: `client`, `cancel-api`, `order`, `shipping`, `catalog`, `cart`, `refund-worker`, `gateway`, `m01`–`m16`, `scope-note`, `baseline-link`. Return sequence: `client`, `return-api`, `admin`, `operations`, `shipping`, `order-db`, `cart`, `refund-worker`, `gateway`, `m01`–`m28`, `scope-note`, `baseline-link`. | [OrderCancellationController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderCancellationController.java), [OrderCancellationService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationService.java), [OrderCancellationTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderCancellationTransactionService.java), [OrderReturnController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderReturnController.java), [OrderReturnService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnService.java), [OrderReturnOperationsService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderReturnOperationsService.java), [FulfillmentService.java](../../../../backend/src/main/java/com/bookworm/shipping/api/FulfillmentService.java), [ShippingFulfillmentService.java](../../../../backend/src/main/java/com/bookworm/shipping/service/ShippingFulfillmentService.java), [PaymentOrderRefundJob.java](../../../../backend/src/main/java/com/bookworm/payment/job/PaymentOrderRefundJob.java), [PaymentOrderRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentOrderRefundApplicationService.java), [RefundWorkTransactionService.java](../../../../backend/src/main/java/com/bookworm/order/service/RefundWorkTransactionService.java), [PaymentRefundApplicationService.java](../../../../backend/src/main/java/com/bookworm/payment/service/PaymentRefundApplicationService.java) |
| F-002 FR-001-FR-006, FR-010-FR-012: sign-in and authenticated profile read | Member sequence: `browser`, `security`, `auth-controller`, `auth-manager`, `user-details`, `account-repository`, `postgres`, `context-repository`, `member-controller`, `profile-service`, `m01`-`m27`. | [AuthenticationController.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java), [MemberController.java](../../../../backend/src/main/java/com/bookworm/member/web/MemberController.java), [MemberProfileService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberProfileService.java), [MemberAccountUserDetailsService.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberAccountUserDetailsService.java), [MemberAccountRepository.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberAccountRepository.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [AuthenticationRateLimitFilter.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java) |
| F-003 US2, FR-003, FR-004, FR-011, FR-013, SC-002: search and refine the catalogue | Catalogue search sequence: public entry `m01`-`m03`; rejected range `invalid-range`, `m04`-`m05`; filtered page and count `m06`-`m10`; batched authors `page-has-rows`, `m11`-`m12`; public response `m13`-`m15`, `page-note`. | [US2 and edge cases](../../../../specs/003-catalogue-discovery/spec.md), [public route](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [controller](../../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java), [validation and response mapping](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java), [SQL ordering and author lookup](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java), [MVC validation handler](../../../../backend/src/main/java/com/bookworm/platform/error/ApiExceptionHandler.java), [BookPage contract](../../../../api/openapi.yaml), [seeded search, no-match and invalid-range assertions](../../../../backend/src/test/java/com/bookworm/catalog/CatalogueSearchIntegrationTest.java) |
| F-001 FR-011-FR-013, FR-015-FR-016; F-002 FR-003-FR-006, FR-010-FR-012; F-003 FR-011; F-005 FR-001, FR-004-FR-007: security boundaries, sessions, public catalogue reads, authenticated checkout, owner-scoped orders, CSRF and safe errors | Security: `client`, `backend-boundary`, `security-filter`, `authentication`, `member-access`, `catalogue-access`, `order-access`, `server-session`, `problem-response`, `data-boundary`, `database`, `api-exchange`, `filter-auth`, `filter-members`, `filter-catalogue`, `filter-orders`, `auth-session`, `backend-data`. | [OpenAPI contract](../../../../api/openapi.yaml), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [CorsConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/CorsConfig.java), [AppProperties.java](../../../../backend/src/main/java/com/bookworm/platform/config/AppProperties.java), [application.yml](../../../../backend/src/main/resources/application.yml), [application-local.yml](../../../../backend/src/main/resources/application-local.yml), [AuthenticationController.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationController.java), [AuthenticationRateLimitFilter.java](../../../../backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java), [MemberPasswordConfiguration.java](../../../../backend/src/main/java/com/bookworm/member/account/MemberPasswordConfiguration.java), [MemberAuthorizationConfiguration.java](../../../../backend/src/main/java/com/bookworm/member/security/MemberAuthorizationConfiguration.java), [MemberAddressService.java](../../../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java), [OrderController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderController.java), [OrderQueryService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderQueryService.java), [OrderHistorySecurityTest.java](../../../../backend/src/test/java/com/bookworm/order/OrderHistorySecurityTest.java), [ProblemWriter.java](../../../../backend/src/main/java/com/bookworm/platform/error/ProblemWriter.java), [F-001 specification](../../../../specs/001-platform-foundation/spec.md), [F-002 specification](../../../../specs/002-member-access/spec.md), [F-003 specification](../../../../specs/003-catalogue-discovery/spec.md), [F-005 specification](../../../../specs/005-orders/spec.md), [CatalogueController.java](../../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java) |
| F-001 + F-002 + F-003 + F-004 + F-005 implemented-scope summary | Architecture-on-a-page: `visitor`, `backend`, `security-controls`, `api-surface`, `member-domain`, `catalogue-domain`, `cart-domain`, `order-domain`, `platform-foundation`, `data-boundary`, `persistence`, `detail-note`, `scope-note`, `api-request`, `filter-api`, `api-member`, `api-catalogue`, `api-cart`, `api-order`, `member-persistence`, `catalogue-persistence`, `cart-persistence`, `order-persistence`, `platform-persistence`. | [F-001 specification](../../../../specs/001-platform-foundation/spec.md), [F-002 specification](../../../../specs/002-member-access/spec.md), [F-003 specification](../../../../specs/003-catalogue-discovery/spec.md), [F-004 specification](../../../../specs/004-cart-pricing/spec.md), [F-005 specification](../../../../specs/005-orders/spec.md), [OpenAPI contract](../../../../api/openapi.yaml), [BookWormApplication.java](../../../../backend/src/main/java/com/bookworm/BookWormApplication.java), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [OrderController.java](../../../../backend/src/main/java/com/bookworm/order/web/OrderController.java), [OrderExpiryJob.java](../../../../backend/src/main/java/com/bookworm/order/job/OrderExpiryJob.java), [CartController.java](../../../../backend/src/main/java/com/bookworm/cart/web/CartController.java), [MemberAddressService.java](../../../../backend/src/main/java/com/bookworm/member/address/MemberAddressService.java), [security viewpoint](./security-viewpoint.drawio) |
| F-001 FR-001, FR-002, FR-005; F-002 FR-013: independently run backend and database dependency | Deployment units: `backend-unit`, `database-unit`, `runtime-configuration`, `test-runtime-note`, `placement-note`, `unit-database`, `configuration-backend`. | [backend/pom.xml](../../../../backend/pom.xml), [application.yml](../../../../backend/src/main/resources/application.yml), [runbook](../../../runbook.md), [README](../../../../README.md), [F-001 quickstart](../../../../specs/001-platform-foundation/quickstart.md), [F-002 specification](../../../../specs/002-member-access/spec.md) |
| F-001 FR-001-FR-002: documented local startup and externally supplied runtime settings | Local development location: `local-workstation`, `local-client`, `local-backend`, `local-database-location`, `local-database`, `local-config`, `local-http`, `local-jdbc`, `local-runtime-config`. | [F-001 specification](../../../../specs/001-platform-foundation/spec.md), [runbook](../../../runbook.md), [F-001 quickstart](../../../../specs/001-platform-foundation/quickstart.md), [application.yml](../../../../backend/src/main/resources/application.yml), [local profile configuration](../../../../backend/src/main/resources/application-local.yml), [local configuration example](../../../../backend/config/application-local.example.yml). The runbook's `localhost:5432` is an example endpoint, not evidence of an active local listener; physical placement and hosting method are unresolved. |

The overview's solid arrows show request/persistence relationships, not a
complete request sequence. Stage 2 traces two distinct calls: the F-002
member sequence follows sign-in and a subsequent authenticated profile read;
the F-003 catalogue search needs no sign-in. A reversed price range goes to
the MVC validation handler before the search repository is called. A valid
request reads the page, counts all matches, then fetches authors only if the
requested page contains rows. the F-004 Stage 1 update was accepted on
2026-12-05. The Stage 2 logical-components and member sign-in/profile sequence
updates were accepted on 2026-12-05. The Stage 3 security viewpoint and
architecture-on-a-page updates were authored under the user's approved Stage 3 scope and accepted by
the user on 2026-12-05. The catalogue-search sequence and deployment/location
views are unchanged because their scope is not affected.
Dashed schema-control arrows apply at startup, not on each request.

## Update and approval history

| Date | Change and implementation evidence | Authoring approval | Resulting view acceptance |
|---|---|---|---|
| 2026-12-03 | Initial F-002-only Stage 1 drafts; retained history in the [feature index](../../f-002-member-access/current/index.md). | User approved the three F-002 Stage 1 views. | Not accepted before consolidation. |
| 2026-12-03 | Moved the three drafts here and expanded them to F-001 + F-002; stable cell IDs retained where meanings remain unchanged. F-001 implementation evidence is in [its tasks](../../../../specs/001-platform-foundation/tasks.md); F-002 implementation and convergence evidence is in [its tasks](../../../../specs/002-member-access/tasks.md). The pre-change backend `verify` run passed 320 tests at 15:57:41 +05:30. | User selected `shared-baseline-and-workflow`, authorizing consolidation, shared Stage 1 authoring, and portable prompt/workflow changes. | All three expanded views await acceptance. No Stage 2/3 authoring or final feature acceptance is implied. |
| 2026-12-03 | All three views rendered locally; the overview's crowded HTTP edge label was shortened and rerendered. Structural XML, cell mapping and local-link checks passed. Interactive editing was not verified. | User explicitly accepted all three Stage 1 views as the current baseline after reviewing the validation limitation. | Accepted by user; interactive-edit verification remains unperformed. |
| 2026-12-03 | Added a logical component view for the implemented platform/member layers and a sign-in/profile sequence. Rebuilt the component layout after its first render exposed overlapping connectors; replaced invisible sequence lifelines with visible editable bars. Both are linked to source code and requirement IDs. XML/reference/geometry and cell-mapping checks passed; both rendered locally and were visually reviewed. | User explicitly authorized both Stage 2 views (`both-stage2`). | User accepted both Stage 2 views after reviewing the validation evidence and interactive-edit limitation. No Stage 3 work was authorized. |
| 2026-12-03 | Added a source-backed security viewpoint for browser/API, backend, and persistence trust boundaries, using the OpenAPI contract and implemented controls. XML structure/reference/geometry checks passed; the diagram rendered locally and was visually reviewed. | User approved the security viewpoint scope after reviewing the proposal and unresolved limits. | User accepted the security viewpoint after reviewing validation evidence and open limits. No deployment topology or other Stage 3 view is implied. |
| 2026-12-03 | Added a README-oriented architecture-on-a-page summary from the accepted Stage 1/2 views and security viewpoint; generated a local PNG preview from its editable Draw.io source. | User directed the next step and tagged the README as context. | User accepted the summary after reviewing the diagram, README update, and validation evidence. No deployment model or additional system capability is implied. |
| 2026-12-03 | Added an abstract deployment-units view mapping the Spring Boot backend process to its separately configured PostgreSQL service. The runbook's disposable Testcontainers database is labeled test-only. Host, provider, container image, orchestrator, location and production topology are intentionally omitted because no such deployment decision is approved or evidenced. | User directed proceeding to the next remaining Stage 3 candidate; scope was bounded to deployment units without placement. | User accepted the view after reviewing its scope, validation, and deployment limitations. No location, LOM or POM view is implied. |
| 2026-12-03 | Added a local-development Location view for the documented developer workflow. It shows the local backend and caller, local profile/configuration, and a configurable PostgreSQL endpoint in a separate placement-unresolved frame. The sample `localhost:5432` is explicitly marked as unobserved on the host; no database hosting method or production location is inferred. Testcontainers remains test-only and is excluded from the runtime view. | User approved a local-development-only Location view and clarified that the documented endpoint may be shown only as an unobserved example. | Accepted by user on 2026-12-03 after reviewing scope, validation, and unresolved database placement. |
| 2026-12-04 | Updated the three shared Stage 1 views to include the converged F-003 catalogue API and data boundary; preserved existing F-001/F-002 responsibilities and added the F-003 requirement-to-cell mapping. The overview connector was routed clear of local API documentation after rendering exposed a collision. Implementation evidence is in [F-003 tasks](../../../../specs/003-catalogue-discovery/tasks.md). All three views passed XML/reference/geometry checks, rendered locally, and were visually reviewed without clipping or overlap. | User authorized Stage 1 updates only after the read-only F-003 convergence and impact assessment. | User accepted all three revised Stage 1 views on 2026-12-04. No Stage 2/3 authoring was authorized. |
| 2026-12-04 | Updated the accepted logical-components view with F-003 catalogue adapters, read services, persistence, and PostgreSQL relationships; retained existing F-001/F-002 responsibilities and stable cell IDs. Sources include the [F-003 plan](../../../../specs/003-catalogue-discovery/plan.md), [CatalogueController.java](../../../../backend/src/main/java/com/bookworm/catalog/web/CatalogueController.java), [BookSearchService.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchService.java), and [BookSearchRepository.java](../../../../backend/src/main/java/com/bookworm/catalog/book/BookSearchRepository.java). XML/reference/geometry checks passed; the diagram rendered locally and was visually reviewed. | User approved `logical-components-only` after the F-003 impact assessment. | User accepted the revised Stage 2 logical-components view on 2026-12-04. The F-002 sequence and all Stage 3 views were left unchanged. |
| 2026-12-04 | Updated the Stage 3 security viewpoint with anonymous, read-only catalogue GET access and catalogue persistence; updated the architecture-on-a-page to include F-003 and remove the stale “catalog not implemented” statement. Regenerated its linked PNG preview. | User approved both Stage 3 view updates after the Stage 2 acceptance. | User accepted both revised Stage 3 views on 2026-12-04. Deployment units and local-development Location were not changed. |
| 2026-12-04 | Added the F-003 catalogue-search sequence beside the member sequence. Its messages follow the implemented search path and distinguish an empty page from a validation error. | User selected “Approve this sequence” for this Stage 2 view and its index entry only. | User selected “Accept this sequence” after reviewing the render, validation evidence, and interactive-edit limitation. The nine existing diagrams and their acceptances are unchanged. |
| 2026-12-05 | Updated the three shared Stage 1 views with F-004 cart API/data scope, basket and member benefit-preview use cases, Cart responsibilities, Catalog offer reads, sign-in transfer, and PostgreSQL persistence. Existing accepted F-001–F-003 content and stable IDs were retained. At update time, T033/T034 database-backed verification was blocked by the unavailable container runtime; T039 subsequently passed the focused F-004 PostgreSQL selector, while T040 remains pending. | User approved Stage 1 authoring after reviewing the impact inventory, evidence, validation caveat, and exact scope. | User accepted the Stage 1 updates after reviewing structural/link/render results and the integration-test caveat. No Stage 2/3 authoring was authorized. |
| 2026-12-05 | Updated the Stage 2 logical-components view with Cart HTTP adapters, application services, guest-session/member-cart persistence, Catalog-owned offer reads, and the sign-in transfer dependency. Extended the member sign-in/profile sequence to show session protection, transactional guest-cart transfer, post-commit guest-session clearing, then SecurityContext persistence and profile response. Authentication failure remains outside the transfer path. At update time, T033/T034 database-backed verification was blocked; T039 subsequently passed the focused F-004 PostgreSQL selector, while T040 remains pending. | User approved only the Stage 2 logical-components and member sign-in/profile sequence updates after reviewing their scope. No Stage 3 authoring was authorized. | User accepted both Stage 2 F-004 updates on 2026-12-05 after reviewing the render, structural checks, and known limitations. The Stage 3 security viewpoint and architecture-on-a-page remain unchanged. |
| 2026-12-05 | Updated the Stage 3 security viewpoint for session-bound guest baskets, authenticated coupon/points previews, CSRF-protected mutations, rate-limited invalid coupon attempts, persisted cart/benefit data, and explicit non-redemption/non-reservation limits. Updated the architecture-on-a-page to summarize Cart & Pricing responsibilities, API/persistence connections, and the current implementation boundary; regenerated its PNG preview after discovering the previous preview was stale. Security view passed XML structural/reference/geometry checks and was rerendered after its final wording edit; both revised views were rendered and visually reviewed. No application tests or interactive-edit checks were run for these diagram-only changes. T039 subsequently passed the focused F-004 PostgreSQL selector; T040 full regression remains pending. | User approved authoring exactly these two Stage 3 views after reviewing the impact assessment. No new views or deployment/location diagrams were authorized. | User accepted both F-004 Stage 3 updates on 2026-12-05. Existing F-001–F-003 acceptance remains recorded; no production topology or successful full-regression result is implied. |
| 2026-12-05 | Updated the shared Stage 1 system context, use cases, and architecture overview with verified F-005 order APIs, member checkout/history/Buy Again goals, order responsibilities, persistence, Cart/Catalog/Member dependencies, pending-payment expiry, and the internal-only payment-confirmation boundary. Added F-005 requirement-to-cell/source mapping. | User explicitly approved Stage 1 only: these three shared views and their F-005 index entries. No Stage 2/3 or feature-specific sequence authoring was authorized. | User accepted all three F-005 Stage 1 views after reviewing the render and validation evidence. Stage 2 logical components and Stage 3 security/architecture-on-a-page remain unchanged. |
| 2026-12-05 | Updated the accepted logical-components view with F-005 Orders HTTP adapters, application services, persistence, authenticated route filtering, and named dependencies on Cart, Catalogue, and Member; retained existing components and stable IDs. The order-expiry job remains inside the single backend deployable, and order data uses the existing PostgreSQL database. | User explicitly approved Stage 2 logical-components only, plus its F-005 index mapping. No sequence or Stage 3 authoring was authorized. | User accepted the F-005 logical-components update after reviewing its render and validation evidence. The two existing sequences and all Stage 3 views remain unchanged. |
| 2026-12-05 | Updated only the Stage 3 security viewpoint and architecture-on-a-page for F-005: authenticated checkout, owner-scoped order history, CSRF-protected mutations, order snapshots in the existing PostgreSQL boundary, pending-payment expiry, and explicit absence of public payment confirmation or payment collection. Sources include the [F-005 specification](../../../../specs/005-orders/spec.md), [SecurityConfig.java](../../../../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java), [OrderQueryService.java](../../../../backend/src/main/java/com/bookworm/order/service/OrderQueryService.java), and [OrderHistorySecurityTest.java](../../../../backend/src/test/java/com/bookworm/order/OrderHistorySecurityTest.java). | User explicitly approved only these two Stage 3 views and their index updates. No PNG/README preview, sequence, deployment/location, LOM, or POM changes were authorized. | User accepted both F-005 Stage 3 updates after reviewing validation evidence. Earlier F-001–F-004 acceptance remains recorded. |
| 2026-12-05 | Regenerated the architecture-on-a-page PNG preview from its accepted F-005 Draw.io source using Draw.io 29.7.8 and updated the README's architecture summary; the embedded image path is unchanged. | User approved refreshing the F-005 PNG preview and README embed/summary after accepting the Stage 3 views. | The accepted Stage 3 view remains accepted; this presentation refresh does not change diagram scope. |
| 2026-12-06 | Updated the three shared Stage 1 views with implemented F-006 mock payments/refunds and F-007 cancellation, returns, and manual shipping operations. Preserved existing cell IDs, added source-backed use cases and Payment/Shipping responsibilities, and mapped the new requirement scope. Verification evidence: F-006 full clean verification passed 547 tests; F-007 clean verification passed 564 tests before T034–T037, and the later focused selector passed 13 tests. | User explicitly approved Stage 1 only: system context, use cases, architecture overview, and corresponding index entries. The user accepted all three updated views on 2026-12-06. No Stage 2/3 or deployment/README-preview changes were authorized. | The three updated Stage 1 views are accepted through F-007. Stage 2/3 views remain unchanged and accepted only through F-005. |
| 2026-12-06 | Updated only the Stage 2 logical-components view for F-006/F-007. Added Payment and Shipping responsibilities, persistence, and their named one-way dependencies; extended Order adapters, services, persistence, and the shared PostgreSQL data scope. Existing cell IDs were preserved. | User authorized the existing logical-components view and its index mapping/evidence only after reviewing the Stage 2 inventory. No sequence, Stage 3, deployment/location, README-preview, or code changes were authorized. | The user accepted the updated logical-components view on 2026-12-06 after reviewing the render and validation. Stage 2 sequences and Stage 3 views remain unchanged at their prior accepted scopes. |
| 2026-12-06 | Added three feature-specific Stage 2 sequences: F-006 payment confirmation/reconciliation, F-007 cancellation/refund, and F-007 return acceptance/refund. Each diagram links back to the shared current-state baseline. | User approved these three core scenarios and their shared-index entries only. No shipping quote/outbound-progress sequence, Stage 3, deployment/location, README-preview, or code changes were authorized. | XML structure, cell references, geometry, local links, and image-free checks passed; all three views rendered and were visually reviewed. Interactive editability remains unverified. The user accepted all three sequence views on 2026-12-06. Existing accepted views remain unchanged. |
| 2026-12-06 | Updated only the Stage 3 security viewpoint for F-006/F-007: authenticated owner-scoped member transactions, transient mock-only payment token flow, ADMIN-only manual shipment/return operations, and persisted non-sensitive payment/order/shipping records. Added the security cells and source evidence to the F-006/F-007 mappings. | User approved the security viewpoint and its index mapping/evidence/history only after reviewing the impact inventory. The architecture-on-a-page, PNG preview, README, other Stage 3 views, and code were excluded. | XML, references, geometry, local links, and no-image checks passed; the diagram rendered and was visually reviewed. Interactive editability remains unverified. The user accepted the revised security viewpoint on 2026-12-06. |
| 2026-12-06 | Updated the architecture-on-a-page through F-007 with separate Payment and Shipping responsibilities, current security/API scope, shared PostgreSQL records, and explicit mock-only/no-carrier limits. Reflowed the domain cards within the existing single Spring Boot deployable, regenerated its checked-in PNG, and refreshed the README summary. | User directed the next architecture step after accepting the F-006/F-007 security viewpoint; scope was limited to the architecture-on-a-page, preview, README summary, and shared-index mapping/evidence. | XML, IDs/references/geometry, mapped cells and local links passed; the source rendered with Draw.io 29.7.8 and was visually reviewed. Interactive editability remains unverified. The user accepted the revised view on 2026-12-06. |
| 2026-12-07 | Recorded F-008 in the three shared Stage 1 views: member-specific recommendations, entitlement-aware catalogue reads using preconfigured grants, purchase-eligible reviews, private wishlists/follows, and the preserved F-003 curated section. The F-008 full backend verification passed 589 tests; the focused and regression selectors passed 37 and 43 tests. | User's earlier approval was limited to the three Stage 1 diagrams. On 2026-12-07, the user explicitly accepted those views and authorized this index update. | XML, unique IDs, references, required geometry, and vertex bounds passed for system context (12 cells), use cases (64), and architecture overview (53). A follow-up render with Draw.io 29.7.8 was visually reviewed: the views are legible without clipping, though the use-case actor links and architecture-overview connectors are dense. Stage 2/3 views remain unchanged and accepted only through their prior scopes. |
| 2026-12-07 | Updated only the shared Stage 2 logical-components view for implemented F-008: Engagement adapters, closed-module services, persistence, security routing, shared PostgreSQL storage, and named `catalog::engagement` / `order::engagement` API dependencies. | User explicitly approved only the logical-components view and its index mapping/evidence; Stage 2 sequences and all Stage 3 views were excluded. | XML structure, unique IDs, references, geometry, page bounds, and absence of embedded/external image assets passed. All mapped component cells resolve. The view rendered with Draw.io 29.7.8 and was visually reviewed; the new Engagement components and API labels are legible without clipping. Some shared connectors remain dense. Interactive editing remains unverified. The user accepted the view on 2026-12-07. |
| 2026-12-07 | Added only the F-008 US1 member-recommendations Stage 2 sequence under the feature-specific architecture location. It shows the authenticated member request, member-scoped qualifying order lookup, named Catalog recommendation/read boundary, access-filtered candidate summaries, deterministic ranking, and curated fallback. | User selected the recommendations scenario and authorized this sequence plus its shared-index mapping only. Other F-008 sequences and all Stage 3 views remain outside scope. | XML structure, unique IDs, references, geometry, page bounds, and no-image checks passed. The diagram rendered with Draw.io 29.7.8 and was visually reviewed; labels, alternatives, and return paths are legible without clipping. Interactive editing remains unverified. The user accepted the sequence on 2026-12-07. |
| 2026-12-07 | Added only the F-008 US2 entitlement-aware catalogue Stage 2 sequence under the feature-specific architecture location. It traces optional-session search and detail requests through Catalog's shared visibility predicate, including filtered search results and concealed restricted details. | User approved this sequence and its shared-index mapping only. Other F-008 sequences and all Stage 3 views remain outside scope. | XML structure, unique IDs, references, geometry, page bounds, and no-image checks passed. The view rendered with Draw.io 29.7.8 and was visually reviewed; the search policy, visible-detail and 404 alternatives are legible without clipping. Interactive editing remains unverified. The user accepted the sequence on 2026-12-07. |
| 2026-12-07 | Added only the F-008 US3 purchase-eligible review Stage 2 sequence under the feature-specific architecture location. It traces CSRF-protected review submission, Catalog visibility and Order purchase-eligibility checks, duplicate prevention, persistence, and the public-safe review page and aggregate. | User approved this sequence and its shared-index mapping only. Other F-008 sequences and all Stage 3 views remain outside scope. | XML structure, unique IDs, references, geometry, nested/page bounds, no-image checks, and mapped cells passed. The sequence rendered with Draw.io 29.7.8 and was visually reviewed. Interactive editing remains unverified. The user accepted the sequence on 2026-12-07. |
| 2026-12-07 | Added only the F-008 US4 member-lists Stage 2 sequence under the feature-specific architecture location. It traces member-scoped wishlist and followed-writer mutations and paginated reads, Catalog validation/enrichment, idempotent persistence, and omission of inaccessible or removed entries. | User explicitly approved this sequence and its shared-index mapping/evidence only. All other views, Stage 3, application code, and tests were excluded. | XML structure, unique IDs, references, geometry, nested/page bounds, no-image checks, and mapped cells passed. The sequence rendered with Draw.io 29.7.8 and was visually reviewed; all flows and notes are legible without clipping. Interactive editing remains unverified. The user accepted the sequence on 2026-12-07. |
| 2026-12-07 | Updated only the Stage 3 security viewpoint for F-008: public catalogue/review GETs, Catalog active-grant visibility and shared 404 concealment, public review responses without member identifiers, authenticated CSRF-protected Engagement writes, MemberPrincipal-derived ownership, and persisted grant/review/list data with no recommendation rows. | User approved only the security viewpoint and its shared-index mapping/evidence/history after reviewing the Stage 3 impact assessment. Architecture-on-a-page, README/PNG preview, other Stage 3 views, deployment/location work, application code, and tests were excluded. | XML structure, unique IDs, references, geometry, nested/page bounds, no-image checks, mapped cells, and local links passed. The view rendered with Draw.io 29.7.8 and was visually reviewed without clipping or new connector collisions. Interactive editing remains unverified. The user accepted the updated view on 2026-12-07. |
| 2026-12-08 | Updated the Stage 3 architecture-on-a-page for F-001 through F-008: public catalogue/review reads, authenticated CSRF-protected Engagement routes, MemberPrincipal-derived Engagement ownership, entitlement-aware Catalogue reads using preconfigured grants, a new Engagement domain with API and PostgreSQL relationships, and persisted grant/review/list data with no recommendation rows. Regenerated the README PNG preview and updated the README architecture summary. | User approved `diagram_png_readme`: this diagram, its regenerated PNG preview, the README architecture summary, and shared-index evidence/history only. Other views, deployment/location work, F-009 specification, application code, and tests were excluded. | XML structure, unique IDs, references, geometry, nested/page bounds, style syntax, no-image checks, mapped cells, and local links passed. The view rendered with Draw.io 29.7.8 and was visually reviewed; the initial render's API-edge offsets and mid-ID title wraps were corrected before the checked-in PNG was regenerated. Interactive editing remains unverified. The user accepted the view on 2026-12-08 and separately approved updating the README introduction to F-001 through F-008. |
| 2026-12-09 | Updated only the Stage 1 System Context and Architecture Overview for implemented F-009 US1. Preserved existing F-001–F-008 responsibilities and cell IDs, added the separate browser storefront and its evidenced interactions, left Use Cases unchanged, and updated the shared index and source mapping. | User approved only these two Stage 1 views and corresponding F-009 US1 index evidence. Use Cases, Stage 2/3, deployment/location views, README/PNG, and application code were excluded. | XML parsing, unique IDs, references, vertex geometry/bounds, no image styles, and all 313 local index links passed. Both views rendered with Draw.io 29.7.8 CLI and were visually reviewed; the new nodes and links are legible, with existing overview connectors remaining dense. Desktop-editor inspection was inconclusive because the opened canvas remained blank; interactive editability is unverified. No application tests were rerun for this diagram/documentation-only update. Both changed views await user acceptance. |
| 2026-12-09 | Reconciled only the Stage 1 System Context and Architecture Overview from F-009 US1 to implemented US1-US5. The context now covers visitor/member storefront use; the overview records the implemented discovery, account/session, basket/address, checkout/mock-payment, order-history and Buy Again journeys. The unchanged Use Cases view maps these stories to its existing goal cells. Updated the shared scope summary, registry, verification evidence and feature-to-view mapping. | User approved Stage 1 reconciliation to full F-009 US1-US5, limited to System Context, Architecture Overview and related index evidence. Use Cases, Stage 2/3, deployment/location, README/PNG, code and tests were excluded. | XML parsing, unique IDs, parent/source/target references, geometry, page bounds, no-image styles and mapped cells passed: System Context (16 cells), Architecture Overview (55 cells). All 325 local index links resolve. Both views rendered with the local Draw.io CLI and were visually reviewed. The context persistence-edge label was shortened after the first render exposed overlap; the overview scope note was moved below the backend boundary to avoid connector collisions. The final render is legible; overview connectors remain dense. Interactive editability remains unverified. No application tests were rerun for this documentation-only update. The user accepted both views on 2026-12-09. |
| 2026-12-09 | Extended only the shared Stage 2 Logical Components view for implemented F-009 US1-US5. Added a distinct browser SPA boundary with App shell/React Router, lazy feature modules, session/query state, OpenAPI-typed HTTP client and minimal member-scoped retry recovery; connected it to existing backend security while retaining backend modules and PostgreSQL responsibilities. Reflowed the backend and its absolute connector routes. Updated F-009 mapping/evidence. | User approved only Logical Components and directly related index records after reviewing the Stage 2 inventory. Other Stage 2 sequences, Stage 3, deployment/location, README/PNG, application code, and tests were excluded. | XML and structural checks passed: 73 cells (31 vertices, 40 edges), unique IDs, parent/source/target references, required geometry, nested/page bounds, routed waypoints, and no embedded/external image styles. All mapped cells exist and all 328 local index links resolve. The view rendered with the local Draw.io CLI and was visually reviewed in a scaled full-page render; the frontend modules and API path are legible, with dense backend connectors retained. Interactive editing remains unverified. No application tests or build were rerun. The user accepted the view on 2026-12-09. |
| 2026-12-09 | Added only the feature-specific Stage 2 F-009 US4 checkout/payment recovery sequence and its shared-index mapping. It shows current-review acceptance, placement idempotency, pending order creation, owner-scoped order refresh, positive and zero-payable payment branches, and same-key recovery after an interrupted response; the existing F-006 backend-focused sequence remains unchanged. | User approved this named F-009 US4 sequence and its shared-index records only. Other sequences, Stage 3, deployment/location, README/PNG, application changes, and tests were excluded. | XML structure, unique IDs, references, required geometry, page bounds, message IDs, and no-image checks passed: 82 cells (24 vertices, 56 edges). The sequence rendered locally and was visually reviewed; all flow sections and notes are visible. All 15 mapped component/note IDs and 56 message cells resolve. All 349 index links, the diagram backlink, and `git diff --check` passed. Interactive editing remains unverified; no application tests or build were rerun. The user accepted the sequence on 2026-12-09. |
| 2026-12-09 | Added only the feature-specific Stage 2 F-009 US5 Buy Again recovery sequence and its shared-index mapping. It shows member-scoped saved intent, owner-confirmed source order checks, current-term offer/stock reads, atomic all-or-nothing cart merge, safe unavailable-line feedback, and same-key recovery after an interrupted response; no order/payment is created and no address/benefits are copied. | User approved this named F-009 US5 sequence and its shared-index records only. Other sequences, Stage 3, deployment/location, README/PNG, application changes, and tests were excluded. | XML/reference/geometry, mapped-cell, no-image, render and index-link checks are recorded in Validation and limitations below. Interactive editing remains unverified; no application tests or build were run for this diagram-only change. The user accepted the sequence on 2026-12-09. |
| 2026-12-09 | Updated only the shared Stage 3 Security viewpoint for implemented F-009 US1-US5. Added a browser trust boundary, credentialed session/CSRF exchange, session/private-cache lifecycle, minimal member-scoped recovery storage, owner-enforced Buy Again, and persisted idempotency records. | User approved this F-009 US1-US5 Security viewpoint update and its related index records only. Architecture-on-a-page, deployment/location, README/PNG, application code, and tests were excluded. | XML structure, unique IDs, parent/source/target references, geometry, nested/page bounds and no-image checks passed: 30 cells (18 vertices, 10 edges). The view rendered locally and was visually reviewed; browser storage, session cleanup, API controls and existing backend boundaries are visible. All 12 mapped cells and 372 index links resolve; `git diff --check` passed. Interactive editing remains unverified. No application tests or build were rerun. The user accepted the update on 2026-12-09. |
| 2026-12-09 | Updated the shared Stage 3 architecture-on-a-page for F-009 US1-US5. Added the separate React/TypeScript/Vite browser storefront outside the existing single Spring Boot backend, linked visitor interactions to the storefront and its HTTP/JSON API path, and summarized browser-session/CSRF/CORS controls. Updated the scope note to preserve mock-payment, deferred-screen, and unresolved-production-topology limits. Regenerated the PNG preview and refreshed the README status and architecture summary. | User approved the F-009 architecture-on-a-page and its directly linked PNG, README, and shared-index update. | XML and structural checks passed: 35 cells (18 vertices, 15 edges), including unique IDs, references, geometry, bounds, no-image checks, and all 10 mapped cells. All 381 index links and 16 README links resolve. The view rendered with Draw.io 29.7.8 and was visually reviewed; the checked-in PNG is byte-identical to the reviewed render. `git diff --check` passed. Interactive editing remains unverified. No application tests or build were run for this documentation-only update. The user accepted the revised view on 2026-12-09. |
| 2026-12-11 | Reconciled only System Context and Architecture Overview with the converged F-009 customer lifecycle UI follow-up in [specs/011](../../../../specs/011-customer-order-lifecycle-ui/tasks.md). Added cancellation, physical returns, separate shipment/refund progress, explicit refresh, existing F-007 API reuse, and server-authoritative eligibility/financial outcomes. Removed the obsolete lifecycle-UI deferral; preserved backend boundaries, cell IDs, connections, mock payments, manual trusted operations, deferred engagement UI, and unresolved production placement. | User selected **"Approve Stage 1 diagram reconciliation"**, authorizing these two views and related index records only. Use Cases, Stage 2/3, new sequences, deployment/location, README/checked-in PNGs, application code, and publication were excluded. | **Both revised views await acceptance.** Structural and local-render checks passed; changed labels were visually reviewed. Inherited layout issues and the different interactive-check results for each view are recorded below. No application tests or build were rerun for this diagram-only stage. |
| 2026-12-11 | Recorded acceptance after presenting the two revised Stage 1 artifacts, local PNG previews, structural/link/render results, saved System Context edit/movement evidence, and the inherited layout and Overview interactive-check limitations. | User selected **"Accept these two Stage 1 views with the noted limitations"**. This authorizes recording acceptance only; no later-stage work or layout expansion was approved. | System Context and Architecture Overview are accepted for the customer lifecycle UI follow-up with the stated limitations. All other views retain their previously recorded scope and acceptance. |
| 2026-12-11 | Reconciled only the shared Stage 2 Logical Components view for the implemented customer lifecycle UI. Updated the storefront feature, state, and API responsibilities plus scope note; preserved existing F-009 storefront edits, stable cell IDs, and all existing frontend/security/order relationships. | User approved only the Logical Components diagram and directly related index records after reviewing the bounded authoring scope. No other sequence, Security viewpoint, deployment/location, README/PNG, application, or publication changes were authorized. | The revised view was accepted by the user on 2026-12-11. Structural, index-link, render, and visual-review results and inherited limitations are recorded below. No application tests or build were rerun for this diagram-only stage. |
| 2026-12-11 | Updated only the shared Stage 3 Security viewpoint for the implemented customer lifecycle UI. Extended browser recovery metadata and scope notes; preserved the existing browser/backend trust boundary, security controls, stable IDs, and relationships. | User approved only the Security viewpoint and directly related index records. Architecture-on-a-page, sequences, deployment/location, README/PNG, application code, and publication were excluded. | The user accepted the revised view on 2026-12-11 with the recorded limitations. Structural, link, render, and visual-review results and editor limitations are recorded below. No application tests or build were rerun for this diagram-only stage. |
| 2026-12-11 | Updated only the shared Stage 3 Architecture-on-a-page for the converged F-009 customer lifecycle UI follow-up. Expanded the storefront and scope notes with owner-only cancellation/physical-return requests, separate shipment/refund progress, reuse of existing F-007 APIs, and server-authoritative eligibility/financial outcomes; preserved backend/API/security/domain/persistence and production-topology boundaries. Regenerated the checked-in PNG and refreshed the README architecture summary. | User approved **"Approve the bounded Architecture-on-a-page update"**, authorizing these four assets and no other diagram or code changes. | Structural, link, diff, and render/visual-review results are recorded below; the user accepted the AOP on 2026-12-11. Direct editing in the desktop editor remains unverified. No application tests or build were run. |
| 2026-12-11 | Recorded acceptance of the customer lifecycle UI follow-up Architecture-on-a-page update. | User accepted the reviewed AOP update. This authorizes recording acceptance only; it does not authorize further diagram changes or publication. | The AOP is accepted with the limitations recorded below. Direct editing and saving in the desktop editor were not tested. |

For each future converged feature or verified repair, assess the effect on
these shared views first. A read-only assessment never changes this index.
After separate approval, update only affected diagrams and mappings, retain
unrelated elements and prior evidence, record the actual changes and checks,
and mark changed views as awaiting acceptance again. An accepted feature
specification alone is not evidence that a capability belongs in current state.

| 2026-12-11 | Reconciled only System Context and Architecture Overview for the converged F-012 member recommendations UI. Added the existing member recommendation route/API scope and corrected the outdated engagement-UI deferral; retained the existing visitor, backend, and persistence boundaries and stable cell/relationship IDs. | User approved these two Stage 1 views and related index records only. Use Cases, Stage 2/3, feature-specific sequences, README/PNG, application code, and publication were excluded. | Structural, link, render, and visual-review results are recorded below. Both views initially awaited acceptance; the subsequent acceptance is recorded in the next row. Earlier F-009/lifecycle acceptance remains historical. |
| 2026-12-11 | Recorded acceptance of the F-012 Stage 1 System Context and Architecture Overview updates. | User accepted both revised views after reviewing their scope, artifacts, validation results, and limitations. This authorizes recording acceptance only; Use Cases, Stage 2/3, README/PNG, and publication remain excluded. | Both views are accepted with the limitations recorded below. No other view or checked-in PNG changed. |
| 2026-12-11 | Reconciled only the shared Stage 2 Logical Components view for the implemented F-012 member recommendations UI. Added the feature to the storefront module, member-keyed private query state, existing typed recommendations API responsibility, and scope note; preserved existing cell IDs, relationships, and backend boundaries. | User approved only the Logical Components diagram and directly related index records. No new sequence, Stage 1 view, Use Cases, Stage 3 view, README/PNG, application code, or publication was authorized. | XML, relationship/geometry preservation, render, and index-link checks passed. The view initially awaited acceptance; subsequent acceptance is recorded in the next row. No other view changed. |
| 2026-12-11 | Recorded acceptance of the F-012 Stage 2 Logical Components update. | User accepted the reviewed view with the noted limitations. This authorizes recording acceptance only; it does not authorize another diagram stage or publication. | The view is accepted. Production topology remains unresolved; interactive editing in the desktop editor was not tested. No other view changed. |
| 2026-12-11 | Added a feature-specific F-012 storefront sequence for the member request, guest no-request path, ordered rendering, and identity-change privacy behavior; linked the view to the shared baseline. | User approved only the new F-012 sequence and its shared-index records. The existing F-008 sequence, other views, application code, README/PNG, and publication were excluded. | XML, message-reference/geometry, render, and index-link checks are recorded below. The new sequence awaits user acceptance; no other view changed. |
| 2026-12-11 | Recorded acceptance of the F-012 storefront sequence. | User accepted the reviewed sequence with the noted limitations. This authorizes recording acceptance only; it does not authorize Stage 3, changes to other views, README/PNG, application code, or publication. | The sequence is accepted. Desktop-editor interaction remains untested; no other view changed. |
| 2026-12-11 | Updated only the shared Stage 3 Architecture-on-a-page for the implemented F-012 member recommendations UI. Added the route to the storefront summary and clarified the existing ordered API/server-side selection boundary; preserved all existing API, security, domain, persistence, and deployment boundaries. | User approved only the Architecture-on-a-page, its checked-in PNG preview, README summary, and related index records. No other diagram, application code, deployment claim, or publication was authorized. | XML/structure, render/visual-review, link, and diff-check results are recorded below. The revision awaits user acceptance; the Security viewpoint and other views are unchanged. |
| 2026-12-11 | Recorded acceptance of the F-012 Stage 3 Architecture-on-a-page revision. | User accepted the reviewed revision with the noted limitations. This authorizes recording acceptance in the shared index and updating the README's pending-acceptance sentence only; no further diagram or code changes are authorized. | The AOP revision is accepted with desktop-editor interaction unverified; other views and deployment boundaries remain unchanged. |

## Remaining candidate views

| Stage | View | Status / reason |
|---|---|---|
| 3 | [Architecture-on-a-page](./architecture-on-a-page.drawio) | F-012 revision was accepted on 2026-12-11 with the limitations recorded above; the PNG preview and README summary are updated. |
| 3 | Location | Local-development view is accepted; production sites and deployment zones remain unspecified. |
| 3 | Logical operational model | Deferred pending approved deployment mappings beyond the local-development workflow. |
| 3 | Physical operational model | Deferred pending approved or observed runtime topology. |

## Proposed AWS design

The user accepted a region-neutral, high-availability AWS deployment proposal.
It remains separate from the current-state diagrams; no AWS topology
is asserted here. See the [proposed AWS deployment view and decision
record](../proposed/aws-deployment/index.md).

## Validation and limitations

- The F-012 Stage 3 Architecture-on-a-page revision passed XML and structural
  checks: 35 unique cells (18 vertices, 15 edges), valid parents and edge
  endpoints, required geometry, page/container bounds, and no embedded or
  external image references. All mapped cells (`title`, `storefront`,
  `scope-note`) exist. Draw.io CLI rendering exited successfully; the PNG
  signature is valid, and the changed text is legible with no new clipping or
  overlaps in visual review. The checked-in PNG is byte-identical to the
  reviewed render. All 426 local index links and 26 README links resolve;
  scoped `git diff --check` passed. No application tests/build were rerun for
  this documentation-only update. The user accepted the revision on
  2026-12-11; desktop-editor editing/saving remains unverified.

- The F-012 storefront sequence passed XML and structural checks: 43 unique
  cells (23 vertices, 18 messages), resolved parents/message endpoints,
  valid page bounds, no embedded/external images, and a resolving baseline
  link. Draw.io CLI rendering succeeded; the guest/member and identity-change
  branches were visually reviewed. All 418 local index links resolve, and
  scoped `git diff --check` passed. No application tests/build were rerun for
  this diagram-only view. The sequence was accepted by the user on
  2026-12-11 with the desktop-editor limitation recorded above. The existing
  F-008 backend sequence remains unchanged.

- The F-012 Stage 2 Logical Components update passed XML parsing and
  structural checks: 73 unique cells (31 vertices, 40 edges), resolved
  parents/endpoints, and valid page/parent bounds. All six mapped cells exist;
  cell IDs, relationships, and geometry match the prior diagram, and no
  embedded/external image styles were added. The updated view rendered with
  the local Draw.io CLI and the changed labels were visually reviewed. All
  413 local index links resolve, and scoped `git diff --check` passed.
  No application tests/build were run for this diagram-only change. The
  revised Logical Components view was accepted by the user on 2026-12-11
  with the limitations recorded above.

- The F-012 Stage 1 reconciliation passed XML parsing, unique-ID,
  parent/source/target-reference, required-geometry, page-bound, no-image,
  and mapped-cell checks: System Context has 16 cells (9 vertices, 5 edges);
  Architecture Overview has 55 cells (23 vertices, 30 edges). All four
  changed source-backed cells per view resolve; existing actor/API
  relationships remain unchanged. The updated diagrams rendered to
  session-only PNG previews with the local Draw.io CLI and passed visual
  review; labels are legible, with no new clipping or connector collisions.
  Existing Overview backend connector density remains. All 413 local index
  links resolve, and scoped `git diff --check` passed. No application
  tests/build were rerun for this diagram-only change. The two revised views
  were accepted by the user on 2026-12-11; no other view or checked-in PNG
  changed.

- The customer lifecycle Stage 1 reconciliation (2026-12-11) passed XML
  parsing, unique-ID, parent/source/target-reference, required-geometry,
  nested/page-bound, and no-external/embedded-image checks: System Context
  has 16 cells (9 vertices, 5 edges), and Architecture Overview has 55 cells
  (23 vertices, 30 edges). Their 2 and 41 routed waypoints respectively are
  inside the page bounds. All 13 mapped IDs resolve: 8 changed cells,
  2 preserved API edges, and 3 unchanged Use Cases goals. All 392 local
  file links in this index resolve; the lifecycle verification-table anchor
  matches its heading. Scoped `git diff --check` passed.
  Both diagrams exported to session-only PNG previews with the installed
  Draw.io CLI (`--export --format png --scale 1.5`); the exporter processes
  exited 0 and both PNG signatures were valid. The initial direct GUI
  invocation returned before its PNG existed; rerunning with
  `Start-Process -Wait -PassThru` completed both exports.
  Visual review confirms the changed storefront/scope labels are legible,
  with no new connector collisions. This is not a clean whole-view layout
  pass: untouched backend cells retain existing issues. The overview's
  Orders card obscures Startup schema control, its adapter/database labels
  extend beyond their shapes, and some shared connectors cross labels.
  The context database label also extends below its cylinder. These
  inherited layout issues were not expanded into this lifecycle-only edit.
  Interactive checks were separate: a disposable System Context copy opened
  in the desktop editor, its scope-note prefix was changed from
  `Implemented:` to `Edit check:`, and the shape moved from x=230 to x=231.
  Saving and inspecting that copy confirmed both edits persisted; the
  canonical source retained its original prefix and x=230 position.
  The Overview copy opened, but its note was outside the visible canvas and
  the attempted background scroll did not bring it into view; no edit was
  verified, and its copy stayed byte-identical to the source. A context
  post-save accessibility capture timed out; the successful save was
  confirmed from the disposable file rather than inferred from that timeout.
  The desktop editor was closed, and both disposable copies and the generated
  hidden backup were removed. **Overview interactive editability remains
  unverified.** No application tests or build were rerun, no checked-in PNG
  was regenerated, and no other view was changed for this stage.

- The customer lifecycle Stage 2 Logical Components reconciliation
  (2026-12-11) passed XML parsing, unique-ID, parent/source/target-reference,
  required-geometry, nested/page-bound, routed-waypoint, no-image, and
  mapped-cell checks: 73 cells (31 vertices, 40 edges). All 32 routed
  waypoints are within the 2280x1450 page; all 10 mapped diagram IDs resolve.
  All 393 local file links in this index resolve, and the lifecycle
  verification-table anchor matches its heading. Scoped `git diff --check`
  passed. The diagram rendered to a session-only PNG with the local Draw.io
  CLI; it exited 0 and produced a valid PNG (1,407,923 bytes), despite
  Chromium GPU/cache access errors in the CLI log. Visual review confirms the
  new storefront, state, API, and scope labels are legible; existing backend
  connector density remains. The disposable desktop-editor copy displayed
  only a narrow strip of the canvas, so no edit/save check was verified and
  interactive editability remains unverified. No application tests or build
  were rerun, and no checked-in PNG was regenerated.

- The customer lifecycle Stage 3 Architecture-on-a-page reconciliation
  (2026-12-11) passed XML parsing, unique-ID, parent/source/target-reference,
  required-geometry, nested/page-bound, waypoint, no-image, and mapped-cell
  checks: 35 cells (18 vertices, 15 edges). The changed cells `title`,
  `storefront`, and `scope-note` resolve. Draw.io 29.7.8 rendered a preview
  at 1778x973 (611,013 bytes); the checked-in PNG is byte-identical to the
  visually reviewed render. The lifecycle storefront text and scope note are
  legible without clipping or new overlaps; existing backend connector density
  is unchanged. All 404 local index links and 25 README links resolve, and
  scoped `git diff --check` passed. A disposable Draw.io desktop copy displayed
  the diagram after its view was reset; direct editing and saving in the editor
  remain unverified. The user accepted the AOP on 2026-12-11. No application
  tests or build were run for this documentation-only update.

- The F-009 architecture-on-a-page update passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, nested/page-bound, no-image,
  mapped-cell, README-link, and index-link checks: 35 cells (18 vertices,
  15 edges), with all 10 mapped cells resolving, 381 index links resolving,
  and 16 README links resolving. It rendered with Draw.io 29.7.8 and was
  visually reviewed; the storefront, visitor interaction, HTTP/JSON path,
  browser-session controls, deferred capabilities, and unresolved production
  topology are legible without clipping. The checked-in PNG is byte-identical
  to the reviewed render. Interactive editing remains unverified. No
  application tests or build were run for this documentation-only update.
  The user accepted the view on 2026-12-09.

- The F-009 Stage 2 Logical Components update passed XML parsing, unique-ID,
  parent/source/target-reference, required-geometry, nested/page-bound,
  waypoint, no-image, and mapped-cell checks: 73 cells (31 vertices,
  40 edges). All 328 local links in this index resolve. The view rendered with
  the local Draw.io CLI and was visually reviewed at full-page scale; the new
  storefront modules, shared API boundary, and backend connection are visible.
  Existing backend connector density remains. Interactive editing is
  unverified; no application tests or build were rerun. The user accepted the
  view on 2026-12-09.

- The customer lifecycle Stage 3 Security viewpoint reconciliation
  (2026-12-11) passed XML structure, unique-ID, parent/source/target-reference,
  geometry, page-bound, mapped-cell, and no-image checks: 30 cells (18
  vertices, 10 edges), with all 5 waypoints within the 1850x1030 page. All
  7 changed/preserved traceability IDs resolve. All 397 local file links in
  this index resolve, the lifecycle verification-table anchor matches its
  heading, and scoped `git diff --check` passed. The diagram rendered to a
  session-only PNG with the local Draw.io CLI (1,206,861 bytes); Chromium
  GPU/cache access errors appeared in the CLI log despite the valid render.
  Visual review found the title and updated browser-state/scope labels legible.
  The disposable editor copy opened, but its canvas showed only a narrow strip
  and blank area; no edit/save check was verified, so interactive editability
  remains unverified. The canonical source and disposable copy were byte-
  identical after the editor check. No application tests or build were rerun,
  and no checked-in PNG was regenerated.

- The F-009 US4 checkout/payment recovery sequence passed XML parsing,
  unique-ID, parent/source/target-reference, geometry, page-bound, mapped-cell,
  and no-image checks: 82 cells (24 vertices, 56 edges). All 15 mapped
  component/note IDs and 56 message IDs resolve. It rendered with the local
  Draw.io CLI and was visually reviewed; the placement, positive-payable,
  zero-payable, and interrupted-response sections are legible. Interactive
  editing remains unverified. All 349 index links, the diagram backlink, and
  `git diff --check` passed. No application tests or build were rerun. The user
  accepted the sequence on 2026-12-09.
- The F-009 US5 Buy Again recovery sequence passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, page-bound, mapped-cell, and
  no-image checks: 70 cells (26 vertices, 42 edges). All mapped component,
  branch/note, and message cells resolve. All 360 index links and the diagram
  backlink resolve. The sequence rendered with the local Draw.io CLI and was
  visually reviewed; success, unavailable-line, interrupted-response recovery,
  and scope notes are visible. Interactive editing remains unverified. No
  application tests or build were run for this diagram-only change. The user
  accepted the sequence on 2026-12-09.
- The F-009 Stage 3 Security viewpoint passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, nested/page-bound, and no-image
  checks: 30 cells (18 vertices, 10 edges). It rendered with the local Draw.io
  CLI and was visually reviewed; the browser trust boundary, credentialed
  session/CSRF exchange, member-scoped recovery storage, session cleanup, and
  existing backend controls are visible. All mapped cells resolve. Index-link
  and whitespace checks passed: all 372 local index links resolve and
  `git diff --check` passed. Interactive editing remains unverified. No
  application tests or build were rerun. The user accepted the update on
  2026-12-09.
- The F-008 architecture-on-a-page update passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, nested/page-bound, style-syntax,
  and no-image checks: 33 cells (17 vertices, 14 edges). Its F-008 mapped cells
  and the index's local links resolve. Source checks confirmed six public
  catalogue GETs plus public review reads in `SecurityConfig`, CSRF protection,
  MemberPrincipal-derived ownership in Engagement controllers, and V10
  grant/review/list tables without a recommendation table. The view rendered
  with Draw.io 29.7.8 and was visually reviewed; after correcting API-edge
  offsets and title wraps, text and connectors are legible without clipping or
  crossings. The checked-in PNG preview is byte-identical to the reviewed
  render, and the README summary was updated. Interactive editing remains
  unverified. No application tests or build were run for this documentation-
  only change. The user accepted the view on 2026-12-08.
- The F-008 Stage 3 security viewpoint update passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, nested/page-bound, and no-image
  checks: 27 cells (16 vertices, 9 edges). Its F-008 mapped cells resolve.
  Source checks confirmed the explicit anonymous review GET, authenticated
  fallback for other Engagement routes, MemberPrincipal-derived ownership in
  Engagement controllers, and V10 grant/review/list tables without a
  recommendation table. The view rendered with Draw.io 29.7.8 and was visually
  reviewed; text and connectors are legible without clipping. Interactive
  editing remains unverified. No application tests or build were rerun for
  this diagram-only change. The user accepted the view on 2026-12-07.
- The F-008 Stage 1 diagrams passed XML parsing, unique-ID, parent/source/
  target-reference, required-geometry, and vertex-bound checks: system context
  12 cells, use cases 64 cells, and architecture overview 53 cells. The local
  files were rendered with Draw.io 29.7.8 and visually reviewed. They are
  legible without clipping; actor links in use cases and connectors in the
  architecture overview are dense. The user accepted the three views on
  2026-12-07; interactive editing remains unverified. F-008 application
  verification is separate: the focused selector passed 37 tests, the
  regression selector passed 43, and full `clean verify` passed 589 tests with
  zero failures, errors, or skips.
- The F-008 Stage 2 logical-components update passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, and page-bound checks: 64 cells
  (26 vertices, 36 edges). No embedded or external image assets were found.
  All F-008 component cells mapped in the registry resolve. The diagram
  rendered with Draw.io 29.7.8 and was visually reviewed; Engagement
  responsibilities and its named Catalog/Order API dependencies are legible
  without clipping, though shared connector routing remains dense. Interactive
  editing remains unverified. No application tests or build were rerun for
  this diagram-only change. The user accepted the view on 2026-12-07.
- The F-008 US1 recommendations sequence passed XML parsing, unique-ID,
  parent/source/target-reference, required-geometry, page-bound, and no-image
  checks: 54 cells (26 vertices, 26 edges). The index's mapped sequence cells
  and baseline link resolve. It rendered with Draw.io 29.7.8 and was visually
  reviewed; branch labels, named Order/Catalog calls, and fallback messages
  are legible without clipping. Interactive editing remains unverified. No
  application tests or build were run for this diagram-only update. The user
  accepted the sequence on 2026-12-07.
- The F-008 US2 entitlement-aware catalogue sequence passed XML parsing,
  unique-ID, parent/source/target-reference, required-geometry, page-bound,
  and no-image checks: 53 cells (24 vertices, 27 edges). Its mapped cells and
  shared-baseline backlink resolve. It rendered with Draw.io 29.7.8 and was
  visually reviewed; public search visibility, active-grant detail access,
  and concealed 404 behavior are legible without clipping. Interactive
  editing remains unverified. No application tests or build were rerun for
  this diagram-only change. The user accepted the sequence on 2026-12-07.
- The F-008 US3 purchase-eligible review sequence passed XML parsing,
  unique-ID, parent/source/target-reference, required-geometry, nested/page
  bounds, and no-image checks: 66 cells (24 vertices, 40 edges). The sequence
  and baseline-backlink mappings resolve. It rendered with Draw.io 29.7.8 and
  was visually reviewed; submission/read paths, eligibility and duplicate
  failures, public-safe response fields, and the separate review aggregate are
  legible without clipping. Interactive editing remains unverified. No
  application tests or build were run for this diagram-only update. The
  sequence was accepted by the user on 2026-12-07.
- The F-008 US4 member-lists sequence passed XML parsing, unique-ID,
  parent/source/target-reference, required-geometry, nested/page bounds, and
  no-image checks: 65 cells (25 vertices, 38 edges). Its mapped cells and
  baseline backlink resolve. It rendered with Draw.io 29.7.8 and was visually
  reviewed; the wishlist and writer-follow write/list flows, owner scoping,
  catalogue checks, and unavailable-item handling are legible without
  clipping. Draw.io emitted nonfatal Windows cache warnings but produced a
  valid PNG. Interactive editing remains unverified. No application tests or
  build were run for this diagram-only update. The sequence was accepted by
  the user on 2026-12-07.
- The F-006/F-007 architecture-on-a-page update passed XML parsing, unique-ID,
  edge-reference, and nested-geometry checks: 30 cells (16 vertices, 12 edges).
  Its new mapped cells and local links resolve. The editable source rendered to
  the checked-in PNG with Draw.io 29.7.8 and was visually reviewed; the six
  domain summaries fit within the existing single Spring Boot boundary, and
  the shared PostgreSQL boundary and no-live-integration limits remain clear.
  The README summary and preview link were updated. Interactive editing remains
  unverified. No application tests or build were run for this documentation-
  only change. The user accepted the revised view on 2026-12-06.

- The focused workflow contract command, run from `backend/`, passed:
  `.\mvnw.cmd -B -ntp -o "-Dtest=ArchitectureDiagramWorkflowContractTest" test`
  (9 tests, 0 failures/errors/skips). A new policy assertion failed before the
  instructions were updated. The prompt's embedded workflow matches the installed
  workflow, and the existing read-only lifecycle handoff checks still pass.
  These are static instruction tests, not proof of automatic agent execution.
- Structural checks passed for the ten baseline views before F-004. The three
  F-004-updated Stage 1 views now have 87 cells, 44 vertices, and 37 edges:
  system context 12/7/3, use cases 39/20/17, and architecture overview
  36/17/17 (cells/vertices/edges). The F-004-updated Stage 2
  logical-components view has 39 cells, 18 vertices, and 19 edges; the member
  sequence has 144 cells, 105 vertices, and 37 edges. The catalogue-search
  sequence has 36 cells, 19 vertices, and 15 edges; Stage 3 security has 22
  cells, 13 vertices, and 7 edges; architecture-on-a-page has 24 cells, 13
  vertices, and 9 edges;
  deployment units has 10 cells, 6 vertices, and 2 edges; and local-development
  Location has 13 cells, 8 vertices, and 3 edges.
  XML parsing, unique IDs, parent/source/target references, and required
  geometry passed for all seven F-004-updated views; no embedded or external
  image assets were found. All 60 cell IDs referenced by the F-004 mapping
  resolve, and all 122 local links in this index resolve. The previously checked
  124 local links across the index, historical feature index, and README also
  resolved. There are no remaining copies at the old diagram paths.
- The three revised Stage 1 views rendered locally with Draw.io 29.7.8
  (`draw.io.exe -x -f png -o <temporary PNG> <diagram>.drawio`); all outputs
  had valid PNG signatures and were visually reviewed. The first F-004
  architecture-overview render exposed crossing connectors and labels; their
  paths were rerouted and redundant labels removed before the final render.
  The new actor links in use cases route around the system boundary. The final
  renders are legible without clipping or new overlaps. Interactive editing
  remains unverified.
- The F-005 Stage 1 views passed XML parsing, unique-cell-ID, parent/source/
  target-reference, and geometry checks, with no image styles. Counts are:
  system context 12 cells (7 vertices, 3 edges), use cases 45 cells
  (23 vertices, 20 edges), and architecture overview 44 cells (19 vertices,
  23 edges). All 138 local links in this index resolve. The three views
  rendered locally with Draw.io 29.7.8 and were visually reviewed; the new
  F-005 elements are legible and not clipped. Existing long actor-association
  lines in the use-case view remain unchanged. Interactive editing is
  unverified. No application tests were rerun for this diagram-only update;
  the F-005 full backend verification result is recorded above.
- The F-006/F-007 Stage 1 update passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, and no-image checks. Counts are:
  system context 12 cells (7 vertices, 3 edges), use cases 56 cells
  (29 vertices, 25 edges), and architecture overview 48 cells (21 vertices,
  25 edges). All mapped F-006/F-007 cell IDs resolve, and all 169 local links
  in this index resolve. The three views rendered with Draw.io 29.7.8; PNG
  signatures were valid and the output was visually reviewed. New use cases,
  payment/shipping responsibilities, and scope notes are legible without
  clipping. The architecture overview's shared-database connectors remain
  dense along its bottom edge. Interactive editing remains unverified. No
  application tests or build were rerun for this diagram-only change. F-006's
  full clean verification passed 547 tests. F-007's 564-test clean run
  preceded T034–T037; the focused selector after those additions passed
  13 tests, with no failures, errors, or skips.
- The F-005 logical-components view passed XML parsing, unique-cell-ID,
  parent/source/target-reference, and geometry checks with no image styles:
  49 cells (21 vertices, 26 edges). All 45 mapped F-005 cell references
  resolve across the four views. It rendered locally with Draw.io 29.7.8 and
  was visually reviewed. The new Orders adapters, services, persistence, and
  module dependencies are legible.
  Interactive editing remains unverified. No application tests were rerun for
  this diagram-only update.
- The F-006/F-007 Stage 2 logical-components update passed XML parsing,
  unique-ID, parent/source/target-reference, geometry, and no-image checks:
  55 cells (23 vertices, 30 edges). All 13 mapped F-006/F-007 component
  references resolve, and all 179 local links in this index resolve. The view
  rendered with Draw.io 29.7.8; its PNG signature is valid and it was visually
  reviewed. The Payment and Shipping responsibilities, Order/Payment named
  interfaces, and one-way module dependencies are legible without clipping.
  Shared-database connector routing remains dense near the bottom of the view.
  Interactive editing remains unverified. No application tests or build were
  run for this diagram-only change.
- The three new F-006/F-007 Stage 2 sequences passed XML parsing, unique-ID,
  parent/source/target-reference, geometry, local baseline-link, and no-image
  checks: payment confirmation/reconciliation 42 cells (20 vertices, 20
  edges), cancellation/refund 38 cells (20 vertices, 16 edges), and return
  acceptance/refund 52 cells (22 vertices, 28 edges). All 95 mapped sequence
  cell references resolve, and all 203 local links in this index resolve.
  The views rendered with the local Draw.io CLI; PNG signatures were valid and
  all three were visually reviewed without clipping or unreadable labels.
  Interactive editability remains unverified. No application tests or build
  were run for this diagram-only update. The user accepted all three views on
  2026-12-06.
- The F-006/F-007 Stage 3 security viewpoint update passed XML parsing,
  unique-ID, parent/source/target-reference, geometry, and no-image checks:
  27 cells (16 vertices, 9 edges). All mapped F-006/F-007 security cell
  references resolve, and all 211 local links in this index resolve. The view
  rendered with Draw.io 29.7.8 to a temporary PNG; its signature was valid and
  it was visually reviewed. Member ownership, the transient mock-only payment
  token boundary, and ADMIN-only manual operations are legible without
  asserting a live provider, carrier, or production topology. Interactive
  editing remains unverified. No application tests or build were rerun for
  this diagram-only change. The user accepted the revised view on 2026-12-06.
- The F-005 Stage 3 security viewpoint and architecture-on-a-page passed XML
  parsing, unique-ID, parent/source/target-reference, geometry, and no-external-
  image checks: 24 cells (14 vertices, 8 edges) and 27 cells (14 vertices,
  11 edges), respectively. All 13 newly mapped cell references resolve, and
  all 149 local links in this index resolve. Both views rendered with Draw.io
  29.7.8 to temporary PNGs and were visually reviewed; the order-access path,
  four-domain summary, persistence boundaries, and labels are legible without
  clipping or overlap. Interactive editing remains unverified. No application
  tests were rerun for these diagram-only changes; the full F-005 backend
  verification remains 469 tests passed with no failures, errors, or skips.
  The checked-in PNG preview was regenerated from the accepted F-005 diagram
  and remains embedded at the same path in README.md.
- The F-004 Stage 2 logical-components view and member sign-in/profile sequence
  rendered locally with Draw.io 29.7.8 and passed visual review. Cart adapters,
  services, persistence, Catalog offer reads, and sign-in transfer dependencies
  are legible; the sequence shows 14 participants and 37 messages, with no
  clipping or new overlaps. The sign-in order matches the controller and
  transfer-service source. The user accepted both F-004 Stage 2 views on
  2026-12-05. Interactive editing remains unverified.
- The F-003 search sequence rendered locally in Draw.io. Visual review of the
  revised render confirmed readable guard labels, six visible lifelines, and
  distinct call and return arrows. Message order, direction, and both guard
  boundaries were checked against the source-backed trace. This is not a
  captured HTTP or SQL run. Interactive editing was not verified: the local
  editor did not expose a targetable window for the disposable-copy check.
- The revised Stage 3 security viewpoint rendered with the local Draw.io CLI
  and passed visual review. The six anonymous catalogue GET routes are distinct
  from protected member operations, and the catalogue-data boundary is legible
  without clipping or overlap. It makes no claim about production topology or a
  deployed frontend. The F-003 update was accepted by the user on 2026-12-04.
  The final CLI rerender emitted nonfatal Windows cache-creation warnings,
  but produced a viewable PNG for inspection.
- The architecture-on-a-page view is intended for README readers needing a
  concise current-state overview. The revised editable source and regenerated
  PNG preview show Cart & Pricing and its API/persistence connections legibly,
  without clipping or overlapping labels/connectors. The F-003 update was
  accepted by the user on 2026-12-04; the F-004 update was accepted by the
  user on 2026-12-05.
  Interactive-edit verification remains unperformed.
- The F-004 Stage 3 security viewpoint was rerendered after its final wording
  edit and visually reviewed. Guest baskets are session-bound, coupon/points
  previews require an authenticated member, invalid coupon attempts are
  rate-limited, and preview activity neither redeems benefits nor reserves
  stock. No production topology is implied. The user accepted the updated view
  on 2026-12-05.
- The deployment-units view rendered with the local Draw.io CLI and passed
  visual review. It shows only the Spring Boot backend process, PostgreSQL
  service, configured JDBC dependency, and runtime settings; no host or
  production placement is asserted. User acceptance is recorded.
- The local-development Location view rendered with the local Draw.io CLI and
  passed visual review. It distinguishes the documented `localhost:5432`
  example from an observed active host service, marks database hosting as
  unresolved, and excludes the test-only Testcontainers runtime. User
  acceptance is recorded; database placement remains unresolved.
- No application tests or build were run for this diagram/documentation-only
  update. At that time, the F-004 database-backed tests and current
  catalogue/member integration regressions were unverified because
  Testcontainers could not reach Docker/Podman. The focused F-004 PostgreSQL
  selector has since passed 103 tests; T040 later passed with 439 tests total,
  including the catalogue/member baseline suites. See the F-004 tasks and
  quickstart. Diagram validation covered
  XML structure, traceability, local links, local rendering, and visual review.
  Interactive-edit checks remain unverified: the Draw.io desktop window did not
  remain targetable, so no editing test was completed. XML validation and PNG
  rendering do not establish interactive editability. See the registry for
  each view's acceptance status.
- `graphify update .` completed locally: 2,307 nodes, 5,876 edges, 163
  communities. SQL extraction was skipped because `tree_sitter_sql` is absent;
  59 community names were regenerated from hub labels. No external semantic
  extraction or publishing was performed.
- F-001 final reviewer acceptance is not recorded. F-002's SC-008 captured-report
  privacy follow-up remains open; neither is silently closed by these diagrams.
