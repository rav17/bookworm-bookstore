# Implementation Plan

## Phase 1: Setup

- [x] T001 Create `frontend/package.json` and `frontend/package-lock.json` with the approved React/TypeScript/Vite, router, query, OpenAPI, unit-test, browser-test, and accessibility dependencies; use TypeScript 5.9.3 to satisfy `openapi-typescript@7.13.0`'s `^5.x` peer range, verify all other package names/peer ranges before pinning, set `engines.node` to `>=22.23.5`, and define `dev`, `build`, `typecheck`, `lint`, `test`, `api:types`, and `e2e` scripts.
- [x] T002 Configure strict TypeScript and a local-only Vite proxy in `frontend/vite.config.ts`, `frontend/tsconfig.json`, `frontend/tsconfig.app.json`, `frontend/src/vite-env.d.ts`, and `frontend/index.html`; bind to localhost, use port 5173 with strict-port behavior, proxy `/api` to `http://localhost:8080`, and do not enable wildcard hosts.
- [x] T003 [P] Configure ESLint, Vitest/Testing Library/MSW, and Playwright in `frontend/eslint.config.js`, `frontend/vitest.config.ts`, `frontend/playwright.config.ts`, `frontend/src/test/setup.ts`, and `frontend/src/test/server.ts`; make unhandled MSW requests fail and keep browser tests on isolated data.
- [x] T004 [P] Generate `frontend/src/shared/api/schema.d.ts` from `api/openapi.yaml` with the `api:types` script; commit generated output and ensure it contains no handwritten or duplicated API schema definitions.
  - Note (2026-12-09): generated and regenerated with `npm run api:types` (exit 0; `npm run typecheck` exit 0 afterwards). Committed locally with the F-009 US1 commit at the user's request; not pushed.
- [x] T005 Configure deterministic browser-test bootstrap and fixtures in `frontend/e2e/environment.ps1`, `frontend/e2e/fixtures.ts`, `frontend/e2e/global-setup.ts`, `frontend/e2e/global-teardown.ts`, and `frontend/playwright.config.ts`; start the backend only against a fresh run-owned disposable PostgreSQL 18 instance provisioned with the repository-supported Podman workflow, apply normal migrations, create unique member identities per run, fail closed for any shared/personal database target, always stop the backend and drop the database, and record exact setup/teardown commands in `specs/009-frontend-shopping/quickstart.md`.

## Phase 2: Foundational

- [x] T006 [P] Add shared API and session tests in `frontend/src/shared/api/client.test.ts`, `frontend/src/shared/api/csrf.test.ts`, and `frontend/src/app/providers.test.tsx` for same-origin session credentials, CSRF bootstrap/header behavior, abort propagation, typed Problem Details, session bootstrap, cache clearing, and stale-response isolation.
- [x] T007 [P] Add recovery-store tests in `frontend/src/shared/api/recovery.test.ts` for versioned schema validation, member scoping, same-key retrieval, cleanup on logout/expiry/account change, and storage read/write failures; assert no password, session/CSRF value, payment token, or private response body is persisted.
- [x] T008 Implement the shared typed request/error layer in `frontend/src/shared/api/client.ts`, `frontend/src/shared/api/csrf.ts`, and `frontend/src/shared/api/errors.ts`; use generated OpenAPI types, server session cookies, CSRF cookie/header pairing for unsafe requests, abort signals, and explicit error propagation without success-shaped fallbacks.
- [x] T009 Implement session bootstrap and identity-aware query lifecycle in `frontend/src/app/providers.tsx`, `frontend/src/features/auth/api/session.ts`, and `frontend/src/shared/api/queryClient.ts`; load the current member from the server, cancel in-flight private queries, clear the cache before identity changes, and never repeat the server-side guest-basket transfer.
- [x] T010 Implement the minimal member-scoped recovery envelope in `frontend/src/shared/api/recovery.ts`; enforce `RecoveryStore.version: 1`, `memberId: UUID`, and `operations: RecoveryOperation[]`, validate `kind: "place-order" | "payment" | "buy-again"`, `key: UUID`, and each operation field (`reviewToken: 64-character server fingerprint`, `addressId?: UUID`, `orderId: UUID`, positive-payment `method: existing payment-method enum` and `mockOutcome: approved | declined | processing | unknown`, or zero-payable payment `notRequired: true` with no method/outcome), persist before writes, surface storage failures, and purge the owner's records when its session ends.
- [x] T011 Implement reusable loading/empty/error/field-feedback primitives and approved dark-theme tokens in `frontend/src/shared/ui/AsyncState.tsx`, `frontend/src/shared/ui/FieldError.tsx`, `frontend/src/shared/ui/ErrorBoundary.tsx`, and `frontend/src/styles/global.css`; use semantic controls, visible focus, and no raw HTML rendering.
- [x] T012 Assemble the root application and route shell in `frontend/src/main.tsx`, `frontend/src/app/App.tsx`, `frontend/src/app/router.tsx`, and `frontend/src/app/AppShell.tsx`; wire the query/session providers, shared error boundary, and feature-route slots.

