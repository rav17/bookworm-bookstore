# Feature Specification: Personalisation & Engagement

**Feature Branch**: `008-personalisation-engagement`

**Created**: 2026-12-06

**Status**: Draft

**Input**: Next roadmap item: F-008 Personalisation & Engagement (CAT-07, CAT-09, ENG-01–03), from `docs/solution-plan.md` section 7.

## Clarifications

### Session 2026-12-06

- Q: What should grant a member access to a restricted book? (FR-004) → A:
  Use explicit member-to-book/content access grants, separate from account
  roles.
- Q: How should F-008 receive the explicit content-access grants it checks?
  (FR-004) → A: Use preconfigured grants; F-008 does not create or issue them.
- Q: When no personalized recommendations are available, what should members
  see, and should F-003’s curated “Recommended for You” section remain
  unchanged? (FR-002) → A: Fall back to curated books while keeping the F-003
  section unchanged.
- Q: What review policy should F-008 apply before a rating or review appears
  on a book? (FR-005) → A: Require a completed purchase; allow one current
  review per member per book; use a 1–5 rating and a 100-character text limit;
  show accepted reviews immediately without a moderation workflow.
- Q: How should F-008 handle books whose details require an entitlement? →
  A: Distinguish public books from entitlement-only books; existing books
  remain public by default, while restricted books are omitted from public
  browse and detail results and shown only to members with an active explicit
  grant.
- Q: Should book-detail review information be embedded in the F-008 book-detail response or provided separately? → A: Keep the F-003 BookDetail response unchanged; the book-detail view obtains review and rating information from the separate public review-reading endpoint, and F-009 owns screen integration.

## User Scenarios & Testing

### User Story 1 - Discover recommendations from order history (Priority: P2)

A signed-in member wants book recommendations informed by their own order
history so that they can discover books related to their interests.

**Why this priority**: The roadmap includes order-history recommendations as
part of F-008, while classifying them as a Could requirement.

**Independent Test**: Use two member accounts with different order histories
and verify that each member receives recommendations based only on their own
history.

**Acceptance Scenarios**:

1. **Given** a member has eligible order history and eligible catalogue books,
   **When** the member requests recommendations, **Then** the results are
   informed by that member's order history.
2. **Given** a member has no eligible history or no matching books,
   **When** the member requests recommendations, **Then** the system follows
   the curated-books fallback while the F-003 curated section remains
   unchanged.
3. **Given** two members have different order histories, **When** each requests
   recommendations, **Then** neither response reveals or uses the other
   member's private history.

### User Story 2 - Browse books by entitlement (Priority: P2)

A member wants to browse books available to them under their granted
entitlements, without being shown restricted books as available.

**Why this priority**: CAT-07 is included in the F-008 roadmap scope but has
not yet been defined beyond “Browse catalog by entitlement.”

**Independent Test**: Compare catalogue results for members with different
entitlements and verify that each result set respects the approved access
rules.

**Acceptance Scenarios**:

1. **Given** an entitlement grants access to a set of books, **When** a member
   browses that entitlement, **Then** only books allowed by the approved rules
   are returned.
2. **Given** a book is entitlement-only and a visitor or member lacks an
   active grant, **When** they browse the public catalogue or request its
   details, **Then** the book is omitted or not found and its restricted
   details are not disclosed.
3. **Given** a book is public, **When** an
   unauthenticated visitor browses the existing public catalogue, **Then**
   existing public catalogue behavior is preserved.

### User Story 3 - Read and contribute book reviews (Priority: P2)

A member wants to read book ratings and reviews and, when permitted, contribute
their own rating and review.

**Why this priority**: Reviews and ratings are listed in the F-008 roadmap as
ENG-01..03 wireframe requirements, but are classified as Could.

**Independent Test**: Submit a review for a purchased book, view its review
information, and verify that a member without a completed purchase cannot
submit one.

**Acceptance Scenarios**:

1. **Given** a member has completed a purchase of a book, **When** they submit
   a valid 1–5 rating and a review of at most 100 characters, **Then** one
   current review is associated with that member and book and is displayed
   immediately.
2. **Given** a member has not completed a purchase of a book or submits an
   invalid rating or overlong review, **When** they submit a review, **Then**
   it is rejected without changing the displayed rating information.
3. **Given** a visitor reads book details, **When** reviews are available,
   **Then** the book-detail view obtains and shows the approved public review
   and rating information through the separate review-reading endpoint without
   disclosing private member data.

### User Story 4 - Keep a wishlist and follow writers (Priority: P2)

A signed-in member wants to save books to a wishlist and follow writers so
that these interests are available when they return.

**Why this priority**: Wishlist and “My Writers” are included in the roadmap
from the product wireframe, as Could requirements.

**Independent Test**: Save and remove a book, follow and unfollow a writer,
then verify the member's lists persist and remain private to that member.

**Acceptance Scenarios**:

1. **Given** a signed-in member views a book, **When** they add or remove it
   from their wishlist, **Then** their saved list reflects the change.
2. **Given** a signed-in member views a writer, **When** they follow or unfollow
   that writer, **Then** their “My Writers” list reflects the change.
3. **Given** a member has saved books or followed writers, **When** another
   member attempts to access or change those lists, **Then** the first
   member's private lists remain unavailable to the other member.
4. **Given** a saved book or followed writer is no longer available, **When**
   the member views their list, **Then** the unavailable item is handled
   without exposing another member's data or breaking the remaining list.

