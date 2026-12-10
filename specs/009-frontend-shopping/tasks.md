# Tasks: Customer Shopping UI (F-009 MVP)

**Input**: Approved design documents in `specs/009-frontend-shopping/`

**Plan approval**: Approved 2026-12-08 for task generation. Implementation required task review, cross-artifact analysis, and separate authorization; the later MVP authorization is recorded below and in [plan.md](./plan.md).

**Dependency adjustment**: User approved TypeScript 5.9.3 on 2026-12-08 after peer metadata showed the selected `openapi-typescript@7.13.0` excludes TypeScript 6; the React/Vite/OpenAPI architecture is unchanged.

**Initial MVP implementation authorization**: The user delegated scope selection with “do what you feel is good for the project.” The initial implementation scope was Setup, Foundation and US1.

**Additional US2 authorization**: After a separate review gate, the user approved implementation of T020–T023 only. US3–US5 and T041–T043 remain outside this authorization.

**Additional US3 authorization**: After review of the US3 requirements, existing API contracts, task analysis and backend baseline, the user approved implementation of T024–T030 only. US4–US5 and T041–T043 remain outside this authorization.

**Additional US4 authorization**: After review of US4 acceptance criteria, T031–T035 task coverage, existing order/payment contracts and the current frontend baseline, the user approved implementation of T031–T035 only on 2026-12-09. US5, T041–T043, publication and deployment remain outside this authorization.

**Approved US4 recovery adjustment**: For a bodyless zero-payable payment, the user approved the minimal `notRequired: true` recovery variant in the member-scoped payment record. It stores only the operation key and order ID, preserving same-key retry without inventing a payment method, outcome or token; see [data-model.md](./data-model.md).

**Additional US5 authorization**: After review of the order-flow requirements and T036–T040 coverage, the user approved implementation of T036–T040 only. T041–T043, publication and deployment remain outside this authorization.

**Additional cross-cutting authorization**: The user directed execution of the next planned requirement set; this authorizes T041–T043 only. Publication, deployment and work beyond these tasks remain unauthorized.

**Additional convergence authorization**: After reviewing the convergence findings, the user approved T051–T054. Publication and deployment remain unauthorized.

**Organization**: Tasks are grouped by approved user story. Automated and manual verification tasks are included because the specification defines measurable browser, accessibility, privacy, and regression outcomes.

**Task format**: `- [ ] Tnnn [P?] [USn?] Description with exact file path(s)`.

## Phase 1: Setup

**Purpose**: Establish the frontend package, build, type-generation, lint, and test toolchain.

- [X] T001 Create `frontend/package.json` and `frontend/package-lock.json` with the approved React/TypeScript/Vite, router, query, OpenAPI, unit-test, browser-test, and accessibility dependencies; use TypeScript 5.9.3 to satisfy `openapi-typescript@7.13.0`'s `^5.x` peer range, verify all other package names/peer ranges before pinning, set `engines.node` to `>=22.23.5`, and define `dev`, `build`, `typecheck`, `lint`, `test`, `api:types`, and `e2e` scripts.
- [X] T002 Configure strict TypeScript and a local-only Vite proxy in `frontend/vite.config.ts`, `frontend/tsconfig.json`, `frontend/tsconfig.app.json`, `frontend/src/vite-env.d.ts`, and `frontend/index.html`; bind to localhost, use port 5173 with strict-port behavior, proxy `/api` to `http://localhost:8080`, and do not enable wildcard hosts.
- [X] T003 [P] Configure ESLint, Vitest/Testing Library/MSW, and Playwright in `frontend/eslint.config.js`, `frontend/vitest.config.ts`, `frontend/playwright.config.ts`, `frontend/src/test/setup.ts`, and `frontend/src/test/server.ts`; make unhandled MSW requests fail and keep browser tests on isolated data.
- [X] T004 [P] Generate `frontend/src/shared/api/schema.d.ts` from `api/openapi.yaml` with the `api:types` script; commit generated output and ensure it contains no handwritten or duplicated API schema definitions.
  - Note (2026-12-09): generated and regenerated with `npm run api:types` (exit 0; `npm run typecheck` exit 0 afterwards). Committed locally with the F-009 US1 commit at the user's request; not pushed.
- [X] T005 Configure deterministic browser-test bootstrap and fixtures in `frontend/e2e/environment.ps1`, `frontend/e2e/fixtures.ts`, `frontend/e2e/global-setup.ts`, `frontend/e2e/global-teardown.ts`, and `frontend/playwright.config.ts`; start the backend only against a fresh run-owned disposable PostgreSQL 18 instance provisioned with the repository-supported Podman workflow, apply normal migrations, create unique member identities per run, fail closed for any shared/personal database target, always stop the backend and drop the database, and record exact setup/teardown commands in `specs/009-frontend-shopping/quickstart.md`.

## Phase 2: Foundational

**Purpose**: Shared API/session/state/accessibility foundations required by every story.

**Blocking**: Complete this phase before beginning any user-story implementation.