## Phase 3: User Story 1 - Discover a book and choose its format (Priority: P1)

**Goal**: A visitor can discover public books, preserve search state, select the exact server-identified format, and add it to a guest basket.

**Independent Test**: Browse/search/filter/sort/page as a visitor, open a detail page, add a selected format and positive whole-number quantity, then verify the exact server format and returned basket line without signing in.

### Tests and contract

- [x] T013 [US1] Add the existing format UUID to `BookFormat` in `api/openapi.yaml` as required `id: string, format: uuid`, then regenerate `frontend/src/shared/api/schema.d.ts`; preserve `format`, `price`, schema closure, and all unrelated API fields.
  _Requirements: 1_
- [x] T014 [P] [US1] Extend `backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java` to assert that each public detail format returns its real UUID and that UUID is accepted by the existing cart operation for the same format, while existing visibility, price, label, and stock-privacy behavior remains unchanged.
  _Requirements: 1_
- [x] T015 [P] [US1] Add user-observable catalogue and product tests in `frontend/src/features/catalog/catalog.test.tsx` and `frontend/src/features/product/product-detail.test.tsx` for query-state navigation, empty/unavailable/optional values, restricted detail, exact format selection, quantity validation, and server-returned cart feedback.
  _Requirements: 1_

### Implementation

- [x] T016 [P] [US1] Add failing browser-journey assertions in `frontend/e2e/catalog-shopping.spec.ts` for public discovery, filters, detail/back state retention, restricted/missing parity, and a guest add-to-cart request using the exact format UUID from the API.
  _Requirements: 1_
- [x] T017 [US1] Expose the existing format UUID through `backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java`, `backend/src/main/java/com/bookworm/catalog/book/BookDetailData.java`, and `backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java`; keep the read projection, visibility filtering, and all prior response semantics intact.
  _Requirements: 1_
- [x] T018 [US1] Implement home, search, filters, sorting, pagination, curated sections, and related-book navigation in `frontend/src/features/catalog/catalogApi.ts`, `frontend/src/features/catalog/HomePage.tsx`, `frontend/src/features/catalog/CatalogPage.tsx`, `frontend/src/features/catalog/catalog.css`, and the catalog route in `frontend/src/app/router.tsx`; encode only supported public search state in the URL.
  _Requirements: 1_
- [x] T019 [US1] Implement accessible product detail, format/quantity selection, and guest add-to-basket in `frontend/src/features/product/ProductDetailPage.tsx`, `frontend/src/features/product/FormatSelector.tsx`, `frontend/src/features/product/productApi.ts`, `frontend/src/features/cart/cartApi.ts`, `frontend/src/features/cart/index.ts`, and the detail route in `frontend/src/app/router.tsx`; send the selected server-supplied format UUID and accepted positive whole-number quantity to the existing cart operation through the cart feature's public export, then render its returned basket line and price without fabricating data.
  _Requirements: 1_

