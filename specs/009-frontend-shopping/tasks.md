# Tasks: Customer Shopping UI (F-009 MVP)

**Input**: Approved design documents in `specs/009-frontend-shopping/`

**Plan approval**: Approved 2026-12-08 for task generation. Implementation required task review, cross-artifact analysis, and separate authorization; the later MVP authorization is recorded below and in [plan.md](./plan.md).

**Dependency adjustment**: User approved TypeScript 5.9.3 on 2026-12-08 after peer metadata showed the selected `openapi-typescript@7.13.0` excludes TypeScript 6; the React/Vite/OpenAPI architecture is unchanged.

**MVP implementation authorization**: The user delegated scope selection with “do what you feel is good for the project.” The selected implementation scope is Setup, Foundation and US1 only; US2–US5 and polish remain out of scope.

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
- [X] T010 Implement the minimal member-scoped recovery envelope in `frontend/src/shared/api/recovery.ts`; enforce `RecoveryStore.version: 1`, `memberId: UUID`, and `operations: RecoveryOperation[]`, validate `kind: "place-order" | "payment" | "buy-again"`, `key: UUID`, and each operation field (`reviewToken: 64-character server fingerprint`, `addressId?: UUID`, `orderId: UUID`, `method: existing payment-method enum`, and `mockOutcome: approved | declined | processing | unknown`), persist before writes, surface storage failures, and purge the owner's records when its session ends.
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

- [ ] T020 [P] [US2] Add authentication interaction tests in `frontend/src/features/auth/auth.test.tsx` for registration versus sign-in, username/password input preservation, generic failures/throttling, accessible field feedback, and no false success.

### Implementation

- [ ] T021 [P] [US2] Add failing browser-journey assertions in `frontend/e2e/auth-session.spec.ts` for registration/sign-in/sign-out/reload/session expiry/account switching, one server-side guest basket transfer, and isolation from late responses and browser Back navigation.
- [ ] T022 [US2] Implement registration and sign-in API/forms in `frontend/src/features/auth/api/auth.ts`, `frontend/src/features/auth/RegisterPage.tsx`, `frontend/src/features/auth/SignInPage.tsx`, and `frontend/src/features/auth/AuthForm.tsx`; use existing endpoints, CSRF protection, generic server errors, and transient password memory only.
- [ ] T023 [US2] Wire sign-in, server basket-transfer refresh, sign-out, session-expiry prompting, and account-switch cleanup in `frontend/src/features/auth/sessionActions.ts`, `frontend/src/app/AppShell.tsx`, and `frontend/src/app/router.tsx`; do not implement a second basket merge and clear private query/recovery state when the owning session ends.

## Phase 5: User Story 3 - Manage the basket and delivery addresses (Priority: P1)

**Goal**: Guests and members can manage their server-owned basket; members can preview benefits and manage owned addresses; checkout review handles physical and digital-only baskets.

**Independent Test**: Edit/remove basket lines, verify the returned count and complete server summary, apply/remove benefits, create/edit/delete/set-default an address, and obtain a physical or digital-only quote without placing an order.

### Tests

- [ ] T024 [P] [US3] Add basket and benefit interaction tests in `frontend/src/features/cart/cart.test.tsx` and `frontend/src/features/cart/benefits.test.tsx` for empty/loading/error states, quantity corrections, unavailable lines, server totals, member-only benefits, and guest prompts.
- [ ] T025 [P] [US3] Add address and quote tests in `frontend/src/features/cart/address.test.tsx` and `frontend/src/features/cart/checkout-quote.test.tsx` for owned-address CRUD/default selection, field-associated validation, physical delivery requirements, digital-only no-address behavior, and approximate delivery estimates.

### Implementation

