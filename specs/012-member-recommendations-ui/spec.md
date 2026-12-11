# Feature Specification: Member Book Recommendations

**Feature Branch**: Not created.

**Created**: 2026-12-11

**Status**: Specification, plan, and tasks approved. Implementation was
authorized, verified against the acceptance criteria, and accepted. Published
in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1), merged to
`main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer approval
or comments were recorded.

**Input**: The user selected personalized recommendations (CAT-09) as the next
storefront increment. This brings [F-008 story 1](../008-personalisation-engagement/spec.md#user-story-1---discover-recommendations-from-order-history-priority-p2)
to shoppers; it does not replace the public curated home section.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find my next book (Priority: P1)

A signed-in shopper can open recommendations from the storefront, recognize
the suggested titles, and choose one to read its existing book details.

**Why this priority**: It completes the discovery journey for a shopper with
order history, without requiring them to search for each suggested title.

**Independent Test**: Give a member two known recommendations in a known
order. Starting in the storefront, find both in that order and open the
second book by keyboard.

**Acceptance Scenarios**:

1. **Given** a member has recommendations, **when** they open their recommendations,
   **then** the view shows exactly the supplied titles in the supplied order;
   selecting a title opens that book's detail.
2. **Given** a guest opens the member view directly, **when** the view appears,
   **then** it offers sign-in without showing a private list. The guest can
   still browse the public home page without signing in.
3. **Given** member A's list is visible or still loading, **when** A signs out,
   the session expires, or member B signs in, **then** A's titles disappear
   and do not reappear, including after a late response or back navigation.
   Member B sees only the list supplied for B.

### User Story 2 - Discover books without a matching order (Priority: P2)

A member who has not ordered yet, or whose orders yield no eligible matches,
can still explore the curated suggestions available to them.

**Why this priority**: Lack of history is a normal shopping state, not an
error. Shoppers should not be told they bought something they never bought.

**Independent Test**: Open the member view with a new account whose supplied
list contains curated books. Follow one to its detail and compare the public
home section before and after the visit.

**Acceptance Scenarios**:

1. **Given** no eligible history or matches and a nonempty curated fallback,
   **when** the member opens recommendations, **then** the supplied books
   remain selectable without a claim that a particular purchase caused them.
2. **Given** a successful result with no titles, **when** loading ends,
   **then** the view explains there are no suggestions and offers ordinary
   catalogue browsing.
3. **Given** the request fails, **when** the shopper views the result,
   **then** they see an error with a retry action, not an empty or invented
   list. A successful retry shows the current member's result.

### Edge Cases

- While waiting for the first result, show loading rather than "no suggestions."
- Books can become unavailable between discovery and selection. Preserve the
  existing unavailable-book detail behavior; do not reveal restricted details.
- Switching accounts need not produce different titles: both members can
  legitimately receive the same curated books. Verify isolation with accounts
  whose expected lists are distinct as well.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Signed-in shoppers MUST have a discoverable recommendations entry
  separate from the public curated home section and be able to open the corresponding
  book detail for each listed title using a keyboard.
- **FR-002**: The storefront MUST display the current member's supplied list,
  including any curated fallback, in its given order without computing its own
  rankings, fetching private order details to explain results, or adding titles.
- **FR-003**: The view MUST NOT label an individual list as history-derived or
  as curated when its origin is not stated. General copy may explain both possibilities.
- **FR-004**: A guest MUST NOT see private recommendations. After sign-out,
  expiry, or an account switch, previous-member titles MUST NOT remain visible
  or be restored by a late result or back navigation.
- **FR-005**: The view MUST distinguish loading, success with titles, success
  without titles, and failure. Empty results MUST lead to catalogue browsing;
  errors MUST allow retry. Status and actions MUST be accessible without a mouse.
- **FR-006**: Visiting recommendations MUST NOT alter the public curated home
  content, its description, catalogue visibility, or the shopper's basket or orders.

### Key Entities

- **Member recommendation list**: The ordered books selected for the signed-in
  shopper, including curated books when personalized matches are unavailable.
- **Suggested book**: A catalogue title with an existing book-detail destination;
  its presence is not proof of any specific past purchase.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In each of three controlled journeys (history matches, no
  eligible history, and history without matches), displayed titles and order
  exactly match the supplied list. Each selected title opens the matching
  detail, and neither fallback journey claims a purchase-based explanation.
- **SC-002**: Guest access, sign-out, expiry, and account-switch scenarios
  expose zero previous-member titles, including when a previous member's
  response arrives late.
- **SC-003**: Using only a keyboard, a shopper can reach the list, open a
  result, browse from an empty result, and retry a failed load. Loading,
  empty, and error states each have a distinct user-visible message.
- **SC-004**: With unchanged catalogue data, the public curated section has
  identical titles, order, and description before and after the member journey.
  Viewing suggestions creates no basket item or order.

## Assumptions

- The existing [recommendations contract](../../api/openapi.yaml) supplies the
  ordered books and already enforces eligibility and fallback. It supplies
  no per-list origin or purchase explanation. No change to those rules is requested.
- This is a read-only [storefront follow-up](../009-frontend-shopping/spec.md).
  Entitlement browsing, reviews, wishlists, My Writers, and changes to
  checkout, order lifecycle, or delivery evidence are outside this increment.