## Phase 4: User Story 2 - Sign in and maintain a private shopping session (Priority: P1)

**Goal**: Visitors can register/sign in, members can sign out, and private views follow the server session without repeating basket transfer.

**Independent Test**: Register, sign in with a guest basket, reload, sign out, then sign in as another member; verify the server identity and transferred basket and confirm that prior-member data never reappears.

### Tests

- [x] T020 [P] [US2] Add authentication interaction tests in `frontend/src/features/auth/auth.test.tsx` for registration versus sign-in, username/password input preservation, generic failures/throttling, accessible field feedback, and no false success. Verified: all 4 auth interaction tests pass, including duplicate-registration feedback without username disclosure.
  _Requirements: 2_

### Implementation

- [x] T021 [P] [US2] Add browser-journey assertions in `frontend/e2e/auth-session.spec.ts` for registration/sign-in/sign-out/reload/session expiry/account switching, one server-side guest basket transfer, and isolation from late responses and browser Back navigation. Verified: the focused auth journeys pass 2/2; the full browser suite passes 9/9 with the run-owned database and backend cleaned up.
  _Requirements: 2_
- [x] T022 [US2] Implement registration and sign-in API/forms in `frontend/src/features/auth/api/auth.ts`, `frontend/src/features/auth/RegisterPage.tsx`, `frontend/src/features/auth/SignInPage.tsx`, and `frontend/src/features/auth/AuthForm.tsx`; use existing endpoints, CSRF protection, generic server errors, and transient password memory only.
  _Requirements: 2_
- [x] T023 [US2] Wire sign-in, server basket-transfer refresh, sign-out, session-expiry prompting, and account-switch cleanup in `frontend/src/features/auth/sessionActions.ts`, `frontend/src/app/AppShell.tsx`, `frontend/src/app/router.tsx`, `frontend/src/app/providers.tsx`, `frontend/src/app/sessionContext.ts`, `frontend/src/shared/api/client.ts`, `frontend/src/shared/api/errors.ts`, and `frontend/src/features/cart/index.ts`; do not implement a second basket merge and clear private query/recovery state when the owning session ends. Verified protected-request expiry signaling, prompt and private-query cleanup in focused tests.
  _Requirements: 2_

## Phase 5: User Story 3 - Manage the basket and delivery addresses (Priority: P1)

**Goal**: Guests and members can manage their server-owned basket; members can preview benefits and manage owned addresses; checkout review handles physical and digital-only baskets.

**Independent Test**: Edit/remove basket lines, verify the returned count and complete server summary, apply/remove benefits, create/edit/delete/set-default an address, and obtain a physical or digital-only quote without placing an order.

### Tests

- [x] T024 [P] [US3] Add basket and benefit interaction tests in `frontend/src/features/cart/cart.test.tsx` and `frontend/src/features/cart/benefits.test.tsx` for empty/loading/error states, quantity corrections, unavailable lines, server totals, member-only benefits, and guest prompts. Verified with `npm run test -- --run`: basket and benefit cases pass as part of 56/56 frontend tests.
  _Requirements: 3_
- [x] T025 [P] [US3] Add address and quote tests in `frontend/src/features/cart/address.test.tsx` and `frontend/src/features/cart/checkout-quote.test.tsx` for owned-address CRUD/default selection, field-associated validation, physical delivery requirements, digital-only no-address behavior, and approximate delivery estimates. Verified with `npm run test -- --run`: address and quote cases pass as part of 56/56 frontend tests; a focused member-switch form-reset regression passes 3/3 with `npm run test -- --run src/features/cart/address.test.tsx`.
  _Requirements: 3_

### Implementation