- [ ] T026 [P] [US3] Add failing browser-journey assertions in `frontend/e2e/cart-addresses.spec.ts` for guest/member basket edits and benefits, address CRUD/default behavior, server totals, unavailable-line correction, and physical-versus-digital checkout requirements.
- [ ] T027 [US3] Extend the existing add-to-basket operation in `frontend/src/features/cart/cartApi.ts` and its public exports in `frontend/src/features/cart/index.ts` with guest/member basket queries and line mutations; implement the cart view in `frontend/src/features/cart/CartPage.tsx`, `frontend/src/features/cart/CartLine.tsx`, `frontend/src/features/cart/CartSummary.tsx`, and the cart route in `frontend/src/app/router.tsx`; reuse rather than duplicate US1's add operation, enforce a positive whole-number quantity within API limits, and render only returned count, availability, and monetary breakdown.
- [ ] T028 [US3] Implement coupon and points preview mutations in `frontend/src/features/cart/benefitsApi.ts` and `frontend/src/features/cart/BenefitsPanel.tsx`; show server-returned eligibility/savings and invalidate the basket query without claiming preview is redemption.
- [ ] T029 [US3] Implement member address list/create/edit/delete/default flows in `frontend/src/features/cart/addressApi.ts`, `frontend/src/features/cart/AddressBook.tsx`, and `frontend/src/features/cart/AddressForm.tsx`; use only current-member addresses and transient form values with appropriate autocomplete attributes.
- [ ] T030 [US3] Implement checkout quote and delivery-address selection in `frontend/src/features/cart/CheckoutQuote.tsx`, `frontend/src/features/cart/DeliveryAddressSelector.tsx`, and the checkout route in `frontend/src/app/router.tsx`; require an owned address only for physical formats and display the latest server terms without client recalculation.

## Phase 6: User Story 4 - Place an order and complete mock payment (Priority: P1)

**Goal**: Members explicitly accept current checkout terms, submit one idempotent order, and see an accurate simulated payment result without real credentials.

**Independent Test**: Complete physical, digital-only, and zero-payable journeys; reject stale terms; interrupt/reload placement and payment; verify one result per intended action and no false confirmation for unresolved/declined/compensation outcomes.

### Tests

- [ ] T031 [P] [US4] Add checkout/payment tests in `frontend/src/features/cart/checkout-placement.test.tsx` and `frontend/src/features/payment/payment-flow.test.tsx` for fresh confirmation after stale review, same-key reload/retry, all mock outcomes, zero-payable skip, and no real credential fields.

### Implementation

- [ ] T032 [P] [US4] Add failing browser-journey assertions in `frontend/e2e/checkout-payment.spec.ts` for physical/digital/zero-payable purchase journeys, stale-review reconfirmation, repeated-click/interrupted-response/reload recovery for placement and payment, and assertions that unresolved outcomes never appear successful.
- [ ] T033 [US4] Implement idempotent order placement in `frontend/src/features/cart/placeOrder.ts` and `frontend/src/features/cart/PlaceOrderAction.tsx`; persist a `key: UUID`, `reviewToken: 64-character server fingerprint`, and `addressId?: UUID` before sending, replay the identical request after interruption, and require a fresh quote/confirmation after stale rejection.
- [ ] T034 [P] [US4] Implement the simulated payment API and accessible method/outcome tabs in `frontend/src/features/payment/paymentApi.ts`, `frontend/src/features/payment/PaymentPage.tsx`, `frontend/src/features/payment/PaymentMethods.tsx`, and the payment route in `frontend/src/app/router.tsx`; use the existing payment-method enum and `mockOutcome: approved | declined | processing | unknown`, map outcomes to transient mock tokens, persist only outcome/method/key, and collect no payment credentials.
- [ ] T035 [US4] Implement authoritative payment/confirmation states in `frontend/src/features/payment/PaymentResult.tsx` and `frontend/src/features/orders/OrderConfirmation.tsx`; distinguish successful, declined, processing/unknown, expired, not-required, and compensation states and expose only a same-key recovery action while unresolved.

## Phase 7: User Story 5 - Review orders and buy again (Priority: P2)

**Goal**: Members can inspect their own paginated orders, resume only eligible pending payments, and restore an order's lines to the current basket at current terms.

**Independent Test**: Read newest-first history and stored order/status snapshots, attempt eligible and ineligible payment resumption, then Buy Again and verify current basket contents with no copied benefits/address or new order/payment.

### Tests

- [ ] T036 [P] [US5] Add order-history and Buy Again tests in `frontend/src/features/orders/orders.test.tsx` and `frontend/src/features/orders/buy-again.test.tsx` for pagination, empty/owner-only data, stored snapshots/status history, eligibility, all-or-nothing failures, and interrupted same-key replay.

### Implementation

