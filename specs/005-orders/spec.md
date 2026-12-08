# Feature Specification: Orders (F-005)

**Feature Branch**: None created; requirements work on `main`.

**Created**: 2026-12-05

**Status**: Specification approved for technical planning on 2026-12-05; the plan and tasks were reviewed and implementation was approved after cross-artifact analysis.

**Input**: [Delivery roadmap, F-005](../../docs/solution-plan.md#7-delivery-roadmap): ORD-01 through ORD-03 and CAT-10. Build on the [member](../002-member-access/spec.md), [catalogue](../003-catalogue-discovery/spec.md), and [cart](../004-cart-pricing/spec.md) requirements.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Place the order I reviewed (Priority: P1)

A signed-in shopper edits a basket, selects their delivery address where required, and reviews the final amount. Placing the order gives them an order reference and tells them whether payment is still due.

**Why this priority**: The shopper must know exactly what was ordered and must not pay for, or reserve, the same purchase twice.

**Independent Test**: Use a member basket, a saved address and a known stock and points balance. Compare the review, placement receipt, remaining stock, basket and benefits; repeat the placement after losing the first response.

**Acceptance Scenarios**:

1. **Given** merchandise of INR 508, tax of INR 62, free delivery, an eligible INR 100 coupon and ten eligible points, **when** the member reviews, **then** the payable is INR 460 and stock, benefits and order history are unchanged. Quantities, benefits and address can still be changed before placing.
2. **Given** that review is still current, **when** the member places it, **then** exactly one order records the reviewed items, total and selected address, reserves all quantities, redeems the coupon and debits ten points. The receipt says **pending payment**, not paid. The purchased basket selections are cleared.
3. **Given** the member repeats the same submission, including after the basket was cleared, **when** the first placement succeeded, **then** the same reference and original result return, with no new order, reservation or benefit use. Reusing the reference for changed instructions is rejected.
4. **Given** one copy is available across two formats, **when** two members compete for it, **then** at most one can place an order. The unsuccessful member retains their basket and benefits, and no other line of that attempted order is reserved.
5. **Given** an empty basket, an invalid address, or a change to the reviewed selections, prices, stock or benefit eligibility that invalidates the purchase, **when** the member submits, **then** no order is placed or charged and no stock or benefits are taken. The member can correct or review the basket again; there is no silent substitution or price increase.

### User Story 2 - Know what I ordered and its status (Priority: P1)

A member sees their orders in My Orders, opens one to review what was agreed, and distinguishes placement from payment confirmation.

**Why this priority**: A receipt or later change to a book, price or saved address must not obscure the original purchase or expose somebody else's details.

**Independent Test**: Use two members and a previously placed order. Change the current catalogue price and saved address; inspect history, detail and the allowed confirmation step.

**Acceptance Scenarios**:

1. **Given** a new member, **when** they open My Orders, **then** the list is empty. After two placements their newest order appears first; the list and detail show the same reference, time, status and payable.
2. **Given** later changes to a title, format price or address book, **when** the owner opens the order, **then** the original titles, formats, quantities, unit prices, breakdown and delivery details are unchanged. A guest or a different member cannot view or change it.
3. **Given** a pending order, **when** a trusted successful payment outcome is supplied, **then** it becomes confirmed exactly once and records the confirmation time. A shopper cannot declare an order paid; a duplicate outcome or an invalid transition cannot cause another reservation, debit or confirmation entry. Charging and producing a real payment outcome belong to F-006.
4. **Given** an unpaid order placed at 10:00 with one reserved copy, one coupon and ten points, **when** the clock reads 10:14:59, **then** the hold still applies. At 10:15:00 it expires: the order stays in history as expired, the copy and ten points are restored, and this order no longer counts as a use of that coupon. Repeating expiry does not restore anything twice. An order confirmed before 10:15 is not released.

### User Story 3 - Buy Again without placing another order (Priority: P2)

A member uses their own order history to select the same formats for a new basket and can review today's availability and prices before deciding to place another order.

**Why this priority**: Repeat buying saves the member a search, but their previous price or discount is not a promise for a new purchase.

**Independent Test**: Start with an old order, a current basket and changed prices or availability. Compare the resulting basket with both the original basket and the unchanged order.

**Acceptance Scenarios**:

1. **Given** a prior confirmed order for two copies and one already in the basket, **when** all three are available and the member chooses Buy Again, **then** the basket shows three at today's price. No old address or benefits are copied, no stock or benefits are consumed, and no order is placed.
2. **Given** a prior order for two formats and enough stock for only one, **when** Buy Again is requested, **then** neither line is added, the shopper is told which selection cannot be added in full, and both the existing basket and original order are unchanged.

### Edge Cases

- A guest may keep a basket but cannot place an order. Another member's address or order reference must not disclose its owner's details.
- Quantities of different formats of the same book compete for the same stock. Two simultaneous submissions using one placement reference must never both succeed as different orders.
- A new selection of the same book later in the basket must not be cleared by a replay of an earlier placement. A retry already in progress must invite waiting/retrying, not appear as a second success.
- A pending order can be abandoned. Holding scarce stock or spent benefits indefinitely is not an acceptable fallback.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001 (ORD-01, D-5)**: Only the signed-in member may review checkout and place their own nonempty basket. A basket containing a physical item requires one of that member's saved addresses. Proposed default: no delivery address is required for digital-only purchases. Neither the submitting shopper nor an order reference establishes ownership of someone else's basket, address or order.
- **FR-002 (ORD-01)**: Before placement, the member can change the basket and selected address and see a fresh, itemized review under the F-004 pricing rules. Prices, totals, stock and balances supplied by a shopper cannot override bookstore values. Placement must not accept terms different from the ones the member reviewed without a new review. Order lines and delivery details are not editable after placement in this slice.
- **FR-003 (ORD-01)**: Successful placement must record the order and its original amounts, reserve all lines against current shared stock, consume eligible benefits once, and clear the purchased basket selections together. If any part fails, none takes effect. Cart previews remain non-consuming.
- **FR-004 (ORD-01)**: Every placement requires a member-specific submission reference. Repeating the same instructions with it yields at most one purchase and returns the original placement result once complete. A missing reference or reuse for different instructions is rejected. Different members' references cannot disclose or affect each other's orders.
- **FR-005 (ORD-02)**: New orders start pending payment. Placement acknowledges receipt; only a trusted payment success can confirm the pending order. Record when each accepted status change occurred. Reject unauthorized and out-of-order transitions without changing history. Repeated confirmation cannot duplicate its effects. No payment collection or public status override is in scope.
- **FR-006 (ORD-01/02)**: An order may be confirmed only while pending and strictly before 15 minutes from placement, measured by the bookstore's clock. At the deadline an unpaid order expires. Release its stock, restore its points and reverse its coupon use together, exactly once; ordinary coupon eligibility rules still apply. Confirmation and expiry must never both take effect. Keep the expired order in history. A late success must not silently confirm it or reclaim stock assigned to another order. Resolution of an actual external financial outcome belongs to F-006.
- **FR-007 (ORD-03)**: A member can list only their orders (newest first) and retrieve their own original order details, price breakdown, selected delivery details where applicable, status and dated status history. A missing or inaccessible order reveals no private information. Later catalogue, basket and address-book edits do not rewrite a placed order.
- **FR-008 (CAT-10)**: Buy Again on the member's own confirmed purchase adds the previously ordered formats and quantities to their current basket at today's terms. It must not change the historical order, place another order, reserve stock, or copy the old address, coupon or points.
- **FR-009 (CAT-10)**: Buy Again is all-or-nothing. If any prior format is no longer offered or cannot be added in full alongside the current basket, identify the affected formats and leave the entire basket unchanged. Never cap a quantity, substitute a format or remove unrelated selections.

### Key Entities

- **Checkout review**: The member's selected quantities, benefits, applicable delivery details and itemized amount they agree to before placement.
- **Order**: One member's purchase reference, original item and delivery details, totals, placement time, current status and dated status changes.
- **Placement reference**: Identifies one intended submission for one member so retries can be distinguished from a new purchase.
- **Reservation and benefit use**: The copies set aside for the order and any one-use coupon or points consumed; distinguish these from non-consuming basket previews.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The INR 460 example produces identical figures at review, placement and in history. Before placement there are zero stock or benefit changes; after success the observed changes equal exactly the quantities and benefits on that order.
- **SC-002**: For two simultaneous buyers of the last copy, exactly one succeeds when all other conditions are valid. Available stock ends at zero, never negative; the other buyer loses no stock, coupon or points. With two identical placement attempts by one buyer there is exactly one order reference and one set of changes.
- **SC-003**: Empty baskets, invalid addresses, stale reviews, missing submission references and conflicting reuse yield zero unintended orders or side effects. Two independent members cannot read or modify each other's addresses or orders through checkout, history or Buy Again.
- **SC-004**: For a member with two orders, each appears once with its original amounts after catalogue/address edits. A pending purchase shows no confirmation until trusted success; repeated success produces exactly one confirmation. Verify the 14:59/15:00 boundary in US2: after expiry there are zero net reserved copies, spent points or coupon uses for the expired order, even after a retry. No order is both confirmed and expired.
- **SC-005**: Buy Again produces zero new orders, zero stock changes and zero benefit usage. The available case in US3 shows three copies at today's price; the unavailable case identifies each affected format and changes zero basket lines.

## Assumptions

- Proposed for review: "modify order" means edit checkout before placement, not change an already placed purchase. Clear only the basket selections that were ordered. Buy Again applies to confirmed purchases, not abandoned unpaid attempts.
- F-005 owns the order-side confirmation rule and receipt. Gateway integration, charging, payment methods and payment-success messages are F-006. Shipping, cancellation, return and refunds are F-007 or later. The customer UI is F-009. No card data, payment simulator, deployment or diagram authoring is part of this specification.
- Preserve guest/member cart isolation, existing sign-in and address ownership, and catalogue read behavior. The [brownfield baseline](./research.md) establishes those tested dependencies, not that Orders already works.