- [X] T006 [P] Add shared API and session tests in `frontend/src/shared/api/client.test.ts`, `frontend/src/shared/api/csrf.test.ts`, and `frontend/src/app/providers.test.tsx` for same-origin session credentials, CSRF bootstrap/header behavior, abort propagation, typed Problem Details, session bootstrap, cache clearing, and stale-response isolation.
- [X] T007 [P] Add recovery-store tests in `frontend/src/shared/api/recovery.test.ts` for versioned schema validation, member scoping, same-key retrieval, cleanup on logout/expiry/account change, and storage read/write failures; assert no password, session/CSRF value, payment token, or private response body is persisted.
- [X] T008 Implement the shared typed request/error layer in `frontend/src/shared/api/client.ts`, `frontend/src/shared/api/csrf.ts`, and `frontend/src/shared/api/errors.ts`; use generated OpenAPI types, server session cookies, CSRF cookie/header pairing for unsafe requests, abort signals, and explicit error propagation without success-shaped fallbacks.
- [X] T009 Implement session bootstrap and identity-aware query lifecycle in `frontend/src/app/providers.tsx`, `frontend/src/features/auth/api/session.ts`, and `frontend/src/shared/api/queryClient.ts`; load the current member from the server, cancel in-flight private queries, clear the cache before identity changes, and never repeat the server-side guest-basket transfer.
- [X] T010 Implement the minimal member-scoped recovery envelope in `frontend/src/shared/api/recovery.ts`; enforce `RecoveryStore.version: 1`, `memberId: UUID`, and `operations: RecoveryOperation[]`, validate `kind: "place-order" | "payment" | "buy-again"`, `key: UUID`, and each operation field (`reviewToken: 64-character server fingerprint`, `addressId?: UUID`, `orderId: UUID`, positive-payment `method: existing payment-method enum` and `mockOutcome: approved | declined | processing | unknown`, or zero-payable payment `notRequired: true` with no method/outcome), persist before writes, surface storage failures, and purge the owner's records when its session ends.
- [X] T011 Implement reusable loading/empty/error/field-feedback primitives and approved dark-theme tokens in `frontend/src/shared/ui/AsyncState.tsx`, `frontend/src/shared/ui/FieldError.tsx`, `frontend/src/shared/ui/ErrorBoundary.tsx`, and `frontend/src/styles/global.css`; use semantic controls, visible focus, and no raw HTML rendering.
- [X] T012 Assemble the root application and route shell in `frontend/src/main.tsx`, `frontend/src/app/App.tsx`, `frontend/src/app/router.tsx`, and `frontend/src/app/AppShell.tsx`; wire the query/session providers, shared error boundary, and feature-route slots.

## Phase 3: User Story 1 - Discover a book and choose its format (Priority: P1)

**Goal**: A visitor can discover public books, preserve search state, select the exact server-identified format, and add it to a guest basket.

**Independent Test**: Browse/search/filter/sort/page as a visitor, open a detail page, add a selected format and positive whole-number quantity, then verify the exact server format and returned basket line without signing in.

### Tests and contract

- [X] T013 [US1] Add the existing format UUID to `BookFormat` in `api/openapi.yaml` as required `id: string, format: uuid`, then regenerate `frontend/src/shared/api/schema.d.ts`; preserve `format`, `price`, schema closure, and all unrelated API fields.
- [X] T014 [P] [US1] Extend `backend/src/test/java/com/bookworm/catalog/CatalogueBookDetailIntegrationTest.java` to assert that each public detail format returns its real UUID and that UUID is accepted by the existing cart operation for the same format, while existing visibility, price, label, and stock-privacy behavior remains unchanged.
- [X] T015 [P] [US1] Add user-observable catalogue and product tests in `frontend/src/features/catalog/catalog.test.tsx` and `frontend/src/features/product/product-detail.test.tsx` for query-state navigation, empty/unavailable/optional values, restricted detail, exact format selection, quantity validation, and server-returned cart feedback.

### Implementation

- [X] T016 [P] [US1] Add failing browser-journey assertions in `frontend/e2e/catalog-shopping.spec.ts` for public discovery, filters, detail/back state retention, restricted/missing parity, and a guest add-to-cart request using the exact format UUID from the API.
- [X] T017 [US1] Expose the existing format UUID through `backend/src/main/java/com/bookworm/catalog/book/BookDetailRepository.java`, `backend/src/main/java/com/bookworm/catalog/book/BookDetailData.java`, and `backend/src/main/java/com/bookworm/catalog/book/BookDetailService.java`; keep the read projection, visibility filtering, and all prior response semantics intact.
- [X] T018 [US1] Implement home, search, filters, sorting, pagination, curated sections, and related-book navigation in `frontend/src/features/catalog/catalogApi.ts`, `frontend/src/features/catalog/HomePage.tsx`, `frontend/src/features/catalog/CatalogPage.tsx`, `frontend/src/features/catalog/catalog.css`, and the catalog route in `frontend/src/app/router.tsx`; encode only supported public search state in the URL.
- [X] T019 [US1] Implement accessible product detail, format/quantity selection, and guest add-to-basket in `frontend/src/features/product/ProductDetailPage.tsx`, `frontend/src/features/product/FormatSelector.tsx`, `frontend/src/features/product/productApi.ts`, `frontend/src/features/cart/cartApi.ts`, `frontend/src/features/cart/index.ts`, and the detail route in `frontend/src/app/router.tsx`; send the selected server-supplied format UUID and accepted positive whole-number quantity to the existing cart operation through the cart feature's public export, then render its returned basket line and price without fabricating data.

## Phase 4: User Story 2 - Sign in and maintain a private shopping session (Priority: P1)

**Goal**: Visitors can register/sign in, members can sign out, and private views follow the server session without repeating basket transfer.

**Independent Test**: Register, sign in with a guest basket, reload, sign out, then sign in as another member; verify the server identity and transferred basket and confirm that prior-member data never reappears.

### Tests

- [X] T020 [P] [US2] Add authentication interaction tests in `frontend/src/features/auth/auth.test.tsx` for registration versus sign-in, username/password input preservation, generic failures/throttling, accessible field feedback, and no false success. Verified: all 4 auth interaction tests pass, including duplicate-registration feedback without username disclosure.

### Implementation

- [X] T021 [P] [US2] Add browser-journey assertions in `frontend/e2e/auth-session.spec.ts` for registration/sign-in/sign-out/reload/session expiry/account switching, one server-side guest basket transfer, and isolation from late responses and browser Back navigation. Verified: the focused auth journeys pass 2/2; the full browser suite passes 9/9 with the run-owned database and backend cleaned up.
- [X] T022 [US2] Implement registration and sign-in API/forms in `frontend/src/features/auth/api/auth.ts`, `frontend/src/features/auth/RegisterPage.tsx`, `frontend/src/features/auth/SignInPage.tsx`, and `frontend/src/features/auth/AuthForm.tsx`; use existing endpoints, CSRF protection, generic server errors, and transient password memory only.
- [X] T023 [US2] Wire sign-in, server basket-transfer refresh, sign-out, session-expiry prompting, and account-switch cleanup in `frontend/src/features/auth/sessionActions.ts`, `frontend/src/app/AppShell.tsx`, `frontend/src/app/router.tsx`, `frontend/src/app/providers.tsx`, `frontend/src/app/sessionContext.ts`, `frontend/src/shared/api/client.ts`, `frontend/src/shared/api/errors.ts`, and `frontend/src/features/cart/index.ts`; do not implement a second basket merge and clear private query/recovery state when the owning session ends. Verified protected-request expiry signaling, prompt and private-query cleanup in focused tests.

