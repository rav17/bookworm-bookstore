# Requirements Document

## Introduction

Migrated from `specs/012-member-recommendations-ui/spec.md`. Feature title: Member Book Recommendations.

**Feature Branch**: Not created.

**Created**: 2026-12-11

**Status**: Specification, plan, and tasks approved. Implementation was
authorized, verified against the acceptance criteria, and accepted. Published
in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1), merged to
`main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer approval
or comments were recorded.

**Input**: The user selected personalized recommendations (CAT-09) as the next
storefront increment. This brings [F-008 story 1](../../../specs/008-personalisation-engagement/spec.md#user-story-1---discover-recommendations-from-order-history-priority-p2)
to shoppers; it does not replace the public curated home section.

### Assumptions

- The existing [recommendations contract](../../../api/openapi.yaml) supplies the
  ordered books and already enforces eligibility and fallback. It supplies
  no per-list origin or purchase explanation. No change to those rules is requested.
- This is a read-only [storefront follow-up](../../../specs/009-frontend-shopping/spec.md).
  Entitlement browsing, reviews, wishlists, My Writers, and changes to
  checkout, order lifecycle, or delivery evidence are outside this increment.

## Glossary

- **Member recommendation list**: The ordered books selected for the signed-in
  shopper, including curated books when personalized matches are unavailable.
- **Suggested book**: A catalogue title with an existing book-detail destination;
  its presence is not proof of any specific past purchase.

## Requirements

### Requirement 1: Find my next book

**User Story:** As a signed-in shopper, I want to open my recommendations from the storefront and choose a suggested title, so that I can read its existing book details without searching for each title.

**Priority:** P1

**Notes**

- A signed-in shopper can open recommendations from the storefront, recognize
  the suggested titles, and choose one to read its existing book details.
- **Why this priority**: It completes the discovery journey for a shopper with
  order history, without requiring them to search for each suggested title.
- **Independent Test**: Give a member two known recommendations in a known
  order. Starting in the storefront, find both in that order and open the
  second book by keyboard.

#### Acceptance Criteria

1. WHILE a member has recommendations, WHEN they open their recommendations THEN THE System SHALL show exactly the supplied titles in the supplied order, and selecting a title SHALL open that book's detail.
2. WHILE a guest opens the member view directly, WHEN the view appears THEN THE System SHALL offer sign-in without showing a private list. The guest can still browse the public home page without signing in.
3. WHILE member A's list is visible or still loading, WHEN A signs out, the session expires, or member B signs in THEN THE System SHALL make A's titles disappear and not reappear, including after a late response or back navigation. Member B sees only the list supplied for B.
4. THE System SHALL provide signed-in shoppers a discoverable recommendations entry separate from the public curated home section, and SHALL let them open the corresponding book detail for each listed title using a keyboard. (FR-001)
5. THE System SHALL display the current member's supplied list, including any curated fallback, in its given order without computing its own rankings, fetching private order details to explain results, or adding titles. (FR-002)
6. THE System SHALL NOT show a guest private recommendations. After sign-out, expiry, or an account switch, previous-member titles SHALL NOT remain visible or be restored by a late result or back navigation. (FR-004)
7. IF a book becomes unavailable between discovery and selection THEN THE System SHALL preserve the existing unavailable-book detail behavior and SHALL NOT reveal restricted details. (Edge case)
8. THE System SHALL, in each of three controlled journeys (history matches, no eligible history, and history without matches), display titles and order that exactly match the supplied list, open the matching detail for each selected title, and SHALL NOT claim a purchase-based explanation in either fallback journey. (SC-001)
9. THE System SHALL, in guest access, sign-out, expiry, and account-switch scenarios, expose zero previous-member titles, including when a previous member's response arrives late. (SC-002)

### Requirement 2: Discover books without a matching order

**User Story:** As a member without a matching order history, I want to explore the curated suggestions available to me, so that I can still discover books to read.

**Priority:** P2

**Notes**

- A member who has not ordered yet, or whose orders yield no eligible matches,
  can still explore the curated suggestions available to them.
- **Why this priority**: Lack of history is a normal shopping state, not an
  error. Shoppers should not be told they bought something they never bought.
- **Independent Test**: Open the member view with a new account whose supplied
  list contains curated books. Follow one to its detail and compare the public
  home section before and after the visit.

#### Acceptance Criteria

1. WHILE there is no eligible history or matches and a nonempty curated fallback exists, WHEN the member opens recommendations THEN THE System SHALL keep the supplied books selectable without a claim that a particular purchase caused them.
2. WHILE a successful result has no titles, WHEN loading ends THEN THE System SHALL explain there are no suggestions and offer ordinary catalogue browsing.
3. WHILE the request fails, WHEN the shopper views the result THEN THE System SHALL show an error with a retry action, not an empty or invented list. A successful retry shows the current member's result.
4. THE System SHALL NOT label an individual list as history-derived or as curated when its origin is not stated. General copy MAY explain both possibilities. (FR-003)
5. THE System SHALL distinguish loading, success with titles, success without titles, and failure. Empty results SHALL lead to catalogue browsing; errors SHALL allow retry. Status and actions SHALL be accessible without a mouse. (FR-005)
6. THE System SHALL NOT alter, by visiting recommendations, the public curated home content, its description, catalogue visibility, or the shopper's basket or orders. (FR-006)
7. WHILE waiting for the first result, THE System SHALL show loading rather than "no suggestions". (Edge case)
8. THE System SHALL, using only a keyboard, let a shopper reach the list, open a result, browse from an empty result, and retry a failed load. Loading, empty, and error states SHALL each have a distinct user-visible message. (SC-003)
9. THE System SHALL, with unchanged catalogue data, keep the public curated section's titles, order, and description identical before and after the member journey, and viewing suggestions SHALL create no basket item or order. (SC-004)