- [ ] T037 [P] [US5] Add failing browser-journey assertions in `frontend/e2e/orders-buy-again.spec.ts` for paginated owner-only history, stored order/status details, eligible/ineligible payment resume, current-term Buy Again, unavailable-line atomicity, interrupted replay, and no order/payment creation.
- [ ] T038 [US5] Implement paginated history and order detail/status history in `frontend/src/features/orders/ordersApi.ts`, `frontend/src/features/orders/OrderHistoryPage.tsx`, `frontend/src/features/orders/OrderDetailPage.tsx`, `frontend/src/features/orders/StatusHistory.tsx`, and the order routes in `frontend/src/app/router.tsx`; render only owner-authorized server data and preserve existing F-007 status values.
- [ ] T039 [US5] Implement eligible pending-payment resumption in `frontend/src/features/orders/PendingPaymentAction.tsx`; refresh owner-authorized order status first, allow only server-eligible actions, and reuse the existing payment recovery flow without creating a new attempt automatically.
- [ ] T040 [P] [US5] Implement same-key Buy Again and all-or-nothing feedback in `frontend/src/features/orders/buyAgainApi.ts` and `frontend/src/features/orders/BuyAgainButton.tsx`; retain only `orderId: UUID` and `key: UUID` until reconciled and render the returned current basket without copying address, coupon, points, or payment.

## Phase 8: Polish and Cross-Cutting Verification

**Purpose**: Complete security/privacy, accessibility, preserved behavior, and actual validation evidence for the entire approved scope.

- [ ] T041 [P] Add `frontend/e2e/accessibility.spec.ts` to satisfy FR-017 by running axe on every in-scope journey page and relevant interactive state; fail on any serious or critical finding and retain route-specific reports.
- [ ] T042 Record FR-017 manual keyboard/focus, payment-tab keyboard pattern, dark-theme contrast, 24-by-24 target-size, address autocomplete, and 320 CSS px reflow results in `specs/009-frontend-shopping/quickstart.md`; report every page/state checked and any unresolved limitation.
- [ ] T043 Add privacy/session regression coverage in `frontend/e2e/privacy-session.spec.ts` for member A/B isolation, account change, late responses, session expiry, and inspection of URLs, browser storage, and application logs for prohibited FR-018 values.
- [ ] T044 Run the complete backend regression suite from `backend/` with `.\mvnw.cmd -B -ntp verify` against isolated PostgreSQL 18 test data per FR-019; inventory all in-repository consumers of the changed `BookDetail` contract and verify strict consumer/schema compatibility, format-ID mapping/cart acceptance, visibility, and idempotency before enabling the UI; record the consumers checked, exact commands, and results in `specs/009-frontend-shopping/research.md`, `specs/009-frontend-shopping/tasks.md`, and `specs/009-frontend-shopping/quickstart.md`.
- [ ] T045 Run `npm ci`, `npm run api:types`, `npm run typecheck`, `npm run lint`, `npm run test -- --run`, `npm run build`, `npm run e2e`, and `npm audit` from `frontend/`; fix in-scope failures and record exact commands/results and unrun checks in `specs/009-frontend-shopping/tasks.md` and `specs/009-frontend-shopping/quickstart.md`.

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