### Edge Cases

- A member has no completed orders, or their order history has no eligible
  recommendations.
- All otherwise eligible recommendations have become unavailable.
- An entitlement grants access to no books, expires, or changes while a member
  is browsing; the public catalogue still omits entitlement-only books.
- A member submits a duplicate review or repeats a save/follow action.
- A member already has a current review for the same book.
- A book or writer is removed after being saved or followed.
- A member loses access or signs out while attempting to read or change private
  lists.
- A review is missing required content, exceeds the approved limit, or fails an
  approved eligibility rule.

## Requirements

### Functional Requirements

- **FR-001**: The system MUST provide signed-in members with book
  recommendations informed only by their own eligible order history.
- **FR-002**: When no eligible personalized recommendations are available,
  the system MUST use curated “Recommended for You” books as the fallback and
  MUST keep the existing F-003 curated section unchanged.
- **FR-003**: The system MUST distinguish public books from entitlement-only
  books. Existing catalogue books MUST remain public by default, and F-008
  MUST let signed-in members browse entitlement-only books available to them.
- **FR-004**: The system MUST require an active explicit member-to-book/content
  grant to include an entitlement-only book in member browsing or disclose its
  restricted details. Public catalogue reads MUST omit entitlement-only books.
  Account roles alone MUST NOT grant access. F-008 MUST use preconfigured
  grants and MUST NOT add grant-creation or grant-issuance workflows.
- **FR-005**: The system MUST allow only members with a completed purchase of
  a book to submit one current review per member per book. A review MUST
  include a 1–5 rating, MAY include text up to 100 characters, and MUST be
  displayed immediately after submission. F-008 does not include a moderation
  workflow.
- **FR-006**: The system MUST present available book ratings and reviews
  according to the approved visibility rules without exposing private member
  information.
- **FR-007**: The system MUST let signed-in members add books to and remove
  books from their own wishlist.
- **FR-008**: The system MUST let signed-in members follow writers and remove
  writers from their own “My Writers” list.
- **FR-009**: The system MUST keep order-history recommendations, wishlist
  entries, and followed-writer lists isolated to their owning member.
- **FR-010**: The system MUST preserve F-003 public browsing and curated
  home-section behavior for public books. Public search, detail, related-book,
  and home-section responses MUST NOT disclose entitlement-only books.
- **FR-011**: The system MUST handle unavailable or removed books and writers
  without exposing another member's private information or preventing access
  to the remaining list.

### Key Entities

- **Member**: The account whose order history, reviews, wishlist, and followed
  writers are associated with it.
- **Order history**: A member's prior orders that may inform recommendations.
- **Entitlement**: A preconfigured grant that determines which catalogue books
  a member may access.
- **Book access policy**: Whether a book is public or entitlement-only;
  existing books are public by default.
- **Recommendation**: A book suggested to a member based on that member's
  eligible history or the approved fallback.
- **Review**: A member's rating and written assessment of a book, subject to
  approved submission and display rules.
- **Wishlist entry**: A member's saved book.
- **Followed writer**: A writer/author profile saved by a member in “My
  Writers.”

## Success Criteria

### Measurable Outcomes

- **SC-001**: In test scenarios with distinct member histories, 100% of
  personalized recommendations are derived from the requesting member's own
  eligible history or the approved fallback; no other member's history is
  revealed or used.
- **SC-002**: For every approved entitlement test case, member catalogue
  results and restricted-book access match the entitlement rule; public
  catalogue reads and members without active grants disclose no
  entitlement-only book details.
- **SC-003**: Members can save and later retrieve their own wishlist and
  followed-writer entries, while 100% of cross-member access attempts fail.
- **SC-004**: Reviews accepted under the approved rules appear on the
  corresponding book's public details, and rejected reviews do not change its
  displayed rating information.

## Assumptions

- The roadmap's F-008 scope is the authority for this draft: CAT-07, CAT-09,
  and ENG-01..03. The roadmap classifies these as Could requirements and does
  not rank the capabilities against one another.
- F-002 member identity, F-003 catalogue/books/writers and curated home
  sections, and F-005 order history are existing dependencies.
- F-008 evaluates preconfigured explicit member-to-content grants; it does not
  add grant creation, administration, purchase-triggered issuance, or
  subscription-based issuance.
- F-008 describes backend behavior; customer-facing screens remain in F-009.
- Wishlist and “My Writers” are private, member-owned lists. “Writers” refers
  to writer/author profiles in the existing catalogue.
- Books are public unless explicitly classified as entitlement-only. F-008
  consumes preconfigured active grants and does not create or issue them.
- The F-003 “Recommended for You” section remains curated and
  non-personalized; F-008 uses curated books only as a fallback for its
  separate personalized recommendations.
- The wireframe's “0/100” review box is treated as a 100-character limit.
  Reviews require a completed purchase and are displayed immediately without
  a separate moderation workflow.

## Source References

- `docs/solution-plan.md` sections 2 and 7: CAT-07, CAT-09, ENG-01..03 and
  the F-008 roadmap scope.
- `docs/solution-plan.md` observations O-7, O-9, and O-11: open review,
  entitlement, and wireframe scope details.
- `specs/003-catalogue-discovery/spec.md`: F-003's existing curated home
  sections are explicitly non-personalized.
- `specs/005-orders/spec.md`: order history is a prerequisite; purchase
  recommendations are later work.