## Phase 5: User Story 3 - Manage the basket and delivery addresses (Priority: P1)

**Goal**: Guests and members can manage their server-owned basket; members can preview benefits and manage owned addresses; checkout review handles physical and digital-only baskets.

**Independent Test**: Edit/remove basket lines, verify the returned count and complete server summary, apply/remove benefits, create/edit/delete/set-default an address, and obtain a physical or digital-only quote without placing an order.

### Tests

- [X] T024 [P] [US3] Add basket and benefit interaction tests in `frontend/src/features/cart/cart.test.tsx` and `frontend/src/features/cart/benefits.test.tsx` for empty/loading/error states, quantity corrections, unavailable lines, server totals, member-only benefits, and guest prompts. Verified with `npm run test -- --run`: basket and benefit cases pass as part of 56/56 frontend tests.
- [X] T025 [P] [US3] Add address and quote tests in `frontend/src/features/cart/address.test.tsx` and `frontend/src/features/cart/checkout-quote.test.tsx` for owned-address CRUD/default selection, field-associated validation, physical delivery requirements, digital-only no-address behavior, and approximate delivery estimates. Verified with `npm run test -- --run`: address and quote cases pass as part of 56/56 frontend tests; a focused member-switch form-reset regression passes 3/3 with `npm run test -- --run src/features/cart/address.test.tsx`.

### Implementation

- [X] T026 [P] [US3] Add failing browser-journey assertions in `frontend/e2e/cart-addresses.spec.ts` for guest/member basket edits and benefits, address CRUD/default behavior, server totals, unavailable-line correction, and physical-versus-digital checkout requirements. Verified by `npm run e2e`: the US3 journey passed as part of 10/10 browser tests against the isolated backend/database, which were torn down after the run.
- [X] T027 [US3] Extend the existing add-to-basket operation in `frontend/src/features/cart/cartApi.ts` and its public exports in `frontend/src/features/cart/index.ts` with guest/member basket queries and line mutations; implement the cart view in `frontend/src/features/cart/CartPage.tsx`, `frontend/src/features/cart/CartLine.tsx`, `frontend/src/features/cart/CartSummary.tsx`, and the cart route in `frontend/src/app/router.tsx`; reuse rather than duplicate US1's add operation, enforce a positive whole-number quantity within API limits, and render only returned count, availability, and monetary breakdown. Verified by `npm run typecheck`, `npm run lint`, `npm run build`, `npm run test -- --run` (56/56), and the full browser suite (10/10).
- [X] T028 [US3] Implement coupon and points preview mutations in `frontend/src/features/cart/benefitsApi.ts` and `frontend/src/features/cart/BenefitsPanel.tsx`; show server-returned eligibility/savings and invalidate the basket query without claiming preview is redemption. Verified by the benefit interaction tests and real-API browser journey; full frontend tests 56/56 and browser suite 10/10 passed.
- [X] T029 [US3] Implement member address list/create/edit/delete/default flows in `frontend/src/features/cart/addressApi.ts`, `frontend/src/features/cart/AddressBook.tsx`, and `frontend/src/features/cart/AddressForm.tsx`; use only current-member addresses and transient form values with appropriate autocomplete attributes. Verified CRUD/default/field-error and member-switch form-reset tests; full frontend tests 56/56 and browser suite 10/10 passed.
- [X] T030 [US3] Implement checkout quote and delivery-address selection in `frontend/src/features/cart/CheckoutQuote.tsx`, `frontend/src/features/cart/DeliveryAddressSelector.tsx`, and the checkout route in `frontend/src/app/router.tsx`; require an owned address only for physical formats and display the latest server terms without client recalculation. Verified physical quote with selected address, digital quote without `addressId`, and optional approximate estimate behavior in unit/browser tests; full frontend tests 56/56 and browser suite 10/10 passed.

## Phase 6: User Story 4 - Place an order and complete mock payment (Priority: P1)

**Goal**: Members explicitly accept current checkout terms, submit one idempotent order, and see an accurate simulated payment result without real credentials.

**Independent Test**: Complete physical, digital-only, and zero-payable journeys; reject stale terms; interrupt/reload placement and payment; verify one result per intended action and no false confirmation for unresolved/declined/compensation outcomes.

### Tests

- [X] T031 [P] [US4] Add checkout/payment tests in `frontend/src/features/cart/checkout-placement.test.tsx` and `frontend/src/features/payment/payment-flow.test.tsx` for fresh confirmation after stale review, same-key reload/retry, all mock outcomes, zero-payable skip, and no real credential fields. Verified by `npm run test -- --run`: 71 tests passed across 13 files, including the US4 placement, payment, and recovery cases.

### Implementation

