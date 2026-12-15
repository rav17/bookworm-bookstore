# Requirements Document

## Introduction

Migrated from `specs/009-frontend-shopping/spec.md`. Feature title: Customer Shopping UI (F-009 MVP).

**Feature Branch**: `main` (no feature branch created)

**Created**: 2026-12-07

**Status**: Implemented, converged and accepted 2026-12-11; publication and deployment remain unauthorized

**Specification owner**: Ravindra Yadav (confirmed by the workspace user on 2026-12-11)

**Required reviewers**: Ravindra Yadav (confirmed by the workspace user on 2026-12-11)

**Input**: Continue the next requirement from [the approved roadmap](../../../docs/solution-plan.md#7-delivery-roadmap).
The user selected `shopping_mvp`: specify the shopping journey first, with
F-007/F-008 customer screens as explicit follow-up increments.

### Assumptions

- The approved first-slice choice is `shopping_mvp`. Deferred F-007/F-008 UI
  capabilities remain on the roadmap; this spec does not declare all of
  F-009 complete. Their existing backend capabilities remain unchanged.
- [The constitution](../../../.specify/memory/constitution.md),
  [frontend standards](../../../docs/engineering-standards.md#8-frontend-rules-ui-is-in-scope--decision-d-1)
  and [existing customer contract](../../../api/openapi.yaml) govern subsequent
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
- The [baseline research](design.md#research) records a 40-test focused pass,
  its limited coverage, and the format-identity integration gap. No frontend
  behavior, live browser journey or implementation has been verified yet.

## Glossary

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

## Requirements

### Requirement 1: Discover a book and choose its format

**User Story:** As a visitor, I want to browse and search books, understand their details and prices, and choose the exact format to purchase without signing in first, so that I can start the shopping journey without an account or an order.

**Priority:** P1

**Notes**

- A visitor wants to browse and search books, understand their details and
  prices, and choose the exact format to purchase without signing in first.
- **Why this priority**: Discovery is the start of the shopping journey and
  delivers value without requiring an account or an order.
- **Independent Test**: Browse the storefront as a visitor, filter results,
  open a book, choose one of its formats, and verify that the correct format
  and requested quantity appear in the basket.

#### Acceptance Criteria

1. WHILE the catalogue contains public books, WHEN a visitor opens the home page or searches, filters by category, publisher, language, format or price, changes sorting, or pages results THEN THE System SHALL make the visible results reflect those choices; returning from a detail page SHALL retain the chosen search state.
2. WHILE curated home sections and related books exist, WHEN the visitor follows them THEN THE System SHALL open the corresponding accessible book details; the curated Recommended for You section SHALL NOT be represented as personalized order-history recommendations.
3. WHILE a book has multiple purchasable formats, WHEN the visitor selects one and adds a positive whole-number quantity THEN THE System SHALL show the selected format, its current server price, and the accepted quantity in the basket without substituting another format.
4. WHILE optional rating, sales or delivery information is absent, an item is unavailable, or search finds no matches, WHEN the page is shown THEN THE System SHALL make the missing/unavailable/empty state explicit; no rating, delivery promise, stock count or product SHALL be fabricated.
5. WHILE a book is restricted or no longer accessible, WHEN a visitor or unauthorized member follows its saved link THEN THE System SHALL show the same not-found experience as a missing book and SHALL NOT disclose restricted details, including from previously displayed data.
6. THE System SHALL provide the storefront discovery journey: curated home sections, search, category/publisher/language/format/price filters, supported sort choices, pagination, details and related books, preserving selected search state on detail/back navigation. (FR-001)
7. THE System SHALL let a shopper select and add the exact purchasable book format using server-supplied identity, without hardcoded catalogue identifiers, inferred identities or direct database access. The scope permits only the minimum compatible catalogue-read addition required for this connection; existing format/price meaning SHALL be preserved. (FR-002)
8. THE System SHALL distinguish in catalogue displays curated ratings from member review ratings, unavailable optional values from zero, and delivery estimates from guarantees. This slice shows existing curated rating information, not the deferred review workflow. (FR-003)
9. THE System SHALL respect existing public/member visibility in every in-scope view and conceal inaccessible books and foreign private records, including across sign-out/account changes. (FR-004)
10. IF search or filter choices change rapidly THEN THE System SHALL NOT let late responses replace newer choices or reintroduce data from a previous identity. (Edge case)

### Requirement 2: Sign in and maintain a private shopping session

**User Story:** As a visitor, I want to register and sign in so that my basket, delivery addresses, and orders are available privately, and to sign out safely on a shared device, so that member-owned information is protected.

**Priority:** P1

**Notes**

- A visitor wants to register and sign in so their basket, delivery addresses,
  and orders are available privately, and to sign out safely on a shared device.
- **Why this priority**: Authentication is required for checkout and protects
  member-owned information.
- **Independent Test**: Register with a username and password, sign in with a
  guest basket, reload the page, sign out, then sign in as another member and
  verify that the first member's private information is not shown.

#### Acceptance Criteria

1. WHILE a visitor supplies valid registration information, WHEN registration succeeds THEN THE System SHALL let them sign in using their username and password; optional contact email SHALL NOT be advertised as a sign-in or recovery identifier, and registration alone SHALL NOT be shown as sign-in.
2. WHILE input is invalid, registration is duplicate, credentials are invalid, or a temporary authentication limit applies, WHEN the operation is rejected THEN THE System SHALL give accessible feedback that explains the next permitted action without revealing whether a sign-in username exists or showing a false success.
3. WHILE the visitor has a guest basket, WHEN sign-in succeeds THEN THE System SHALL display the server's merged member basket, including any unavailable quantities; it SHALL NOT perform a second transfer or silently cap or discard lines.
4. WHILE a member has signed in, WHEN they reload, sign out, or switch to another account THEN THE System SHALL let the current server session determine the displayed identity; private data from the former identity SHALL NOT reappear through Back navigation or a late response.
5. WHILE a session expires during shopping, WHEN a protected action is attempted THEN THE System SHALL prompt the member to sign in, remove previously displayed private data, and review checkout terms again before any order or payment is submitted.
6. THE System SHALL let visitors register, sign in by username and password, and let members sign out. Existing input rules, password text and generic sign-in failure behavior SHALL be preserved. (FR-005)
7. THE System SHALL check session state against the server, and SHALL remove private displayed data on sign-out or detected session expiry. Sign-in SHALL display the server's single guest-to-member basket transfer, not repeat it. (FR-006)
8. THE System SHALL keep session and request-forgery protections enabled. Passwords, session credentials, mock payment tokens and private member/order/address contents SHALL NOT be placed in URLs, persistent application-managed browser storage, or application logs. Any retained operation-recovery metadata SHALL be minimal, non-secret, member-scoped, and cleared when the owning session ends. (FR-018)
9. IF a guest basket merges into an existing member basket and exceeds current stock THEN THE System SHALL display, not silently repair, the server's result. (Edge case)
10. THE System SHALL NOT trim or silently truncate whitespace and Unicode in passwords, and SHALL NOT confuse a failed sign-in with session expiry. (Edge case)
11. THE System SHALL, in guest, member A and member B checks, reveal zero foreign private records or inaccessible book details through in-scope pages, cached navigation or late responses after an identity change. Inspection of application-managed storage, URLs and logs SHALL find none of FR-018's prohibited values. (SC-004)

### Requirement 3: Manage the basket and delivery addresses

**User Story:** As a shopper, I want to review my basket and current savings, and as a member to select or maintain a delivery address before placing an order, so that I see the actual contents and payable amount before committing to the purchase.

**Priority:** P1

**Notes**

- A shopper wants to review their basket and current savings, and a member
  wants to select or maintain a delivery address before placing an order.
- **Why this priority**: The shopper must see the actual contents and payable
  amount before committing to the purchase.
- **Independent Test**: Edit two basket lines, remove one, check the badge and
  breakdown, apply/remove member benefits, and create/select/update/delete a
  saved delivery address without placing an order.

#### Acceptance Criteria

1. WHILE a guest or member has basket items, WHEN they change a quantity or remove a line THEN THE System SHALL display the returned basket, the badge SHALL equal its total item quantity, and the subtotal, tax, delivery, discounts, points value and payable amount SHALL match the server result.
2. WHILE the basket is empty, a quantity is invalid, or availability is insufficient, WHEN the basket is read or changed THEN THE System SHALL distinguish the empty state from an error, explain rejected changes, and permit the supported correction/removal actions without implying stock is reserved.
3. WHILE a signed-in member applies or removes a coupon or points, WHEN the server accepts or rejects eligibility THEN THE System SHALL show the returned selection, available points and actual savings; ineligible selections SHALL NOT be presented as redeemed benefits. A guest SHALL be invited to sign in rather than being offered a successful member benefit.
4. WHILE a member manages their saved addresses, WHEN they create, edit, delete or set a default address THEN THE System SHALL make their list reflect the server result, validation errors SHALL remain attached to the relevant fields, and another member's addresses SHALL NOT be selectable or visible.
5. WHILE the basket contains physical items, WHEN checkout is reviewed THEN THE System SHALL require the member to select their own saved address; a digital-only basket SHALL be able to proceed without a delivery address, and any delivery estimate shown SHALL be identified as approximate, not guaranteed.
6. THE System SHALL let guests and members read and edit their own basket and see item count, availability and the complete server-calculated breakdown; unavailable lines SHALL remain correctable. (FR-007)
7. THE System SHALL let members apply and remove supported coupons and selected points; actual eligibility, available points and returned savings SHALL be shown without claiming redemption during preview. (FR-008)
8. THE System SHALL let members create, list, edit, delete and choose a default saved address, and select their own delivery address when needed. Digital-only checkout SHALL NOT require delivery details. (FR-009)

### Requirement 4: Place an order and complete mock payment

**User Story:** As a member, I want to review the latest terms, place one order, complete a clearly simulated payment, and see an accurate purchase outcome, so that I complete the bounded purchase journey without live financial processing.

**Priority:** P1

**Notes**

- A member wants to review the latest terms, place one order, complete a
  clearly simulated payment, and see an accurate purchase outcome.
- **Why this priority**: This completes the bounded purchase journey without
  introducing live financial processing.
- **Independent Test**: Purchase a physical item using a saved address and
  mock payment, then repeat with a digital-only basket and a zero-payable
  order. Separately exercise stale checkout terms and uncertain payment outcomes.

#### Acceptance Criteria

1. WHILE the member reviews a valid checkout, WHEN they confirm placement and complete a successful mock payment THEN THE System SHALL confirm one order, and the confirmation SHALL show the server's order reference, purchased items, quantities, amount and applicable delivery information.
2. WHILE price, availability, benefits or address terms change after review, WHEN placement is rejected as stale or invalid THEN THE System SHALL explain the rejection, obtain current terms and require a fresh explicit confirmation; it SHALL NOT silently accept the changed purchase.
3. WHILE a repeated click, interrupted response, page reload or retry occurs during placement/payment, WHEN the member resumes THEN THE System SHALL reconcile the original operation before offering a new one and SHALL NOT create a second order or payment for the same intended action.
4. WHILE payment is declined, processing, expired, or awaiting/completing compensation, WHEN the result is displayed THEN THE System SHALL distinguish it from a successful purchase. An unresolved outcome SHALL stay unresolved with a safe status-check/recovery action. After a definitive decline, a retry SHALL be an explicitly chosen new payment attempt for an eligible order, not an automatic repeat of the declined payment.
5. WHILE an order has a positive payable, WHEN the member chooses credit card, debit card, UPI or external-wallet simulation THEN THE System SHALL clearly say it is a mock and SHALL NOT provide real card-number, CVV, expiry, bank or wallet-credential inputs.
6. WHILE an order has a zero payable, WHEN it is completed THEN THE System SHALL NOT require a payment credential or method.
7. THE System SHALL present the latest server-calculated terms at checkout and require explicit acceptance again after a stale-review rejection. Client input SHALL NOT determine price, ownership, eligibility or order status. (FR-010)
8. THE System SHALL treat retries of placement, payment and Buy Again as the same intended action until its result is reconciled, including after reload. It SHALL NOT blindly resubmit uncertain writes as new actions. A genuinely new attempt SHALL require a deliberate user action after the original outcome is known. (FR-011)
9. THE System SHALL clearly simulate payment for the four existing methods; the UI SHALL NOT collect real payment credentials. Zero-payable completion SHALL NOT request a method or credential. (FR-012)
10. THE System SHALL distinguish successful, declined, processing, not-required, expired and compensation outcomes using server evidence, with safe status-check/recovery actions and no false confirmation. (FR-013)
11. IF payment is accepted by the server but not yet resolved for the shopper THEN THE System SHALL NOT show processing and compensation as purchase success. (Edge case)
12. THE System SHALL let a browser-only customer complete each of three fixture journeys: guest basket through sign-in to physical purchase; digital-only purchase without an address; and zero-payable completion without payment credentials. Each SHALL produce exactly one confirmed order with the expected server totals and a matching order-history entry. (SC-001)
13. THE System SHALL, in repeated-click, interrupted-response and reload recovery checks for all three protected submission types, produce zero duplicate orders, payments or Buy Again additions. Stale checkout and all non-success payment outcomes SHALL produce zero false purchase confirmations. (SC-003)

### Requirement 5: Review orders and buy again

**User Story:** As a member, I want to find my previous orders, understand their current status, resume an eligible pending payment, or put a previous purchase back in my basket at today's terms, so that I have a customer order-history journey and a way to recover after leaving checkout.

**Priority:** P2

**Notes**

- A member wants to find their previous orders, understand their current
  status, resume an eligible pending payment, or put a previous purchase back
  in their basket at today's terms.
- **Why this priority**: This completes the roadmap's customer order-history
  journey and provides recovery after leaving checkout.
- **Independent Test**: View a member's paginated history and order details,
  resume an eligible pending order, and invoke Buy Again while verifying that
  no new order is placed until a separate checkout.

#### Acceptance Criteria

1. WHILE the member has orders, WHEN they open history and an order THEN THE System SHALL show their own newest-first history and the server's stored item/price/address snapshots and status history; an empty history SHALL be explicitly shown and another member's order SHALL NOT be disclosed.
2. WHILE an order is pending payment, WHEN its owner returns THEN THE System SHALL offer payment only under current server eligibility, and SHALL handle an expired or already-confirmed order without a new charge.
3. WHILE a prior order is eligible, WHEN Buy Again succeeds THEN THE System SHALL make the returned basket reflect today's prices/availability, SHALL NOT copy previous address/coupon/points, and SHALL NOT create a new order or payment.
4. WHILE any prior format cannot be added in full, or a Buy Again result is interrupted, WHEN the operation is rejected or retried THEN THE System SHALL explain the unavailable items or reconcile the original action, and SHALL NOT show a partial success or duplicate basket additions.
5. THE System SHALL let members read paginated own-order history, stored order details and status history, and resume eligible pending payments. F-007 statuses already returned in history SHALL remain readable; cancellation/return operation screens remain deferred. (FR-014)
6. THE System SHALL show Buy Again as the server's all-or-nothing current-price basket result, preserving the no-order/no-payment/no-benefit-copy behavior and explaining unavailable items. (FR-015)

### Requirement 6: Unassigned Functional Requirements

**User Story:** As a shopper using any in-scope screen, I want consistent states, accessibility and preserved business behavior, so that every journey is usable and safe.

**Priority:** Not applicable (cross-cutting; not tied to a single Spec Kit user story)

**Notes**

- FR-016, FR-017 and FR-019 and SC-002, SC-005, SC-006 apply to every story and could not be matched to one. They are listed in the Migration_Report under Unassigned Items. The user story line above is synthesized.

#### Acceptance Criteria

1. THE System SHALL distinguish, in every in-scope data view and form, loading, empty, validation, unauthorized/forbidden, unavailable-service and success states. Errors SHALL offer an appropriate next action, retain safe user inputs where applicable, and never expose secrets or pretend success. (FR-016)
2. THE System SHALL make the in-scope journey keyboard-operable with visible focus, meaningful headings and labels, field-associated errors, and announced cart/payment status changes. It SHALL reflow at 320 CSS pixels, meet at least 4.5:1 normal-text and 3:1 large-text/UI-component contrast, and provide at least 24-by-24 CSS-pixel interactive targets, consistent with the existing accessibility standards. (FR-017)
3. THE System SHALL reuse existing business behavior and preserve existing backend consumers, except for FR-002's explicitly scoped compatible read addition. No existing rule, persistence schema, endpoint or authorization control SHALL be removed or weakened for UI convenience. (FR-019)
4. THE System SHALL pass all acceptance scenarios in US1-US5, including every selectable format adding the correct basket line and Buy Again preserving its all-or-nothing behavior. No database lookup, manual HTTP request or hardcoded fixture identifier SHALL be needed to complete the UI journey. (SC-002)
5. THE System SHALL pass automated accessibility checks with zero serious/critical findings and a manual keyboard/focus review on all in-scope journey pages. At 320 CSS pixels they SHALL have no loss of required content or controls and no page-level horizontal scrolling; FR-017 contrast/target measurements SHALL pass. This evidence is not a blanket accessibility certification. (SC-005)
6. THE System SHALL pass the full selected existing regression suite after the change, and each FR-019 preserved behavior plus the compatible format addition SHALL be linked to actual test evidence. An unrun check SHALL be reported as unrun, not as successful. (SC-006)
7. IF the service is disconnected or unavailable, throttled, forbidden, or returns malformed or unexpected responses THEN THE System SHALL allow safe retry without hiding the failure. (Edge case)

## Unmapped Content

### Scope and Review Boundary

This is a new customer-facing interface over the existing bookstore, not a
replacement for its established business rules. The first slice covers
discovery, registration/sign-in/sign-out, guest/member baskets, saved
addresses, checkout, mock payment, confirmation, order history, and Buy Again.
It satisfies the first increment of DEL-10, not the whole frontend roadmap.

The approved scope includes the minimum compatible catalogue-read addition
needed to identify a selected purchasable format. Current catalogue details
do not supply the identifier required to add that format to the basket;
the finding is documented in [research.md](design.md#research).
Approval of this specification includes planning that narrow addition.
It does not authorize code changes before the plan/tasks approval gates.

**Approval record (2026-12-07)**: The user selected `approve_spec` after
reviewing the scope, artifacts, 16-item quality review, 40-test focused
baseline, format-identity integration gap and unrun checks. This opens the
planning gate only.

**Implementation authorization**: The user subsequently authorized bounded
task sets recorded in [plan.md](design.md) and [tasks.md](tasks.md), most
recently T051–T053 after convergence review. No publication or deployment is
authorized.

**Final acceptance record (2026-12-11)**: At a separate F-009 final-acceptance
gate, the user selected `accept_record_commit` after reviewing the scope,
artifacts, the converged T001–T054 task set, the recorded validation and the
open risks. The F-009-only changes, including the accepted 2026-12-09
architecture updates, were re-verified in an isolated worktree; see
[tasks.md](tasks.md#final-acceptance-record). This acceptance authorizes one
local F-009-only commit. It does not authorize pushing, opening a pull request,
publication or deployment, and it does not accept F-010 or F-011.
Cancellation/return actions, detailed shipment/refund workflows, personalized
recommendations, dedicated entitlement-browsing screens, review reading/submission,
wishlists, and My Writers are deferred UI increments. Existing catalogue
visibility restrictions still apply to every in-scope screen. Operations/admin
screens, live payments, raw card entry, password recovery, email verification,
book downloading/reading, deployment, CI, publication, and delivery-video work
are out of scope. Do not show nonfunctional navigation for deferred features.
