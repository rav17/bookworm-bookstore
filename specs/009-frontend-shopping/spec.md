# Feature Specification: Customer Shopping UI (F-009 MVP)

**Feature Branch**: `main` (no feature branch created)

**Created**: 2026-12-07

**Status**: Implemented, converged and accepted 2026-12-11; publication and deployment remain unauthorized

**Specification owner**: Ravindra Yadav (confirmed by the workspace user on 2026-12-11)

**Required reviewers**: Ravindra Yadav (confirmed by the workspace user on 2026-12-11)

**Input**: Continue the next requirement from [the approved roadmap](../../docs/solution-plan.md#7-delivery-roadmap).
The user selected `shopping_mvp`: specify the shopping journey first, with
F-007/F-008 customer screens as explicit follow-up increments.

## Scope and Review Boundary

This is a new customer-facing interface over the existing bookstore, not a
replacement for its established business rules. The first slice covers
discovery, registration/sign-in/sign-out, guest/member baskets, saved
addresses, checkout, mock payment, confirmation, order history, and Buy Again.
It satisfies the first increment of DEL-10, not the whole frontend roadmap.

The approved scope includes the minimum compatible catalogue-read addition
needed to identify a selected purchasable format. Current catalogue details
do not supply the identifier required to add that format to the basket;
the finding is documented in [research.md](./research.md#integration-gap-selected-book-format).
Approval of this specification includes planning that narrow addition.
It does not authorize code changes before the plan/tasks approval gates.

**Approval record (2026-12-07)**: The user selected `approve_spec` after
reviewing the scope, artifacts, 16-item quality review, 40-test focused
baseline, format-identity integration gap and unrun checks. This opens the
planning gate only.

**Implementation authorization**: The user subsequently authorized bounded
task sets recorded in [plan.md](./plan.md) and [tasks.md](./tasks.md), most
recently T051–T053 after convergence review. No publication or deployment is
authorized.

**Final acceptance record (2026-12-11)**: At a separate F-009 final-acceptance
gate, the user selected `accept_record_commit` after reviewing the scope,
artifacts, the converged T001–T054 task set, the recorded validation and the
open risks. The F-009-only changes, including the accepted 2026-12-09
architecture updates, were re-verified in an isolated worktree; see
[tasks.md](./tasks.md#final-acceptance-record). This acceptance authorizes one
local F-009-only commit. It does not authorize pushing, opening a pull request,
publication or deployment, and it does not accept F-010 or F-011.
Cancellation/return actions, detailed shipment/refund workflows, personalized
recommendations, dedicated entitlement-browsing screens, review reading/submission,
wishlists, and My Writers are deferred UI increments. Existing catalogue
visibility restrictions still apply to every in-scope screen. Operations/admin
screens, live payments, raw card entry, password recovery, email verification,
book downloading/reading, deployment, CI, publication, and delivery-video work
are out of scope. Do not show nonfunctional navigation for deferred features.

## User Scenarios & Testing

### User Story 1 - Discover a book and choose its format (Priority: P1)

A visitor wants to browse and search books, understand their details and
prices, and choose the exact format to purchase without signing in first.

**Why this priority**: Discovery is the start of the shopping journey and
delivers value without requiring an account or an order.

**Independent Test**: Browse the storefront as a visitor, filter results,
open a book, choose one of its formats, and verify that the correct format
and requested quantity appear in the basket.

**Acceptance Scenarios**:

1. **Given** the catalogue contains public books, **When** a visitor opens
   the home page or searches, filters by category, publisher, language,
   format or price, changes sorting, or pages results, **Then** the visible
   results reflect those choices; returning from a detail page retains
   the chosen search state.
2. **Given** curated home sections and related books exist, **When** the
   visitor follows them, **Then** the corresponding accessible book details
   open; the curated Recommended for You section is not represented as
   personalized order-history recommendations.
3. **Given** a book has multiple purchasable formats, **When** the visitor
   selects one and adds a positive whole-number quantity, **Then** the
   selected format, its current server price, and the accepted quantity
   appear in the basket without substituting another format.
4. **Given** optional rating, sales or delivery information is absent, an
   item is unavailable, or search finds no matches, **When** the page is
   shown, **Then** the missing/unavailable/empty state is explicit; no
   rating, delivery promise, stock count or product is fabricated.
5. **Given** a book is restricted or no longer accessible, **When** a
   visitor or unauthorized member follows its saved link, **Then** the
   page shows the same not-found experience as a missing book and does not
   disclose restricted details, including from previously displayed data.

### User Story 2 - Sign in and maintain a private shopping session (Priority: P1)

A visitor wants to register and sign in so their basket, delivery addresses,
and orders are available privately, and to sign out safely on a shared device.

**Why this priority**: Authentication is required for checkout and protects
member-owned information.

**Independent Test**: Register with a username and password, sign in with a
guest basket, reload the page, sign out, then sign in as another member and
verify that the first member's private information is not shown.

**Acceptance Scenarios**:

1. **Given** a visitor supplies valid registration information, **When**
   registration succeeds, **Then** they can sign in using their username
   and password; optional contact email is not advertised as a sign-in or
   recovery identifier, and registration alone is not shown as sign-in.
2. **Given** invalid input, duplicate registration, invalid credentials, or
   a temporary authentication limit, **When** the operation is rejected,
   **Then** accessible feedback explains the next permitted action without
   revealing whether a sign-in username exists or showing a false success.
3. **Given** the visitor has a guest basket, **When** sign-in succeeds,
   **Then** the UI displays the server's merged member basket, including
   any unavailable quantities; it does not perform a second transfer or
   silently cap or discard lines.
4. **Given** a member has signed in, **When** they reload, sign out, or
   switch to another account, **Then** the current server session determines
   the displayed identity; private data from the former identity cannot
   reappear through Back navigation or a late response.
5. **Given** a session expires during shopping, **When** a protected action
   is attempted, **Then** the member is prompted to sign in, previously
   displayed private data is removed, and checkout terms are reviewed again
   before any order or payment is submitted.

### User Story 3 - Manage the basket and delivery addresses (Priority: P1)

A shopper wants to review their basket and current savings, and a member
wants to select or maintain a delivery address before placing an order.

**Why this priority**: The shopper must see the actual contents and payable
amount before committing to the purchase.

**Independent Test**: Edit two basket lines, remove one, check the badge and
breakdown, apply/remove member benefits, and create/select/update/delete a
saved delivery address without placing an order.

**Acceptance Scenarios**:

1. **Given** a guest or member has basket items, **When** they change a
   quantity or remove a line, **Then** the UI displays the returned basket,
   the badge equals its total item quantity, and the subtotal, tax, delivery,
   discounts, points value and payable amount match the server result.
2. **Given** an empty basket, invalid quantity, or insufficient availability,
   **When** the basket is read or changed, **Then** the UI distinguishes the
   empty state from an error, explains rejected changes, and permits the
   supported correction/removal actions without implying stock is reserved.
3. **Given** a signed-in member applies or removes a coupon or points,
   **When** the server accepts or rejects eligibility, **Then** the UI shows
   the returned selection, available points and actual savings; ineligible
   selections are not presented as redeemed benefits. A guest is invited
   to sign in rather than being offered a successful member benefit.
4. **Given** a member manages their saved addresses, **When** they create,
   edit, delete or set a default address, **Then** their list reflects the
   server result and validation errors remain attached to the relevant
   fields; another member's addresses are not selectable or visible.
5. **Given** the basket contains physical items, **When** checkout is
   reviewed, **Then** the member must select their own saved address;
   a digital-only basket can proceed without a delivery address, and any
   delivery estimate shown is identified as approximate, not guaranteed.

### User Story 4 - Place an order and complete mock payment (Priority: P1)

A member wants to review the latest terms, place one order, complete a
clearly simulated payment, and see an accurate purchase outcome.

**Why this priority**: This completes the bounded purchase journey without
introducing live financial processing.

**Independent Test**: Purchase a physical item using a saved address and
mock payment, then repeat with a digital-only basket and a zero-payable
order. Separately exercise stale checkout terms and uncertain payment outcomes.

**Acceptance Scenarios**:

1. **Given** the member reviews a valid checkout, **When** they confirm
   placement and complete a successful mock payment, **Then** one order
   is confirmed and the confirmation shows the server's order reference,
   purchased items, quantities, amount and applicable delivery information.
2. **Given** price, availability, benefits or address terms change after
   review, **When** placement is rejected as stale or invalid, **Then** the
   UI explains the rejection, obtains current terms and requires a fresh
   explicit confirmation; it does not silently accept the changed purchase.
3. **Given** a repeated click, interrupted response, page reload or retry
   during placement/payment, **When** the member resumes, **Then** the UI
   reconciles the original operation before offering a new one and does
   not create a second order or payment for the same intended action.
4. **Given** payment is declined, processing, expired, or awaiting/completing
   compensation, **When** the result is displayed, **Then** it is distinguished
   from a successful purchase. An unresolved outcome stays unresolved with
   a safe status-check/recovery action. After a definitive decline, a retry
   is an explicitly chosen new payment attempt for an eligible order, not
   an automatic repeat of the declined payment.
5. **Given** a positive-payable order, **When** the member chooses credit
   card, debit card, UPI or external-wallet simulation, **Then** the screen
   clearly says it is a mock and provides no real card-number, CVV, expiry,
   bank or wallet-credential inputs. **Given** a zero-payable order, **When**
   it is completed, **Then** no payment credential or method is required.

### User Story 5 - Review orders and buy again (Priority: P2)

A member wants to find their previous orders, understand their current
status, resume an eligible pending payment, or put a previous purchase back
in their basket at today's terms.

**Why this priority**: This completes the roadmap's customer order-history
journey and provides recovery after leaving checkout.

**Independent Test**: View a member's paginated history and order details,
resume an eligible pending order, and invoke Buy Again while verifying that
no new order is placed until a separate checkout.

**Acceptance Scenarios**:

1. **Given** the member has orders, **When** they open history and an order,
   **Then** they see their own newest-first history and the server's stored
   item/price/address snapshots and status history; an empty history is
   explicitly shown and another member's order is not disclosed.
2. **Given** an order is pending payment, **When** its owner returns,
   **Then** the UI offers payment only under current server eligibility;
   it handles an expired or already-confirmed order without a new charge.
3. **Given** an eligible prior order, **When** Buy Again succeeds, **Then**
   the returned basket reflects today's prices/availability, no previous
   address/coupon/points are copied, and no new order or payment is created.
4. **Given** any prior format cannot be added in full, or a Buy Again result
   is interrupted, **When** the operation is rejected or retried, **Then**
   the UI explains the unavailable items or reconciles the original action;
   it does not show a partial success or duplicate basket additions.

### Edge Cases

- Empty catalogue sections, no search matches, invalid filters, unavailable
  formats, and book details losing access after the page was loaded.
- Rapid search/filter changes and late responses must not replace newer
  choices or reintroduce data from a previous identity.
- A guest basket merging into an existing member basket may exceed current
  stock; the UI must display, not silently repair, the server's result.
- Whitespace and Unicode in passwords must not be trimmed or silently
  truncated. Failed sign-in must not be confused with session expiry.
- Address deletion/editing, changed prices/benefits or stock, expired
  sessions, and stale checkout review before final confirmation.
- Double-clicks, Back/Forward, refresh, closed/reopened pages and response
  loss around order, payment and Buy Again submissions.
- No affordable/eligible points or coupon, all-discounted zero-payable
  checkout, digital-only delivery, and an already-expired pending order.
- Payment accepted by the server but not yet resolved for the shopper;
  processing and compensation must never appear as purchase success.
- Disconnected/unavailable service, throttling, forbidden requests, malformed
  or unexpected responses, and safe retry without hiding the failure.
- Keyboard-only use, narrow screens, long titles/addresses, visible focus,
  field errors and changing cart/payment status.

## Requirements

### Functional Requirements

- **FR-001**: The storefront MUST provide the discovery journey in US1/1-2:
  curated home sections, search, category/publisher/language/format/price
  filters, supported sort choices, pagination, details and related books,
  preserving selected search state on detail/back navigation.
- **FR-002**: A shopper MUST be able to select and add the exact purchasable
  book format using server-supplied identity (US1/3), without hardcoded
  catalogue identifiers, inferred identities or direct database access.
  The scope permits only the minimum compatible catalogue-read addition
  required for this connection; existing format/price meaning is preserved.
- **FR-003**: Catalogue displays MUST distinguish curated ratings from
  member review ratings, unavailable optional values from zero, and delivery
  estimates from guarantees (US1/4). This slice shows existing curated
  rating information, not the deferred review workflow.
- **FR-004**: Every in-scope view MUST respect existing public/member
  visibility and conceal inaccessible books and foreign private records,
  including across sign-out/account changes (US1/5, US2/4-5, US5/1).
- **FR-005**: Visitors MUST be able to register, sign in by username and
  password, and members MUST be able to sign out. Preserve existing input
  rules, password text and generic sign-in failure behavior (US2/1-2).
- **FR-006**: Session state MUST be checked against the server and private
  displayed data MUST be removed on sign-out or detected session expiry.
  Sign-in MUST display the server's single guest-to-member basket transfer,
  not repeat it (US2/3-5).
- **FR-007**: Guests and members MUST be able to read/edit their own basket
  and see item count, availability and the complete server-calculated
  breakdown; unavailable lines MUST remain correctable (US3/1-2).
- **FR-008**: Members MUST be able to apply/remove supported coupons and
  selected points; actual eligibility, available points and returned savings
  MUST be shown without claiming redemption during preview (US3/3).
- **FR-009**: Members MUST be able to create, list, edit, delete and choose
  a default saved address, and select their own delivery address when
  needed (US3/4-5). Digital-only checkout MUST not require delivery details.
- **FR-010**: Checkout MUST present the latest server-calculated terms and
  require explicit acceptance again after a stale-review rejection (US4/1-2).
  Client input MUST NOT determine price, ownership, eligibility or order status.
- **FR-011**: Placement, payment and Buy Again MUST treat retries as the same
  intended action until its result is reconciled, including after reload.
  They MUST NOT blindly resubmit uncertain writes as new actions (US4/3,
  US5/4). A genuinely new attempt requires a deliberate user action after
  the original outcome is known.
- **FR-012**: Payment MUST be clearly simulated for the four existing
  methods; the UI MUST NOT collect real payment credentials. Zero-payable
  completion MUST not request a method or credential (US4/5).
- **FR-013**: The UI MUST distinguish successful, declined, processing,
  not-required, expired and compensation outcomes using server evidence,
  with safe status-check/recovery actions and no false confirmation (US4/1,4).
- **FR-014**: Members MUST be able to read paginated own-order history,
  stored order details and status history, and resume eligible pending
  payments (US5/1-2). F-007 statuses already returned in history remain
  readable; cancellation/return operation screens remain deferred.
- **FR-015**: Buy Again MUST show the server's all-or-nothing current-price
  basket result, preserving the no-order/no-payment/no-benefit-copy behavior
  and explaining unavailable items (US5/3-4).
- **FR-016**: Every in-scope data view and form MUST distinguish loading,
  empty, validation, unauthorized/forbidden, unavailable-service and success
  states. Errors MUST offer an appropriate next action, retain safe user
  inputs where applicable, and never expose secrets or pretend success.
- **FR-017**: The in-scope journey MUST be keyboard-operable with visible
  focus, meaningful headings and labels, field-associated errors, and
  announced cart/payment status changes. It MUST reflow at 320 CSS pixels,
  meet at least 4.5:1 normal-text and 3:1 large-text/UI-component contrast,
  and provide at least 24-by-24 CSS-pixel interactive targets, consistent
  with the existing accessibility standards.
- **FR-018**: Session and request-forgery protections MUST remain enabled.
  Passwords, session credentials, mock payment tokens and private
  member/order/address contents MUST NOT be placed in URLs, persistent
  application-managed browser storage, or application logs. Any retained
  operation-recovery metadata MUST be minimal, non-secret, member-scoped,
  and cleared when the owning session ends.
- **FR-019**: This UI MUST reuse existing business behavior and preserve
  existing backend consumers, except for FR-002's explicitly scoped
  compatible read addition. No existing rule, persistence schema, endpoint
  or authorization control may be removed or weakened for UI convenience.

### Key Entities

- **Shopper/session**: A visitor or current member; determines which basket,
  addresses and orders can be displayed.
- **Book and purchasable format**: Catalogue description, authors, publisher,
  optional display information, selectable format and current price.
- **Basket and benefit selection**: Current format quantities, availability,
  coupon/points selections and server-computed breakdown; not a reservation.
- **Saved delivery address**: Member-owned contact/delivery details and
  default selection, used only when delivery is required.
- **Checkout review**: Current items, terms, address and estimates which the
  member explicitly accepts before placement.
- **Order and payment outcome**: Server-owned purchase snapshots and current
  order/payment state, separate from a pending or failed browser action.
- **Submission intent**: One member's intended placement, payment or Buy Again
  action, distinguishable from its retries and from a later new action.

## Success Criteria

### Measurable Outcomes

- **SC-001**: A browser-only customer can complete each of three fixture
  journeys: guest basket through sign-in to physical purchase; digital-only
  purchase without an address; and zero-payable completion without payment
  credentials. Each produces exactly one confirmed order with the expected
  server totals and a matching order-history entry.
- **SC-002**: All acceptance scenarios in US1-US5 pass, including every
  selectable format adding the correct basket line and Buy Again preserving
  its all-or-nothing behavior. No database lookup, manual HTTP request or
  hardcoded fixture identifier is needed to complete the UI journey.
- **SC-003**: Repeated-click, interrupted-response and reload recovery checks
  for all three protected submission types produce zero duplicate orders,
  payments or Buy Again additions. Stale checkout and all non-success
  payment outcomes produce zero false purchase confirmations.
- **SC-004**: Guest, member A and member B checks reveal zero foreign private
  records or inaccessible book details through in-scope pages, cached
  navigation or late responses after an identity change. Inspection of
  application-managed storage, URLs and logs finds none of FR-018's
  prohibited values.
- **SC-005**: All in-scope journey pages pass automated accessibility checks
  with zero serious/critical findings and a manual keyboard/focus review.
  At 320 CSS pixels they have no loss of required content or controls and
  no page-level horizontal scrolling; FR-017 contrast/target measurements
  pass. This evidence is not a blanket accessibility certification.
- **SC-006**: The full selected existing regression suite passes after the
  change, and each FR-019 preserved behavior plus the compatible format
  addition is linked to actual test evidence. An unrun check is reported
  as unrun, not as successful.

## Assumptions

- The approved first-slice choice is `shopping_mvp`. Deferred F-007/F-008 UI
  capabilities remain on the roadmap; this spec does not declare all of
  F-009 complete. Their existing backend capabilities remain unchanged.
- [The constitution](../../.specify/memory/constitution.md),
  [frontend standards](../../docs/engineering-standards.md#8-frontend-rules-ui-is-in-scope--decision-d-1)
  and [existing customer contract](../../api/openapi.yaml) govern subsequent
  technical planning. Technology, dependency versions and component design
  belong in the plan, not in these user requirements.
- The initial customer language is English and prices remain in the
  backend's existing INR currency. No translation, multi-currency, offline
  commerce, new performance SLA or production hosting commitment is added.
- Use an original accessible storefront presentation; pixel-for-pixel
  copying of the course deck, new third-party artwork and redistribution
  of the deck are not part of the specification.
- Accessible existing catalogue data, test accounts and mock-payment
  scenarios are available for local verification. Tests use disposable
  data and must not mutate a shared/personal database.
- The [baseline research](./research.md) records a 40-test focused pass,
  its limited coverage, and the format-identity integration gap. No frontend
  behavior, live browser journey or implementation has been verified yet.