- [x] T026 [P] [US3] Add failing browser-journey assertions in `frontend/e2e/cart-addresses.spec.ts` for guest/member basket edits and benefits, address CRUD/default behavior, server totals, unavailable-line correction, and physical-versus-digital checkout requirements. Verified by `npm run e2e`: the US3 journey passed as part of 10/10 browser tests against the isolated backend/database, which were torn down after the run.
  _Requirements: 3_
- [x] T027 [US3] Extend the existing add-to-basket operation in `frontend/src/features/cart/cartApi.ts` and its public exports in `frontend/src/features/cart/index.ts` with guest/member basket queries and line mutations; implement the cart view in `frontend/src/features/cart/CartPage.tsx`, `frontend/src/features/cart/CartLine.tsx`, `frontend/src/features/cart/CartSummary.tsx`, and the cart route in `frontend/src/app/router.tsx`; reuse rather than duplicate US1's add operation, enforce a positive whole-number quantity within API limits, and render only returned count, availability, and monetary breakdown. Verified by `npm run typecheck`, `npm run lint`, `npm run build`, `npm run test -- --run` (56/56), and the full browser suite (10/10).
  _Requirements: 3_
- [x] T028 [US3] Implement coupon and points preview mutations in `frontend/src/features/cart/benefitsApi.ts` and `frontend/src/features/cart/BenefitsPanel.tsx`; show server-returned eligibility/savings and invalidate the basket query without claiming preview is redemption. Verified by the benefit interaction tests and real-API browser journey; full frontend tests 56/56 and browser suite 10/10 passed.
  _Requirements: 3_
- [x] T029 [US3] Implement member address list/create/edit/delete/default flows in `frontend/src/features/cart/addressApi.ts`, `frontend/src/features/cart/AddressBook.tsx`, and `frontend/src/features/cart/AddressForm.tsx`; use only current-member addresses and transient form values with appropriate autocomplete attributes. Verified CRUD/default/field-error and member-switch form-reset tests; full frontend tests 56/56 and browser suite 10/10 passed.
  _Requirements: 3_
- [x] T030 [US3] Implement checkout quote and delivery-address selection in `frontend/src/features/cart/CheckoutQuote.tsx`, `frontend/src/features/cart/DeliveryAddressSelector.tsx`, and the checkout route in `frontend/src/app/router.tsx`; require an owned address only for physical formats and display the latest server terms without client recalculation. Verified physical quote with selected address, digital quote without `addressId`, and optional approximate estimate behavior in unit/browser tests; full frontend tests 56/56 and browser suite 10/10 passed.
  _Requirements: 3_

## Phase 6: User Story 4 - Place an order and complete mock payment (Priority: P1)

**Goal**: Members explicitly accept current checkout terms, submit one idempotent order, and see an accurate simulated payment result without real credentials.

**Independent Test**: Complete physical, digital-only, and zero-payable journeys; reject stale terms; interrupt/reload placement and payment; verify one result per intended action and no false confirmation for unresolved/declined/compensation outcomes.

### Tests

- [x] T031 [P] [US4] Add checkout/payment tests in `frontend/src/features/cart/checkout-placement.test.tsx` and `frontend/src/features/payment/payment-flow.test.tsx` for fresh confirmation after stale review, same-key reload/retry, all mock outcomes, zero-payable skip, and no real credential fields. Verified by `npm run test -- --run`: 71 tests passed across 13 files, including the US4 placement, payment, and recovery cases.
  _Requirements: 4_

### Implementation

- [x] T032 [P] [US4] Add failing browser-journey assertions in `frontend/e2e/checkout-payment.spec.ts` for physical/digital/zero-payable purchase journeys, stale-review reconfirmation, repeated-click/interrupted-response/reload recovery for placement and payment, and assertions that unresolved outcomes never appear successful. Verified: focused checkout journeys passed 5/5; full `npm run e2e` passed 15/15, with the run-owned backend and database removed. The suite registers one member and signs in for each journey so the production per-peer registration limit remains enabled.
  _Requirements: 4_
