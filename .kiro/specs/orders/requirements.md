# Requirements Document

## Introduction

Migrated from `specs/005-orders/spec.md`. Feature title: Orders (F-005).

**Feature Branch**: None created; requirements work on `main`.

**Created**: 2026-12-05

**Status**: Specification approved for technical planning on 2026-12-05; the plan and tasks were reviewed and implementation was approved after cross-artifact analysis.

**Input**: [Delivery roadmap, F-005](../../../docs/solution-plan.md#7-delivery-roadmap): ORD-01 through ORD-03 and CAT-10. Build on the [member](../../../specs/002-member-access/spec.md), [catalogue](../../../specs/003-catalogue-discovery/spec.md), and [cart](../../../specs/004-cart-pricing/spec.md) requirements.

### Assumptions

- Proposed for review: "modify order" means edit checkout before placement, not change an already placed purchase. Clear only the basket selections that were ordered. Buy Again applies to confirmed purchases, not abandoned unpaid attempts.
- F-005 owns the order-side confirmation rule and receipt. Gateway integration, charging, payment methods and payment-success messages are F-006. Shipping, cancellation, return and refunds are F-007 or later. The customer UI is F-009. No card data, payment simulator, deployment or diagram authoring is part of this specification.
- Preserve guest/member cart isolation, existing sign-in and address ownership, and catalogue read behavior. The [brownfield baseline](design.md#research) establishes those tested dependencies, not that Orders already works.

## Glossary

- **Checkout review**: The member's selected quantities, benefits, applicable delivery details and itemized amount they agree to before placement.
- **Order**: One member's purchase reference, original item and delivery details, totals, placement time, current status and dated status changes.
- **Placement reference**: Identifies one intended submission for one member so retries can be distinguished from a new purchase.
- **Reservation and benefit use**: The copies set aside for the order and any one-use coupon or points consumed; distinguish these from non-consuming basket previews.

## Requirements

### Requirement 1: Place the order I reviewed

**User Story:** As a signed-in shopper, I want to edit a basket, select my delivery address where required, review the final amount and place the order, so that I know exactly what was ordered and whether payment is still due, without paying for or reserving the same purchase twice.

**Priority:** P1

**Notes**

- A signed-in shopper edits a basket, selects their delivery address where required, and reviews the final amount. Placing the order gives them an order reference and tells them whether payment is still due.
- **Why this priority**: The shopper must know exactly what was ordered and must not pay for, or reserve, the same purchase twice.
- **Independent Test**: Use a member basket, a saved address and a known stock and points balance. Compare the review, placement receipt, remaining stock, basket and benefits; repeat the placement after losing the first response.

#### Acceptance Criteria

1. WHILE merchandise is INR 508, tax is INR 62, delivery is free, and an eligible INR 100 coupon and ten eligible points apply, WHEN the member reviews THEN THE System SHALL show a payable of INR 460 and leave stock, benefits and order history unchanged. Quantities, benefits and address can still be changed before placing.
2. WHILE that review is still current, WHEN the member places it THEN THE System SHALL record exactly one order with the reviewed items, total and selected address, reserve all quantities, redeem the coupon and debit ten points. The receipt SHALL say **pending payment**, not paid. The purchased basket selections SHALL be cleared.
3. WHILE the first placement succeeded, WHEN the member repeats the same submission, including after the basket was cleared, THEN THE System SHALL return the same reference and original result, with no new order, reservation or benefit use. Reusing the reference for changed instructions SHALL be rejected.
4. WHILE one copy is available across two formats, WHEN two members compete for it THEN THE System SHALL let at most one place an order. The unsuccessful member SHALL retain their basket and benefits, and no other line of that attempted order SHALL be reserved.
5. WHILE the basket is empty, the address is invalid, or the reviewed selections, prices, stock or benefit eligibility have changed so that the purchase is invalidated, WHEN the member submits THEN THE System SHALL place and charge no order and take no stock or benefits. The member can correct or review the basket again; there SHALL be no silent substitution or price increase.
6. THE System SHALL let only the signed-in member review checkout and place their own nonempty basket. A basket containing a physical item SHALL require one of that member's saved addresses. Proposed default: no delivery address is required for digital-only purchases. Neither the submitting shopper nor an order reference SHALL establish ownership of someone else's basket, address or order. (FR-001)
7. THE System SHALL, before placement, let the member change the basket and selected address and see a fresh, itemized review under the F-004 pricing rules. Prices, totals, stock and balances supplied by a shopper SHALL NOT override bookstore values. Placement SHALL NOT accept terms different from the ones the member reviewed without a new review. Order lines and delivery details are not editable after placement in this slice. (FR-002)
8. THE System SHALL, on successful placement, record the order and its original amounts, reserve all lines against current shared stock, consume eligible benefits once, and clear the purchased basket selections together. If any part fails, none SHALL take effect. Cart previews SHALL remain non-consuming. (FR-003)
9. THE System SHALL require every placement to have a member-specific submission reference. Repeating the same instructions with it SHALL yield at most one purchase and return the original placement result once complete. A missing reference or reuse for different instructions SHALL be rejected. Different members' references SHALL NOT disclose or affect each other's orders. (FR-004)
10. IF a guest keeps a basket THEN THE System SHALL NOT let the guest place an order, and another member's address or order reference SHALL NOT disclose its owner's details. (Edge case)
11. IF quantities of different formats of the same book compete for the same stock, or two simultaneous submissions use one placement reference THEN THE System SHALL NOT let both succeed as different orders. (Edge case)
12. IF a new selection of the same book is added later in the basket THEN THE System SHALL NOT clear it on a replay of an earlier placement, and a retry already in progress SHALL invite waiting/retrying and SHALL NOT appear as a second success. (Edge case)
13. THE System SHALL produce, for the INR 460 example, identical figures at review, placement and in history. Before placement there SHALL be zero stock or benefit changes; after success the observed changes SHALL equal exactly the quantities and benefits on that order. (SC-001)
14. THE System SHALL, for two simultaneous buyers of the last copy, let exactly one succeed when all other conditions are valid. Available stock SHALL end at zero, never negative; the other buyer SHALL lose no stock, coupon or points. With two identical placement attempts by one buyer there SHALL be exactly one order reference and one set of changes. (SC-002)
15. THE System SHALL, for empty baskets, invalid addresses, stale reviews, missing submission references and conflicting reuse, yield zero unintended orders or side effects. Two independent members SHALL NOT be able to read or modify each other's addresses or orders through checkout, history or Buy Again. (SC-003)

### Requirement 2: Know what I ordered and its status

**User Story:** As a member, I want to see my orders in My Orders, review what was agreed, and distinguish placement from payment confirmation, so that a receipt or a later change to a book, price or saved address does not obscure the original purchase or expose someone else's details.

**Priority:** P1

**Notes**

- A member sees their orders in My Orders, opens one to review what was agreed, and distinguishes placement from payment confirmation.
- **Why this priority**: A receipt or later change to a book, price or saved address must not obscure the original purchase or expose somebody else's details.
- **Independent Test**: Use two members and a previously placed order. Change the current catalogue price and saved address; inspect history, detail and the allowed confirmation step.

#### Acceptance Criteria

1. WHILE a member is new, WHEN they open My Orders THEN THE System SHALL show an empty list. After two placements their newest order SHALL appear first; the list and detail SHALL show the same reference, time, status and payable.
2. WHILE titles, format prices or the address book have changed later, WHEN the owner opens the order THEN THE System SHALL leave the original titles, formats, quantities, unit prices, breakdown and delivery details unchanged. A guest or a different member SHALL NOT be able to view or change it.
3. WHILE an order is pending, WHEN a trusted successful payment outcome is supplied THEN THE System SHALL confirm it exactly once and record the confirmation time. A shopper SHALL NOT be able to declare an order paid; a duplicate outcome or an invalid transition SHALL NOT cause another reservation, debit or confirmation entry. Charging and producing a real payment outcome belong to F-006.
4. WHILE an unpaid order was placed at 10:00 with one reserved copy, one coupon and ten points, WHEN the clock reads 10:14:59 THEN THE System SHALL still apply the hold. At 10:15:00 it SHALL expire: the order SHALL stay in history as expired, the copy and ten points SHALL be restored, and this order SHALL no longer count as a use of that coupon. Repeating expiry SHALL NOT restore anything twice. An order confirmed before 10:15 SHALL NOT be released.
5. THE System SHALL start new orders as pending payment. Placement acknowledges receipt; only a trusted payment success SHALL confirm the pending order. Each accepted status change SHALL have its time recorded. Unauthorized and out-of-order transitions SHALL be rejected without changing history. Repeated confirmation SHALL NOT duplicate its effects. No payment collection or public status override is in scope. (FR-005)
6. THE System SHALL confirm an order only while pending and strictly before 15 minutes from placement, measured by the bookstore's clock. At the deadline an unpaid order SHALL expire. Its stock SHALL be released, its points restored and its coupon use reversed together, exactly once; ordinary coupon eligibility rules still apply. Confirmation and expiry SHALL NOT both take effect. The expired order SHALL be kept in history. A late success SHALL NOT silently confirm it or reclaim stock assigned to another order. Resolution of an actual external financial outcome belongs to F-006. (FR-006)
7. THE System SHALL let a member list only their orders (newest first) and retrieve their own original order details, price breakdown, selected delivery details where applicable, status and dated status history. A missing or inaccessible order SHALL reveal no private information. Later catalogue, basket and address-book edits SHALL NOT rewrite a placed order. (FR-007)
8. IF a pending order is abandoned THEN THE System SHALL NOT hold scarce stock or spent benefits indefinitely. (Edge case)
9. THE System SHALL, for a member with two orders, show each once with its original amounts after catalogue/address edits. A pending purchase SHALL show no confirmation until trusted success; repeated success SHALL produce exactly one confirmation. At the 14:59/15:00 boundary in this requirement's fourth criterion, after expiry there SHALL be zero net reserved copies, spent points or coupon uses for the expired order, even after a retry. No order SHALL be both confirmed and expired. (SC-004)

### Requirement 3: Buy Again without placing another order

**User Story:** As a member, I want to use my own order history to select the same formats for a new basket and review today's availability and prices, so that I save a search without my previous price or discount being treated as a promise for a new purchase.

**Priority:** P2

**Notes**

- A member uses their own order history to select the same formats for a new basket and can review today's availability and prices before deciding to place another order.
- **Why this priority**: Repeat buying saves the member a search, but their previous price or discount is not a promise for a new purchase.
- **Independent Test**: Start with an old order, a current basket and changed prices or availability. Compare the resulting basket with both the original basket and the unchanged order.

#### Acceptance Criteria

1. WHILE a prior confirmed order has two copies and one is already in the basket and all three are available, WHEN the member chooses Buy Again THEN THE System SHALL show the basket with three at today's price. No old address or benefits SHALL be copied, no stock or benefits SHALL be consumed, and no order SHALL be placed.
2. WHILE a prior order has two formats and there is enough stock for only one, WHEN Buy Again is requested THEN THE System SHALL add neither line, tell the shopper which selection cannot be added in full, and leave both the existing basket and original order unchanged.
3. THE System SHALL, on Buy Again for the member's own confirmed purchase, add the previously ordered formats and quantities to their current basket at today's terms. It SHALL NOT change the historical order, place another order, reserve stock, or copy the old address, coupon or points. (FR-008)
4. THE System SHALL make Buy Again all-or-nothing. If any prior format is no longer offered or cannot be added in full alongside the current basket, it SHALL identify the affected formats and leave the entire basket unchanged. It SHALL NOT cap a quantity, substitute a format or remove unrelated selections. (FR-009)
5. THE System SHALL, on Buy Again, produce zero new orders, zero stock changes and zero benefit usage. The available case in this requirement's first criterion SHALL show three copies at today's price; the unavailable case SHALL identify each affected format and change zero basket lines. (SC-005)