- [X] T032 [P] [US4] Add failing browser-journey assertions in `frontend/e2e/checkout-payment.spec.ts` for physical/digital/zero-payable purchase journeys, stale-review reconfirmation, repeated-click/interrupted-response/reload recovery for placement and payment, and assertions that unresolved outcomes never appear successful. Verified: focused checkout journeys passed 5/5; full `npm run e2e` passed 15/15, with the run-owned backend and database removed. The suite registers one member and signs in for each journey so the production per-peer registration limit remains enabled.
- [X] T033 [US4] Implement idempotent order placement in `frontend/src/features/cart/placeOrder.ts` and `frontend/src/features/cart/PlaceOrderAction.tsx`; persist a `key: UUID`, `reviewToken: 64-character server fingerprint`, and `addressId?: UUID` before sending, replay the identical request after interruption, and require a fresh quote/confirmation after stale rejection. Verified by placement interaction tests and browser journeys for duplicate activation, same-key interruption/reload recovery, and fresh consent after stale terms.
- [X] T034 [P] [US4] Implement the simulated payment API and accessible method/outcome tabs in `frontend/src/features/payment/paymentApi.ts`, `frontend/src/features/payment/PaymentPage.tsx`, `frontend/src/features/payment/PaymentMethods.tsx`, and the payment route in `frontend/src/app/router.tsx`; use the existing payment-method enum and `mockOutcome: approved | declined | processing | unknown`, map outcomes to transient mock tokens, persist only outcome/method/key, and collect no payment credentials. Verified by interaction tests for keyboard-operable tabs, transient tokens, all mock outcomes, and absence of credential fields; browser tests cover successful, processing, and zero-payable outcomes.
- [X] T035 [US4] Implement authoritative payment/confirmation states in `frontend/src/features/payment/PaymentResult.tsx` and `frontend/src/features/orders/OrderConfirmation.tsx`; distinguish successful, declined, processing/unknown, expired, not-required, and compensation states and expose only a same-key recovery action while unresolved. Verified by payment-result tests for success, decline, processing, expiry, compensation, and not-required responses; unresolved results do not show confirmation.

## Phase 7: User Story 5 - Review orders and buy again (Priority: P2)

**Goal**: Members can inspect their own paginated orders, resume only eligible pending payments, and restore an order's lines to the current basket at current terms.

**Independent Test**: Read newest-first history and stored order/status snapshots, attempt eligible and ineligible payment resumption, then Buy Again and verify current basket contents with no copied benefits/address or new order/payment.

### Tests

- [X] T036 [P] [US5] Add order-history and Buy Again tests in `frontend/src/features/orders/orders.test.tsx` and `frontend/src/features/orders/buy-again.test.tsx` for loading, empty, owner-only/not-found, unavailable-service/error states, pagination, stored snapshots/status history, payment eligibility, all-or-nothing failures, and interrupted same-key replay. Verified by `npm run test -- --run`: 83 tests passed across 15 files, including all 12 focused US5 component tests.

### Implementation

- [X] T037 [P] [US5] Add failing browser-journey assertions in `frontend/e2e/orders-buy-again.spec.ts` for loading/empty states, owner-only not-found behavior, unavailable-service recovery, paginated history, stored order/status details, eligible/ineligible payment resume, current-term Buy Again, unavailable-line atomicity, interrupted replay, and no order/payment creation. Verified by `npm run e2e -- e2e/orders-buy-again.spec.ts`: 6 journeys passed.
- [X] T038 [US5] Implement paginated history and order detail/status history in `frontend/src/features/orders/ordersApi.ts`, `frontend/src/features/orders/OrderHistoryPage.tsx`, `frontend/src/features/orders/OrderDetailPage.tsx`, `frontend/src/features/orders/StatusHistory.tsx`, and the order routes in `frontend/src/app/router.tsx`; render only owner-authorized server data and preserve existing F-007 status values. Verified by the order-history component and browser journeys.
- [X] T039 [US5] Implement eligible pending-payment resumption in `frontend/src/features/orders/PendingPaymentAction.tsx`; refresh owner-authorized order status first, allow only server-eligible actions, and reuse the existing payment recovery flow without creating a new attempt automatically. Verified by component and browser tests for eligible/ineligible statuses and no automatic payment submission.
- [X] T040 [P] [US5] Implement same-key Buy Again and all-or-nothing feedback in `frontend/src/features/orders/buyAgainApi.ts` and `frontend/src/features/orders/BuyAgainButton.tsx`; retain only `orderId: UUID` and `key: UUID` until reconciled and render the returned current basket without copying address, coupon, points, or payment. Verified by same-key replay, unavailable-line feedback, and returned-current-basket component/browser cases.

## Phase 8: Polish and Cross-Cutting Verification

**Purpose**: Complete security/privacy, accessibility, preserved behavior, and actual validation evidence for the entire approved scope.