- [x] T033 [US4] Implement idempotent order placement in `frontend/src/features/cart/placeOrder.ts` and `frontend/src/features/cart/PlaceOrderAction.tsx`; persist a `key: UUID`, `reviewToken: 64-character server fingerprint`, and `addressId?: UUID` before sending, replay the identical request after interruption, and require a fresh quote/confirmation after stale rejection. Verified by placement interaction tests and browser journeys for duplicate activation, same-key interruption/reload recovery, and fresh consent after stale terms.
  _Requirements: 4_
- [x] T034 [P] [US4] Implement the simulated payment API and accessible method/outcome tabs in `frontend/src/features/payment/paymentApi.ts`, `frontend/src/features/payment/PaymentPage.tsx`, `frontend/src/features/payment/PaymentMethods.tsx`, and the payment route in `frontend/src/app/router.tsx`; use the existing payment-method enum and `mockOutcome: approved | declined | processing | unknown`, map outcomes to transient mock tokens, persist only outcome/method/key, and collect no payment credentials. Verified by interaction tests for keyboard-operable tabs, transient tokens, all mock outcomes, and absence of credential fields; browser tests cover successful, processing, and zero-payable outcomes.
  _Requirements: 4_
- [x] T035 [US4] Implement authoritative payment/confirmation states in `frontend/src/features/payment/PaymentResult.tsx` and `frontend/src/features/orders/OrderConfirmation.tsx`; distinguish successful, declined, processing/unknown, expired, not-required, and compensation states and expose only a same-key recovery action while unresolved. Verified by payment-result tests for success, decline, processing, expiry, compensation, and not-required responses; unresolved results do not show confirmation.
  _Requirements: 4_

## Phase 7: User Story 5 - Review orders and buy again (Priority: P2)

**Goal**: Members can inspect their own paginated orders, resume only eligible pending payments, and restore an order's lines to the current basket at current terms.

**Independent Test**: Read newest-first history and stored order/status snapshots, attempt eligible and ineligible payment resumption, then Buy Again and verify current basket contents with no copied benefits/address or new order/payment.

### Tests

- [x] T036 [P] [US5] Add order-history and Buy Again tests in `frontend/src/features/orders/orders.test.tsx` and `frontend/src/features/orders/buy-again.test.tsx` for loading, empty, owner-only/not-found, unavailable-service/error states, pagination, stored snapshots/status history, payment eligibility, all-or-nothing failures, and interrupted same-key replay. Verified by `npm run test -- --run`: 83 tests passed across 15 files, including all 12 focused US5 component tests.
  _Requirements: 5_

### Implementation

- [x] T037 [P] [US5] Add failing browser-journey assertions in `frontend/e2e/orders-buy-again.spec.ts` for loading/empty states, owner-only not-found behavior, unavailable-service recovery, paginated history, stored order/status details, eligible/ineligible payment resume, current-term Buy Again, unavailable-line atomicity, interrupted replay, and no order/payment creation. Verified by `npm run e2e -- e2e/orders-buy-again.spec.ts`: 6 journeys passed.
  _Requirements: 5_
- [x] T038 [US5] Implement paginated history and order detail/status history in `frontend/src/features/orders/ordersApi.ts`, `frontend/src/features/orders/OrderHistoryPage.tsx`, `frontend/src/features/orders/OrderDetailPage.tsx`, `frontend/src/features/orders/StatusHistory.tsx`, and the order routes in `frontend/src/app/router.tsx`; render only owner-authorized server data and preserve existing F-007 status values. Verified by the order-history component and browser journeys.
  _Requirements: 5_