Update each result cell only after running the named test/manual procedure; include exact command, outcome, and evidence link or artifact. US1 rows were run on 2026-12-09 for the authorized Setup/Foundation/US1 slice; all other rows remain pending. Commands are run from `frontend/` (`npm run test -- --run`: 6 files, 31 tests passed; `npm run e2e`: 6 passed, exit 0) and `backend/` (`.\mvnw.cmd -B -ntp -o '-Dtest=CatalogueBookDetailIntegrationTest,ContractValidityTest,ContractConformanceSliceTest,SecurityDenyByDefaultTest' test`: 44 tests, 0 failures, BUILD SUCCESS). Full results and harness fixes are in [quickstart.md](./quickstart.md#current-validation-status).

| Acceptance target | Tasks | Test assertion / manual procedure | Actual result / evidence |
|---|---|---|---|
| US1/AC1 — search, filters, sort, pagination, preserved return state (FR-001) | T015, T016, T018 | Assert query parameters drive visible results and are restored after detail/back navigation. | **Pass.** Vitest `catalog.test.tsx` › "encodes filters, sort and paging in the URL and restores them when returning from a book", "drops unsupported or invalid link values and says so", "rejects an inverted price range before searching". E2E `catalog-shopping.spec.ts` › "filters are kept in the URL and restored after viewing a book" (real API: request and URL parameters, publisher on every card, "Back to results" restores URL and form values, axe clean). |
| US1/AC2 — curated sections and related books are not personalized-history recommendations (FR-001, FR-003) | T015, T016, T018, T019 | Verify curated home labels/related links and accessible detail navigation. | **Pass.** Vitest "shows curated sections without presenting recommendations as personal and opens a book", "shows related books and opens them", "states when no related books are listed". E2E "home shows curated sections and is accessible" and "shows curated facts and is accessible" (axe tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa`: zero violations). |
| US1/AC3 — exact selected format and accepted positive quantity (FR-002) | T013–T017, T019 | Verify response UUID matches cart path/body and returned basket line; no hardcoded ID. | **Pass.** Maven `CatalogueBookDetailIntegrationTest` › each Lantern Archive format UUID maps to its code and is accepted by `PUT /api/v1/cart/items/{id}` as that format. Vitest "sends the selected server format UUID with a validated whole-number quantity and shows the returned line", "shows the current basket quantity and replaces it rather than adding blindly", "refuses to describe a line the server did not return". E2E "adds the exact server-supplied format with the entered quantity": the PAPERBACK ID is read from the detail response; PUT path uses it, body `{quantity:2}`, `x-xsrf-token` present, status 200, returned line quantity 2, status message matches returned `itemCount`, reload shows "Currently in basket: 2". |
| US1/AC4 — absent optional values, unavailable product and empty search (FR-003, FR-016) | T015, T016, T018 | Assert explicit unavailable/empty states and no fabricated rating, delivery promise, stock count or product. | **Pass.** Vitest "identifies absent optional values as unavailable instead of zero", "shows an explicit empty state when nothing matches", "shows unavailable books and missing authors without inventing stock or names", "shows an unavailable book without an add action", "reports a stock rejection without claiming success". E2E "an unavailable book cannot be added to the basket". |
| US1/AC5 — restricted/missing book parity (FR-004) | T014–T019, T043 | Open inaccessible and missing links, including previously cached detail; assert same not-found view and no disclosure. | **Pass for US1 scope.** Vitest "shows the same not-found experience for restricted, missing and malformed book links" and "conceals previously displayed details when the book stops being accessible". E2E "restricted and missing books are indistinguishable": an `ENTITLEMENT_ONLY` fixture (inserted and verified only in the run-owned database) and an unknown UUID both return 404 with identical `main` text, and the restricted title is absent from search. Member A/B cross-session coverage remains T043. |
| US2/AC1 — registration then explicit sign-in; email not a login/recovery identifier (FR-005) | T020–T023 | Register and sign in by username/password; assert registration alone does not establish a UI session. | Not run — implementation pending. |
| US2/AC2 — safe invalid/duplicate/limited auth feedback (FR-005, FR-016) | T020–T023 | Verify accessible next-step errors, generic credential failure, no username enumeration and no false success. | Not run — implementation pending. |
| US2/AC3 — one server-side guest-basket transfer (FR-006) | T009, T020, T021, T023 | Sign in with guest lines and assert returned merged basket, including unavailable lines, without a second transfer. | Not run — implementation pending. |
| US2/AC4 — reload/logout/account switch/late-response privacy (FR-004, FR-006, FR-018) | T006, T009, T010, T021, T023, T043 | Verify server identity, query-cache clearing, aborts, no Back-navigation leak, and owner-specific recovery cleanup. | Not run — implementation pending. |
| US2/AC5 — expired session removes private data and forces fresh review (FR-006, FR-010, FR-016) | T006, T009, T021, T023, T043 | Expire session during shopping; assert private views clear, sign-in prompt appears and no stale checkout submits. | Not run — implementation pending. |
| US3/AC1 — basket quantity/removal, badge and server totals (FR-007) | T024, T026, T027, T030 | Compare UI item count and all monetary fields with API response after mutations. | Not run — implementation pending. |
| US3/AC2 — empty/error/availability corrections; no stock reservation (FR-007, FR-016) | T024, T026, T027, T030 | Exercise empty basket, invalid quantity and insufficient stock; assert distinct states and supported correction/removal. | Not run — implementation pending. |
| US3/AC3 — benefit selection and eligibility preview (FR-008) | T024, T026, T028 | Verify returned selection/points/savings and rejection; guest sees sign-in prompt and preview is not described as redemption. | Not run — implementation pending. |
| US3/AC4 — member-owned address CRUD/default and field errors (FR-009, FR-016) | T025, T026, T029, T043 | Create/edit/delete/default address; assert field-associated validation and no foreign address selection/display. | Not run — implementation pending. |
| US3/AC5 — physical address requirement and digital-only quote (FR-009, FR-010) | T025, T026, T029–T030 | Verify physical quote needs an owned address, digital quote does not, and delivery estimate is approximate. | Not run — implementation pending. |
| US4/AC1 — one confirmed order with server reference/items/amount (FR-010, FR-013) | T031–T035 | Complete successful mock payment and compare confirmation/history to server order response. | Not run — implementation pending. |
| US4/AC2 — stale review demands current terms and fresh consent (FR-010, FR-016) | T031–T035 | Change server terms between quote and placement; assert rejection, refreshed quote and explicit reconfirmation. | Not run — implementation pending. |
| US4/AC3 — repeated click/interrupted response/reload uses same intent (FR-011) | T007, T010, T031–T035 | Interrupt each protected write and reload; assert original idempotency key and zero duplicate order/payment. | Not run — implementation pending. |
| US4/AC4 — declined/processing/expired/compensation not shown as success (FR-011, FR-013) | T031–T035 | Exercise each API status, same-key recovery while unresolved, and deliberate new key only after definitive decline. | Not run — implementation pending. |
| US4/AC5 — clearly simulated methods, no real credentials; zero-payable skips payment (FR-012) | T031–T035 | Inspect fields and requests; verify only four mock methods/outcomes and no method/token for zero payable. | Not run — implementation pending. |
| US5/AC1 — paginated owner-only history/snapshots/status history (FR-004, FR-014) | T036–T038, T043 | Verify newest-first pages, empty state, snapshots and cross-member denial. | Not run — implementation pending. |
| US5/AC2 — resume only eligible pending payment (FR-013, FR-014) | T036–T039 | Exercise eligible, expired and confirmed orders; assert refresh/status eligibility before same-intent recovery and no new charge. | Not run — implementation pending. |
| US5/AC3 — Buy Again uses current terms and creates no order/payment (FR-015) | T036, T037, T040 | Verify returned current basket, no copied address/benefits and no order/payment endpoint call. | Not run — implementation pending. |
| US5/AC4 — unavailable Buy Again is atomic and interrupted result is reconciled (FR-011, FR-015, FR-016) | T036, T037, T040 | Force unavailable format and lost response; assert no partial addition, same-key retry, no duplicate and explicit feedback. | Not run — implementation pending. |
| SC-001 — physical, digital-only and zero-payable journeys produce one correct confirmed order | T005, T030–T035, T044 | Run three isolated browser journeys and compare server totals/order history. | Not run — implementation pending. |
| SC-002 — all US1–US5 scenarios; correct format and Buy Again behavior | T005, T016, T021, T026, T032, T037, T044 | Execute each listed story scenario and preserve API regression evidence. | **Partial.** US1 scenarios passed (see US1 rows; `npm run e2e`: 6 passed). US2–US5 and Buy Again were not run because they are out of scope. |
| SC-003 — no duplicate protected actions or false confirmations | T005, T032–T035, T037, T040 | Count server submissions after retry/reload for placement, payment and Buy Again. | Not run — implementation pending. |
| SC-004 — no foreign data or prohibited stored/URL/log values | T005, T009, T010, T022, T043 | Exercise guest/member A/member B and inspect browser storage, URLs and logs. | Not run — implementation pending. |
| SC-005 — accessibility and 320 CSS px behavior | T005, T011, T041, T042 | Axe every in-scope page/state; manual keyboard/focus, contrast/target measurements and reflow checks. | **Partial.** Automated axe checks passed with zero violations on 4 US1 states: home, filtered results, product detail and not-found. Manual keyboard/focus, contrast/target and 320 CSS px reflow checks were not run; they remain T041/T042. |
| SC-006 — full selected regression suite and preserved behavior linked to evidence | T005, T014, T044, T045 | Run backend/frontend suites; link format, visibility, session, CSRF, pricing, idempotency and error-state evidence. | **Partial.** The full backend suite passed: `.\mvnw.cmd -B -ntp -o clean verify` gave 589 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (2026-12-09). Focused format, visibility, contract and deny-by-default regressions also passed (44 tests), and the frontend unit suite passed (31/31). `npm ci`, `npm audit` and the T044 `BookDetail` consumer inventory were not run and remain T044/T045. |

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