- [X] T041 [P] Add `frontend/e2e/accessibility.spec.ts` to satisfy FR-017 by running axe on every in-scope journey page and relevant interactive state; fail on any serious or critical finding and retain route-specific reports. Verified by `npm run e2e -- e2e/accessibility.spec.ts`: 2 passed; 35 axe scans reported zero violations, with route/state reports attached to the Playwright run.
- [X] T042 Record FR-017 keyboard/focus, payment-tab keyboard pattern, dark-theme contrast, 24-by-24 target-size, address autocomplete, and 320 CSS px reflow results in `specs/009-frontend-shopping/quickstart.md`; report every page/state checked and any unresolved limitation. Verified by the same 2-test accessibility run: 27 responsive states at 320 CSS px had no overflow or undersized targets; all measured text/control contrast ratios exceeded their thresholds, all 9 autocomplete values matched, and keyboard focus checks passed. State-by-state results are in [quickstart.md](./quickstart.md#current-validation-status).
- [X] T043 Add privacy/session regression coverage in `frontend/e2e/privacy-session.spec.ts` for member A/B isolation, account change, late responses, session expiry, and inspection of URLs, browser storage, and application logs for prohibited FR-018 values. Verified by `npm run e2e -- e2e/catalog-shopping.spec.ts e2e/privacy-session.spec.ts`: 10 passed, including all 3 privacy journeys; the full `npm run e2e` regression also passed 26 tests.
- [X] T044 Run the complete backend regression suite from `backend/` with `.\mvnw.cmd -B -ntp verify` against isolated PostgreSQL 18 test data per FR-019; inventory all in-repository consumers of the changed `BookDetail` contract and verify strict consumer/schema compatibility, format-ID mapping/cart acceptance, visibility, and idempotency before enabling the UI; record the consumers checked, exact commands, and results in `specs/009-frontend-shopping/research.md`, `specs/009-frontend-shopping/tasks.md`, and `specs/009-frontend-shopping/quickstart.md`. Verified full backend suite with `.\mvnw.cmd -B -ntp -o clean verify`: 589 tests, 0 failures/errors/skips; focused contract/format/cart suite with `.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test`: 44 tests, 0 failures/errors/skips. Consumer inventory and strict-schema evidence are recorded under T050.
- [X] T045 Run `npm ci`, `npm run api:types`, `npm run typecheck`, `npm run lint`, `npm run test -- --run`, `npm run build`, `npm run e2e`, and `npm audit` from `frontend/`; fix in-scope failures and record exact commands/results and unrun checks in `specs/009-frontend-shopping/tasks.md` and `specs/009-frontend-shopping/quickstart.md`. Verified: install succeeded (313 packages; 314 audited), generated types had no drift, typecheck/lint/build passed, unit tests 35/35, E2E 7/7, and audit found 0 vulnerabilities; results are in [quickstart.md](./quickstart.md#current-validation-status).

## Dependencies and Execution Order

### Phase dependencies

- **Phase 1 Setup**: No prior feature dependency.
- **Phase 2 Foundational**: Requires setup; blocks all user stories.
- **US1 and US2**: Both require Phase 2 and can proceed independently/in parallel.
- **US3**: Requires US1's exact format identity/add-to-cart contract and US2's session behavior.
- **US4**: Requires US2 authentication and US3 basket/benefit/address/quote behavior.
- **US5**: Requires US2 ownership/session behavior, US3 basket operations, and US4 payment recovery.
- **Phase 8 Polish**: Requires all in-scope stories and their test tasks.

### Story completion order

```text
Setup -> Foundational -> (US1 || US2) -> US3 -> US4 -> US5 -> Polish
```

The stories are not all independent: US3 depends on catalogue format identity and member session; US4 depends on the reviewed basket/address/quote; US5 reuses the established payment and cart recovery flows.

### Parallel execution examples

After Phase 2, US1 and US2 can be assigned independently. In US1, run the backend test (`T014`), frontend interaction tests (`T015`), and browser-journey test authoring (`T016`) in parallel after the contract/type update (`T013`); implementation follows those tests. In US2, author interaction tests (`T020`) and browser-journey tests (`T021`) in parallel before implementing the forms/session wiring. In US3, basket/benefit tests (`T024`), address/quote tests (`T025`), and the browser-journey test (`T026`) can be authored in parallel; after tests, cart UI (`T027`) and address UI (`T029`) use distinct files, while benefits (`T028`) and quote (`T030`) follow their data dependencies. In US4, author unit tests (`T031`) and browser tests (`T032`) in parallel, then implement order placement (`T033`) and payment UI (`T034`) in separate feature files before connecting the result view (`T035`). In US5, author feature tests (`T036`) and browser tests (`T037`) in parallel; order history (`T038`) and Buy Again (`T040`) can use distinct feature files, while payment resumption (`T039`) follows the order detail flow. Do not parallelize tasks that edit the same file or depend on an incomplete contract, shared API, or earlier story.

## Verification Table

Update each result cell only after running the named test/manual procedure; include exact command, outcome, and evidence link or artifact. US1, T046–T050 convergence, authorized US2 T020–T023, US3 T024–T030, approved US4 T031–T035, approved US5 T036–T040, authorized cross-cutting T041–T043 and approved convergence T051–T054 results are recorded. From `frontend/`, `npm run test -- --run` previously passed 83 tests; the latest full `npm run e2e` regression passed 28 journeys. Detailed evidence is recorded in [quickstart.md](./quickstart.md#current-validation-status).

| Acceptance target | Tasks | Test assertion / manual procedure | Actual result / evidence |
|---|---|---|---|
| US1/AC1 — search, filters, sort, pagination, preserved return state (FR-001) | T015, T016, T018 | Assert query parameters drive visible results and are restored after detail/back navigation. | **Pass.** Vitest `catalog.test.tsx` › "encodes filters, sort and paging in the URL and restores them when returning from a book", "drops unsupported or invalid link values and says so", "rejects an inverted price range before searching". E2E `catalog-shopping.spec.ts` › "filters are kept in the URL and restored after viewing a book" (real API: request and URL parameters, publisher on every card, "Back to results" restores URL and form values, axe clean). |
| US1/AC2 — curated sections and related books are not personalized-history recommendations (FR-001, FR-003) | T015, T016, T018, T019 | Verify curated home labels/related links and accessible detail navigation. | **Pass.** Vitest "shows curated sections without presenting recommendations as personal and opens a book", "shows related books and opens them", "states when no related books are listed". E2E "home shows curated sections and is accessible" and "shows curated facts and is accessible" (axe tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa`: zero violations). |
| US1/AC3 — exact selected format and accepted positive quantity (FR-002) | T013–T017, T019 | Verify response UUID matches cart path/body and returned basket line; no hardcoded ID. | **Pass.** Maven `CatalogueBookDetailIntegrationTest` › each Lantern Archive format UUID maps to its code and is accepted by `PUT /api/v1/cart/items/{id}` as that format. Vitest "sends the selected server format UUID with a validated whole-number quantity and shows the returned line", "shows the current basket quantity and replaces it rather than adding blindly", "refuses to describe a line the server did not return". E2E "adds the exact server-supplied format with the entered quantity": the PAPERBACK ID is read from the detail response; PUT path uses it, body `{quantity:2}`, `x-xsrf-token` present, status 200, returned line quantity 2, status message matches returned `itemCount`, reload shows "Currently in basket: 2". |
| US1/AC4 — absent optional values, unavailable product and empty search (FR-003, FR-016) | T015, T016, T018 | Assert explicit unavailable/empty states and no fabricated rating, delivery promise, stock count or product. | **Pass.** Vitest "identifies absent optional values as unavailable instead of zero", "shows an explicit empty state when nothing matches", "shows unavailable books and missing authors without inventing stock or names", "shows an unavailable book without an add action", "reports a stock rejection without claiming success". E2E "an unavailable book cannot be added to the basket". |
| US1/AC5 — restricted/missing book parity (FR-004) | T014–T019, T043 | Open inaccessible and missing links, including previously cached detail; assert same not-found view and no disclosure. | **Pass for tested scope.** Vitest "shows the same not-found experience for restricted, missing and malformed book links" and "conceals previously displayed details when the book stops being accessible". E2E "restricted and missing books are indistinguishable": an `ENTITLEMENT_ONLY` fixture (inserted and verified only in the run-owned database) and an unknown UUID both return 404 with identical `main` text, and the restricted title is absent from search. T043 additionally verifies member A's private order remains hidden from member B, including after a delayed response. |
| US2/AC1 — registration then explicit sign-in; email not a login/recovery identifier (FR-005) | T020–T023 | Register and sign in by username/password; assert registration alone does not establish a UI session. | **Pass.** `npm run test -- --run src/features/auth/auth.test.tsx`: 4 tests passed; registration sends optional email only as contact data, remains guest, and sign-in accepts username/password. `npm run e2e -- e2e/auth-session.spec.ts`: 2 passed, including registration, sign-in and reload. |
| US2/AC2 — safe invalid/duplicate/limited auth feedback (FR-005, FR-016) | T020–T023 | Verify accessible next-step errors, generic credential failure, no username enumeration and no false success. | **Pass.** Auth tests verify field-associated validation, generic invalid-credential and throttling feedback, and generic duplicate-registration feedback without exposing the username or showing success. |
| US2/AC3 — one server-side guest-basket transfer (FR-006) | T009, T020, T021, T023, T051 | Sign in with guest lines and assert returned merged basket, including unavailable lines, without a second transfer. | **Pass.** The original journey verifies the available line remains quantity 2 after reload without duplication. T051's browser journey merges member and guest quantities of 8 against stock 12; the server's unavailable quantity 16 remains visible after reload and can be corrected to 12. |
| US2/AC4 — reload/logout/account switch/late-response privacy (FR-004, FR-006, FR-018) | T006, T009, T010, T021, T023, T043, T046–T047 | Verify server identity, query-cache clearing, aborts, no Back-navigation leak, and owner-specific recovery cleanup. | **Pass for tested session/privacy behavior.** Browser journeys verify sign-out, Back, second-account identity, delayed-profile-response isolation, private-order isolation, and absence of prohibited values from URLs, storage and logs; provider/recovery tests verify abort/cache clearing and record validation/cleanup. |
| US2/AC5 — expired session removes private data and forces fresh review (FR-006, FR-010, FR-016) | T006, T009, T021, T023, T043, T052 | Expire session during shopping; assert private views clear, sign-in prompt appears and no stale checkout submits. | **Pass for the tested journeys.** T043 verifies private views and recovery data are cleared on expiry. T052 expires the session during checkout, confirms the old quote and consent are removed, the stale order request receives 401 and no payment is sent, then verifies a fresh quote and unchecked acceptance after sign-in; placement remains disabled until new acceptance. |
| US3/AC1 — basket quantity/removal, badge and server totals (FR-007) | T024, T026, T027, T030 | Compare UI item count and all monetary fields with API response after mutations. | **Pass.** `npm run test -- --run` (56/56) and `npm run e2e` (10/10). Tests compare returned item count and full totals, quantity correction, and removal against API state. |
| US3/AC2 — empty/error/availability corrections; no stock reservation (FR-007, FR-016) | T024, T026, T027, T030 | Exercise empty basket, invalid quantity and insufficient stock; assert distinct states and supported correction/removal. | **Pass for tested cases.** Unit tests cover empty/read-error/unavailable states; E2E receives HTTP 409 for excessive quantity, verifies the basket count is unchanged, then corrects/removes the line. No stock reservation is claimed. |
| US3/AC3 — benefit selection and eligibility preview (FR-008) | T024, T026, T028 | Verify returned selection/points/savings and rejection; guest sees sign-in prompt and preview is not described as redemption. | **Pass.** Unit tests cover guest prompts, server-returned coupon/points previews, ineligible outcomes, and API errors. E2E checks the guest prompt and an invalid coupon response without claiming eligibility or redemption. |
| US3/AC4 — member-owned address CRUD/default and field errors (FR-009, FR-016) | T025, T026, T029, T043 | Create/edit/delete/default address; assert field-associated validation and no foreign address selection/display. | **Pass for tested scope.** Unit/E2E tests cover create, edit, delete, default selection, field-associated validation, current-member API routes and resetting transient form data on member switch. T043 additionally verifies private address data is absent from inspected URLs, browser storage and logs. |
| US3/AC5 — physical address requirement and digital-only quote (FR-009, FR-010) | T025, T026, T029–T030 | Verify physical quote needs an owned address, digital quote does not, and delivery estimate is approximate. | **Pass.** Unit/E2E tests verify physical quote requests include the selected saved address, digital-only requests omit `addressId`, and an estimate is shown only when the server returns it marked approximate. |
| US4/AC1 — one confirmed order with server reference/items/amount (FR-010, FR-013) | T031–T035 | Complete successful mock payment and compare confirmation/history to server order response. | **Pass.** Full E2E (`npm run e2e`, 15/15) confirms the server-backed order, item, amount and confirmation for physical and digital purchases; zero-payable completes as not-required. |
| US4/AC2 — stale review demands current terms and fresh consent (FR-010, FR-016) | T031–T035, T052 | Change server terms between quote and placement; assert rejection, refreshed quote and explicit reconfirmation. | **Pass.** Existing tests reject a stale review, refresh the quote, clear acceptance, and require explicit reconfirmation. T052 additionally proves an expired checkout cannot reuse its prior acceptance after re-authentication. |
| US4/AC3 — repeated click/interrupted response/reload uses same intent (FR-011) | T007, T010, T031–T035 | Interrupt each protected write and reload; assert original idempotency key and zero duplicate order/payment. | **Pass.** Interaction tests verify one placement on repeated activation; placement and payment interaction/browser tests replay identical same-key instructions after interruption and reload, with one resulting order/payment. |
| US4/AC4 — declined/processing/expired/compensation not shown as success (FR-011, FR-013) | T031–T035 | Exercise each API status, same-key recovery while unresolved, and deliberate new key only after definitive decline. | **Pass for tested API states.** Payment-result tests cover declined, processing, expired, compensation-pending/compensated, and unknown outcomes; unresolved states do not show confirmation and offer status-check recovery only where appropriate. |
| US4/AC5 — clearly simulated methods, no real credentials; zero-payable skips payment (FR-012) | T031–T035 | Inspect fields and requests; verify only four mock methods/outcomes and no method/token for zero payable. | **Pass.** Interaction tests verify method/outcome tabs, no credential fields, transient mock tokens, and a bodyless zero-payable request with no method or outcome; browser journeys verify zero-payable checkout. |
| US5/AC1 — paginated owner-only history/snapshots/status history (FR-004, FR-014) | T036–T038, T043 | Verify newest-first pages, empty state, snapshots and cross-member denial. | **Pass for tested scope.** Component and browser tests cover empty/loading/error states, pagination, stored snapshots/statuses and indistinguishable 404 for a foreign order. T043 verifies the same owner boundary after account change and ignores a late member-A response. |
| US5/AC2 — resume only eligible pending payment (FR-013, FR-014) | T036–T039 | Exercise eligible, expired and confirmed orders; assert refresh/status eligibility before same-intent recovery and no new charge. | **Pass.** Component and browser tests verify a fresh order-status check, eligible pending-payment recovery, ineligible states and no automatic payment submission. |
| US5/AC3 — Buy Again uses current terms and creates no order/payment (FR-015) | T036, T037, T040 | Verify returned current basket, no copied address/benefits and no order/payment endpoint call. | **Pass for frontend flow.** Component/browser tests verify the returned current basket, same-key replay, no copied benefits/address, and no order/payment call. |
| US5/AC4 — unavailable Buy Again is atomic and interrupted result is reconciled (FR-011, FR-015, FR-016) | T036, T037, T040 | Force unavailable format and lost response; assert no partial addition, same-key retry, no duplicate and explicit feedback. | **Pass for client recovery and feedback.** Component/browser tests verify unavailable-line feedback, unchanged displayed basket, and same-key replay after an interrupted response. No backend code changed; backend Buy Again tests were not rerun in this slice. |
| SC-001 — physical, digital-only and zero-payable journeys produce one correct confirmed order | T005, T030–T035, T044 | Run three isolated browser journeys and compare server totals/order history. | **Pass for the approved US4 slice.** The full browser run passed physical, digital-only, and zero-payable checkout journeys against the isolated backend; server orders and payment/not-required results were verified. |
| SC-002 — all US1–US5 scenarios; correct format and Buy Again behavior | T005, T016, T021, T026, T032, T037, T044, T054 | Execute each listed story scenario and preserve API regression evidence. | **Pass for implemented journeys.** The latest full browser suite passed 28/28, including US1–US5, T051–T052 and cross-cutting checks; see [quickstart.md](./quickstart.md#current-validation-status). |
| SC-003 — no duplicate protected actions or false confirmations | T005, T032–T035, T037, T040, T052 | Count server submissions after retry/reload for placement, payment and Buy Again. | **Pass for tested flows.** US4 tests verify one placement/payment through same-key recovery and no false confirmation; US5 tests verify same-key Buy Again reconciliation with no duplicate order/payment creation. T052 counts one expired order request (401), zero payment requests, and no subsequent order until fresh consent is supplied. |
| SC-004 — no foreign data or prohibited stored/URL/log values | T005, T009, T010, T022–T023, T043, T046–T047 | Exercise guest/member A/member B and inspect browser storage, URLs and logs. | **Pass for tested privacy journeys.** T043 verifies member B receives the indistinguishable not-found view for member A's order after account change, a late member-A response is ignored, prohibited credentials/private address/order values are absent from inspected URLs, storage, console and isolated backend logs, and session expiry clears private views/recovery data. |
| SC-005 — accessibility and 320 CSS px behavior | T005, T011, T041, T042, T049 | Axe every in-scope page/state; keyboard/focus, contrast/target measurements and reflow checks. | **Pass for the instrumented scope.** T041 reported zero axe violations across 35 page/state scans. T042 checked 27 responsive states at 320 CSS px: no horizontal overflow or targets below 24×24; dark theme was active; text token ratios ranged from 9.41:1 to 16.30:1 and control ratios from 5.16:1 to 10.69:1. Skip-link focus, payment-tab keyboard behavior, visible focus, and all 9 autocomplete values passed; state-by-state evidence is in [quickstart.md](./quickstart.md#current-validation-status). |
| SC-006 — full selected regression suite and preserved behavior linked to evidence | T005, T014, T041–T045, T050, T054 | Run backend/frontend suites; link format, visibility, session, CSRF, pricing, idempotency and error-state evidence. | **Pass for the selected regression scope.** The latest full browser suite passed 28/28 after T054; `npx eslint e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts e2e/fixtures.ts`, `npm run typecheck`, and `git diff --check` passed. Previously recorded full backend suite: `.\mvnw.cmd -B -ntp -o clean verify`, 589 tests, 0 failures/errors/skips; focused backend contract/format/cart suite 44/44; frontend unit tests 83/83; production build passed; `npm audit` found 0 vulnerabilities. The earlier failed browser run and its resolution are recorded under T054 and [quickstart.md](./quickstart.md#current-validation-status). |

## Implementation Strategy

### Suggested MVP

Deliver **User Story 1** first after Setup and Foundational phases: a public visitor can browse, search/filter, inspect a book, select the exact API-supplied format, and add it to a guest basket. Validate that increment independently before continuing. This is a delivery slice, not permission to stop before the remaining approved stories.

### Incremental delivery

1. Complete Setup and Foundational; verify generated API types, shared request/session behavior, and recovery-store invariants.
2. Deliver US1 and US2 independently after Foundation; test the backend format response before enabling its frontend consumer.
3. Deliver US3 after the catalog format and member session are ready.
4. Deliver US4 using current server review data and durable same-key recovery.
5. Deliver US5 using existing owner-authorized orders/cart/payment APIs.
6. Complete cross-story accessibility, privacy, regression and exact-result recording before reporting convergence.

### Task sizing and parallel execution

Tasks target specific source/test files and are bounded to one layer or acceptance cluster. Only `[P]` tasks use independent file sets and have no prerequisite task still incomplete. Work that edits a shared router, cache, API client or contract is intentionally sequential.

## Phase 9: Convergence

**Scope**: Close verification gaps in the initially authorized Setup, Foundation and US1 slice and the subsequently approved US2–US5 and cross-cutting T041–T043 tasks.

- [X] T046 Add provider tests that switch between member identities and verify private-query cancellation, cache clearing, and stale-response isolation in `frontend/src/app/providers.test.tsx` and `frontend/src/shared/api/queryClient.ts` per T006, FR-004 (partial). Verified by `npm run test -- --run`: 35 tests passed, including the member A-to-B and late-response case.
- [X] T047 Add recovery-store tests for unsupported versions and malformed operations, identical same-key replay, and storage read failures in `frontend/src/shared/api/recovery.test.ts` per T007, FR-018 (partial). Verified by `npm run test -- --run`: 35 tests passed.
- [X] T048 Run `npm ci` and `npm audit` from `frontend/`, investigate any dependency findings, and record exact results in `specs/009-frontend-shopping/quickstart.md` per T001, T045, plan: dependency provenance (partial). `npm ci` succeeded (313 packages; 314 audited); `npm audit` found 0 vulnerabilities.
- [X] T049 Complete and record keyboard/focus, contrast, target-size, and 320 CSS-pixel reflow measurements for the initial US1 home, catalog, product-detail, and not-found views in `specs/009-frontend-shopping/quickstart.md` per US1/AC1–AC5, FR-017, SC-005, and the initial T042 subset. Verified with the instrumented Playwright browser procedure; cross-story coverage is recorded under T042.
- [X] T050 Inventory in-repository `BookDetail` consumers and verify strict-schema compatibility for required `BookFormat.id`; record consumers and exact commands/results in `specs/009-frontend-shopping/research.md` and `specs/009-frontend-shopping/quickstart.md` per FR-019, plan: format identifier and compatibility, T044 (partial). Verified: no generated schema drift, all typed consumers compile, and the focused backend contract/cart suite passes 44 tests.

## Phase 10: Convergence

- [X] T051 Add a browser journey in `frontend/e2e/auth-session.spec.ts` for signing in with a guest basket whose server-merged quantity is unavailable; assert the exact returned quantity remains visible and can be corrected or removed without client-side capping or discarding per US2/AC3, FR-006 and FR-007 (partial). Verified: the member quantity 8 plus guest quantity 8 remains 16 against stock 12 after reload, then corrects to 12; `npm run e2e -- e2e/auth-session.spec.ts e2e/checkout-payment.spec.ts` passed 9 tests.
- [X] T052 Add a browser journey in `frontend/e2e/checkout-payment.spec.ts` that expires the member session during checkout; assert private quote/address state is cleared, no stale order or payment is submitted, and current terms require fresh explicit acceptance after re-authentication per US2/AC5, US4/AC2 and SC-003 (partial). Verified by the same focused E2E command: 9 tests passed; the expired order POST returns 401, no payment POST occurs, recovery data is cleared, and a fresh quote/unchecked consent is required after sign-in.
- [X] T053 Reconcile the implementation authorization status in `specs/009-frontend-shopping/spec.md` with the later authorization records in `plan.md` and `tasks.md` per plan: approval boundary (partial). The spec now records bounded implementation authorization through T051–T053 and explicitly leaves publication/deployment unauthorized.

## Phase 11: Convergence

- [X] T054 Replace T051's dependency on the mutable Lantern Archive inventory with a dedicated run-owned low-stock book/format fixture in `frontend/e2e/environment.ps1` and `frontend/e2e/fixtures.ts`, then rerun and record the full browser regression per US2/AC3 and SC-006 (partial). The original full run failed because earlier checkout journeys reduced Lantern Archive stock; account setup also hit the existing per-IP authentication throttles. The final implementation uses isolated stock, reuses run-scoped worker members across auth/cart journeys, and clears shared basket state without changing production throttles. An intermediate full rerun passed 27/28; the remaining failure exposed an ebook left in the shared basket by the address/quote journey, which now cleans up. Verified: focused T051 passed 1/1; `npm run e2e -- e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts` passed 4/4; final `npm run e2e` passed 28/28 (3.2m), with no 429 and the isolated backend/database removed by teardown. `npx eslint e2e/auth-session.spec.ts e2e/cart-addresses.spec.ts e2e/fixtures.ts`, `npm run typecheck`, and `git diff --check` passed.

## Final Acceptance Record

**Convergence**: 54/54 tasks (T001–T054) are complete. The 2026-12-09 convergence review after T054 found no remaining findings.

**Decision (2026-12-11)**: The user accepted F-009 at a separate final-acceptance gate (`accept_record_commit`) and confirmed Ravindra Yadav as the specification owner and the required reviewer. The decision authorizes one local F-009-only commit. Pushing, opening a pull request, publication and deployment are not authorized, and F-010 and F-011 are not accepted by this record.

**Isolated verification (2026-12-11)**: The F-009 file set (84 paths: frontend code and tests, these specifications, the README, and the architecture updates accepted on 2026-12-09) was checked out over commit `5537f10` in a separate git worktree. It excluded the later F-010 and F-011 changes, and every command below ran from that worktree's `frontend/`.

| Check | Command | Result |
|---|---|---|
| Clean install | `npm ci` | Passed; 313 packages added |
| Type check | `npm run typecheck` | Passed (exit 0) |
| Lint | `npm run lint` | Passed (exit 0) |
| Unit and component tests | `npm run test -- --run` | Passed: 15 files, 83 tests |
| Production build | `npm run build` | Passed (exit 0) |
| Full browser regression | `npm run e2e` | Passed: 28/28 (2.6m), 1 worker; the isolated backend and PostgreSQL container were removed by teardown |

**Build-environment observation**: The first isolated E2E attempt stopped before any test ran. The worktree's path had no spaces, and in that copy the backend OpenAPI generation produced 70 models with inline names (for example `PlaceOrder201Response`), which the controllers did not compile against. After the identical worktree was moved to a path containing spaces, a clean `mvnw -DskipTests package` produced the expected 53 models and the E2E run above passed. F-009 changes no backend source. The path dependence is recorded as a follow-up for investigation; it is outside F-009 scope.