- [x] T039 [US5] Implement eligible pending-payment resumption in `frontend/src/features/orders/PendingPaymentAction.tsx`; refresh owner-authorized order status first, allow only server-eligible actions, and reuse the existing payment recovery flow without creating a new attempt automatically. Verified by component and browser tests for eligible/ineligible statuses and no automatic payment submission.
  _Requirements: 5_
- [x] T040 [P] [US5] Implement same-key Buy Again and all-or-nothing feedback in `frontend/src/features/orders/buyAgainApi.ts` and `frontend/src/features/orders/BuyAgainButton.tsx`; retain only `orderId: UUID` and `key: UUID` until reconciled and render the returned current basket without copying address, coupon, points, or payment. Verified by same-key replay, unavailable-line feedback, and returned-current-basket component/browser cases.
  _Requirements: 5_

## Phase 8: Polish and Cross-Cutting Verification

- [x] T041 [P] Add `frontend/e2e/accessibility.spec.ts` to satisfy FR-017 by running axe on every in-scope journey page and relevant interactive state; fail on any serious or critical finding and retain route-specific reports. Verified by `npm run e2e -- e2e/accessibility.spec.ts`: 2 passed; 35 axe scans reported zero violations, with route/state reports attached to the Playwright run.
- [x] T042 Record FR-017 keyboard/focus, payment-tab keyboard pattern, dark-theme contrast, 24-by-24 target-size, address autocomplete, and 320 CSS px reflow results in `specs/009-frontend-shopping/quickstart.md`; report every page/state checked and any unresolved limitation. Verified by the same 2-test accessibility run: 27 responsive states at 320 CSS px had no overflow or undersized targets; all measured text/control contrast ratios exceeded their thresholds, all 9 autocomplete values matched, and keyboard focus checks passed. State-by-state results are in [quickstart.md](./quickstart.md#current-validation-status).
- [x] T043 Add privacy/session regression coverage in `frontend/e2e/privacy-session.spec.ts` for member A/B isolation, account change, late responses, session expiry, and inspection of URLs, browser storage, and application logs for prohibited FR-018 values. Verified by `npm run e2e -- e2e/catalog-shopping.spec.ts e2e/privacy-session.spec.ts`: 10 passed, including all 3 privacy journeys; the full `npm run e2e` regression also passed 26 tests.
- [x] T044 Run the complete backend regression suite from `backend/` with `.\mvnw.cmd -B -ntp verify` against isolated PostgreSQL 18 test data per FR-019; inventory all in-repository consumers of the changed `BookDetail` contract and verify strict consumer/schema compatibility, format-ID mapping/cart acceptance, visibility, and idempotency before enabling the UI; record the consumers checked, exact commands, and results in `specs/009-frontend-shopping/research.md`, `specs/009-frontend-shopping/tasks.md`, and `specs/009-frontend-shopping/quickstart.md`. Verified full backend suite with `.\mvnw.cmd -B -ntp -o clean verify`: 589 tests, 0 failures/errors/skips; focused contract/format/cart suite with `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test`: 44 tests, 0 failures/errors/skips. Consumer inventory and strict-schema evidence are recorded under T050.
- [x] T045 Run `npm ci`, `npm run api:types`, `npm run typecheck`, `npm run lint`, `npm run test -- --run`, `npm run build`, `npm run e2e`, and `npm audit` from `frontend/`; fix in-scope failures and record exact commands/results and unrun checks in `specs/009-frontend-shopping/tasks.md` and `specs/009-frontend-shopping/quickstart.md`. Verified: install succeeded (313 packages; 314 audited), generated types had no drift, typecheck/lint/build passed, unit tests 35/35, E2E 7/7, and audit found 0 vulnerabilities; results are in [quickstart.md](./quickstart.md#current-validation-status).

## Phase 9: Convergence

- [x] T046 Add provider tests that switch between member identities and verify private-query cancellation, cache clearing, and stale-response isolation in `frontend/src/app/providers.test.tsx` and `frontend/src/shared/api/queryClient.ts` per T006, FR-004 (partial). Verified by `npm run test -- --run`: 35 tests passed, including the member A-to-B and late-response case.
- [x] T047 Add recovery-store tests for unsupported versions and malformed operations, identical same-key replay, and storage read failures in `frontend/src/shared/api/recovery.test.ts` per T007, FR-018 (partial). Verified by `npm run test -- --run`: 35 tests passed.
- [x] T048 Run `npm ci` and `npm audit` from `frontend/`, investigate any dependency findings, and record exact results in `specs/009-frontend-shopping/quickstart.md` per T001, T045, plan: dependency provenance (partial). `npm ci` succeeded (313 packages; 314 audited); `npm audit` found 0 vulnerabilities.
- [x] T049 Complete and record keyboard/focus, contrast, target-size, and 320 CSS-pixel reflow measurements for the initial US1 home, catalog, product-detail, and not-found views in `specs/009-frontend-shopping/quickstart.md` per US1/AC1–AC5, FR-017, SC-005, and the initial T042 subset. Verified with the instrumented Playwright browser procedure; cross-story coverage is recorded under T042.
- [x] T050 Inventory in-repository `BookDetail` consumers and verify strict-schema compatibility for required `BookFormat.id`; record consumers and exact commands/results in `specs/009-frontend-shopping/research.md` and `specs/009-frontend-shopping/quickstart.md` per FR-019, plan: format identifier and compatibility, T044 (partial). Verified: no generated schema drift, all typed consumers compile, and the focused backend contract/cart suite passes 44 tests.

## Phase 10: Convergence

- [x] T051 Add a browser journey in `frontend/e2e/auth-session.spec.ts` for signing in with a guest basket whose server-merged quantity is unavailable; assert the exact returned quantity remains visible and can be corrected or removed without client-side capping or discarding per US2/AC3, FR-006 and FR-007 (partial). Verified: the member quantity 8 plus guest quantity 8 remains 16 against stock 12 after reload, then corrects to 12; `npm run e2e -- e2e/auth-session.spec.ts e2e/checkout-payment.spec.ts` passed 9 tests.
- [x] T052 Add a browser journey in `frontend/e2e/checkout-payment.spec.ts` that expires the member session during checkout; assert private quote/address state is cleared, no stale order or payment is submitted, and current terms require fresh explicit acceptance after re-authentication per US2/AC5, US4/AC2 and SC-003 (partial). Verified by the same focused E2E command: 9 tests passed; the expired order POST returns 401, no payment POST occurs, recovery data is cleared, and a fresh quote/unchecked consent is required after sign-in.
- [x] T053 Reconcile the implementation authorization status in `specs/009-frontend-shopping/spec.md` with the later authorization records in `plan.md` and `tasks.md` per plan: approval boundary (partial). The spec now records bounded implementation authorization through T051–T053 and explicitly leaves publication/deployment unauthorized.

## Phase 11: Convergence

- [x] T054 Replace T051's dependency on the mutable Lantern Archive inventory with a dedicated run-owned low-stock book/format fixture in `frontend/e2e/environment.ps1` and `frontend/e2e/fixtures.ts`, then rerun and record the full browser regression per US2/AC3 and SC-006 (partial). The original full run failed because earlier checkout journeys reduced Lantern Archive stock; account setup also hit the existing per-IP authentication throttles. The final implementation uses isolated stock, reuses run-scoped worker members across auth/cart journeys, and clears shared basket state without changing production throttles. An intermediate full rerun passed 27/28; the remaining failure exposed an ebook left in the shared basket by the address/quote journey, which now cleans up. Verified: focused T051 passed 1/1; `npm run e2e -- e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts` passed 4/4; final `npm run e2e` passed 28/28 (3.2m), with no 429 and the isolated backend/database removed by teardown. `npx eslint e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts e2e/fixtures.ts`, `npm run typecheck`, and `git diff --check` passed.
