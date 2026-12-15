# Requirements Document

## Introduction

Migrated from `specs/004-cart-pricing/spec.md`. Feature title: Cart & Pricing (F-004).

**Feature Branch**: Not created; requirements work on `main`.

**Created**: 2026-12-04

**Status**: Requirements approved for planning on 2026-12-04 after review of scope, pricing examples, baseline results and demo-policy limitations. The user approved the revised plan and tasks and authorized implementation on 2026-12-04.

**Input**: Next milestone in the [approved solution roadmap](../../../docs/solution-plan.md): CRT-01 through CRT-05, with guest access per D-5 and pricing defaults to confirm per D-6.

### Assumptions

- [F-002](../../../specs/002-member-access/spec.md) provides member identity and sign-in; [F-003](../../../specs/003-catalogue-discovery/spec.md) provides format-specific prices and book-level availability. The catalogue's advertised starting price is not a cart price for every format.
- On 2026-12-04 the user delegated the three policy choices. This draft uses the sign-in merge, demo pricing and preview-only benefits described above. These are project decisions, not legal tax guidance or rules attributed to the brief. The INR 149/359 prices are acceptance examples, not required changes to catalogue seed prices.
- F-004 provides cart behavior and price information, including the badge count. F-005 owns order placement and reservation, F-006 payments, F-007 shipping operations and cancellation, and F-009 the customer-facing screens. Coupon administration, points earning and wallet management are not new customer journeys in this slice.

## Glossary

- **Basket and line**: A guest's or member's selection; each line combines one book, one format, and a quantity.
- **Price breakdown**: The current amounts explaining how catalogue prices, charges and benefits produce the amount payable.
- **Coupon and points selection**: The promotion and number of points a member wants to use; eligibility depends on the offer and the member's available benefits, not on a claimed balance.

## Requirements

### Requirement 1: Build and edit my basket

**User Story:** As a visitor or signed-in member, I want to select a book and format, choose how many copies to buy, and return to the same basket, so that I have a private selection of books before a price or order is meaningful.

**Priority:** P1

**Notes**

- A visitor can select a book and format, choose how many copies to buy, and come back to the same basket during the guest session. A signed-in member can resume their own basket after signing out and signing back in.
- **Why this priority**: A shopper needs a private selection of books before a price or order is meaningful.
- **Independent Test**: Use two separate guest sessions and two member accounts. Add, change and remove selections in one basket; compare its contents, count and ownership before and after signing in and out.

#### Acceptance Criteria

1. WHILE a basket is empty, WHEN a guest adds two copies of one format and one of another THEN THE System SHALL show two lines and a count of three. Adding the first format again SHALL increment its line, not the number of lines.
2. WHILE a line has three copies, WHEN the shopper sets its quantity to one and then removes it THEN THE System SHALL reduce the count by two and then one. Removing the last line SHALL return an empty basket with no delivery fee and zero payable.
3. WHILE a guest has two copies and a member has two copies of the same format with three in stock, WHEN the guest signs into that account THEN THE System SHALL show the member one line of four, flagged for correction. Retrying sign-in SHALL still show four. Unrelated lines SHALL remain, and signing out SHALL NOT reveal the basket to the next visitor.
4. WHILE there are two shoppers, WHEN one requests the other's basket or attempts to change it THEN THE System SHALL NOT disclose or change any basket contents. An expired guest session SHALL NOT regain the old basket.
5. THE System SHALL let guests and members retrieve their own basket and add a currently offered book format in a positive whole quantity. Adding the same book and format again SHALL combine quantities. (FR-001)
6. THE System SHALL let shoppers set a line quantity and remove a line. The returned count for the future badge SHALL be the sum of quantities, not the number of distinct lines. (FR-002)
7. THE System SHALL limit guest access to the current guest session. On successful sign-in, the bookstore SHALL transfer guest lines once to the member's basket, sum identical book/format lines, and retain every selection. It SHALL flag unavailable lines for correction rather than silently cap or drop quantities. A failed sign-in SHALL NOT transfer items. The member basket survives sign-out, but is no longer accessible from the signed-out session. (FR-003)
8. THE System SHALL, for an addition or quantity increase, check current availability across all selected formats of the book and reject an overstock increase without partial changes. A shopper SHALL be able to reduce or remove a stale line. Basket activity SHALL NOT reserve or decrement stock. (FR-004)
9. IF a book/format is unknown, a book is unavailable, or a quantity is non-whole or nonpositive THEN THE System SHALL reject the addition or quantity change without changing the basket; removal SHALL be used to delete a line. (Edge case)
10. IF two selected formats share the same book's stock THEN THE System SHALL compare the total copies of that book with available stock, not each line against an independent allowance. (Edge case)
11. IF a basket is refreshed or sign-in is retried THEN THE System SHALL NOT duplicate transferred items or apply the same benefit twice. (Edge case)
12. THE System SHALL, in the add/update/remove journey, make the sum of line quantities equal the returned count after every change, and removing the last item SHALL leave zero payable. (SC-001)
13. THE System SHALL, in the guest-to-member and cross-shopper cases, follow the agreed sign-in policy exactly once, and another shopper SHALL NOT be able to read or change any of the first shopper's items. (SC-002)

### Requirement 2: Understand what I would pay

**User Story:** As a shopper, I want to see an itemised price before checkout that uses the price of the selected format, so that I can decide whether to buy with a correct, explainable total.

**Priority:** P1

**Notes**

- A shopper sees an itemised price before checkout, including the price of the selected format rather than the lowest price advertised for the book.
- **Why this priority**: A correct, explainable total is necessary before the shopper decides whether to buy.
- **Independent Test**: Price known selections, change a quantity, and compare the breakdown with independent arithmetic. Repeat after changing a catalogue price and when a client supplies its own total.

#### Acceptance Criteria

1. WHILE one item costs INR 149 and another INR 359, the applicable tax is INR 62, delivery is free and the applicable discount is INR 100, WHEN the shopper reviews the basket THEN THE System SHALL show a subtotal of INR 508 and a payable total of INR 470, not INR 580.
2. WHILE two formats of one book have different prices, WHEN the shopper changes format or quantity THEN THE System SHALL reflect the current selected catalogue price and quantity in the line and basket totals. A shopper SHALL NOT be able to override the price, tax, balance or total by supplying different values.
3. WHILE availability has changed, WHEN the shopper reviews the basket THEN THE System SHALL identify unavailable selections and SHALL NOT present the basket as ready to order. Viewing or changing a basket SHALL NOT reserve stock.
4. WHILE a basket contains a physical book, WHEN its merchandise subtotal is INR 498.99, 499.00, or 499.01 THEN THE System SHALL apply a delivery fee of INR 40, 40, or 0 respectively under the demo rules. A digital-only basket with the same subtotal SHALL have no delivery fee.
5. THE System SHALL calculate each line from its current catalogue format price, recompute on review and changes, and return INR line amounts, merchandise subtotal, tax, delivery, coupon savings, applied point value and final payable. Client-supplied prices, totals and owner identities SHALL NOT determine the result. (FR-005)
6. THE System SHALL reconcile the payable amount as subtotal + tax + delivery - coupon savings - point value. Demo tax is 12.2% of the merchandise subtotal before benefits, excluding delivery, rounded once per basket to the nearest whole rupee (half up). For any physical item, the System SHALL charge INR 40 if the pre-benefit merchandise subtotal is at or below INR 499; above that threshold delivery is free. Digital-only or empty baskets incur no delivery charge. The rate, threshold and fee SHALL be configurable. An empty basket has zero payable. (FR-006)
7. THE System SHALL retain existing public catalogue prices and availability, member sign-in/out, and private member data behavior. F-004 SHALL NOT create an order, charge a shopper, or implement a checkout screen. (FR-009)
8. IF a previously valid selection becomes unavailable or a discount expires THEN THE System SHALL report the affected selection, and SHALL NOT silently substitute another format or keep quoting a stale discount. (Edge case)
9. IF the delivery threshold is checked just below, exactly at, and just above it THEN THE System SHALL apply the threshold rule, and discounts or points SHALL NOT produce a negative payable amount. (Edge case)
10. THE System SHALL reconcile the wireframe example to exactly INR 470. Every reviewed example, including a quantity change and the delivery threshold cases, SHALL reconcile to its itemised total under the same approved rule set. (SC-003)
11. THE System SHALL reflect an availability or price change at the next basket review; all basket-only scenarios SHALL leave stock and order counts unchanged. Existing catalogue detail and member-session regression journeys SHALL still pass. (SC-005)

### Requirement 3: Apply a coupon

**User Story:** As a member, I want to see the effect of an eligible coupon before deciding to place an order, so that I know whether a promotional offer applies and how much it saves.

**Priority:** P2

**Notes**

- A member can see the effect of an eligible coupon before deciding to place an order.
- **Why this priority**: A shopper needs to know whether a promotional offer applies and how much it saves.
- **Independent Test**: Compare the same basket without a coupon, with an eligible fixed or percentage coupon, and with an expired or previously used coupon.

#### Acceptance Criteria

1. WHILE a member has an eligible coupon, WHEN the member applies and then removes it THEN THE System SHALL show the discount and then restore the undiscounted price. Repeated reads SHALL NOT multiply the discount.
2. WHILE a coupon is unknown, expired, or a previously redeemed one-use coupon, WHEN a member attempts to apply it THEN THE System SHALL reject it and leave the previously valid selection and totals unchanged.
3. WHILE merchandise is INR 149.95, WHEN a valid 10% coupon is applied THEN THE System SHALL show coupon savings of INR 15.00, not INR 14.99. Applying a second valid coupon SHALL replace, not stack with, the first.
4. WHILE a selected coupon has become expired, disabled, redeemed, or below its minimum subtotal, WHEN the member reads or edits the cart THEN THE System SHALL keep the code selected, return `couponEligible` as false, and apply zero savings. The member can still edit items or clear/replace the coupon. Eligible selected coupons SHALL return true; guests and carts without a coupon SHALL omit this field.
5. THE System SHALL let only a member apply one eligible fixed or percentage coupon at a time, removable or replaceable. It SHALL discount merchandise only, capped at the subtotal; percentage savings SHALL round half up to the nearest paise. Invalid selections SHALL NOT replace a valid one. A coupon already redeemed by that account is ineligible; a basket preview does not count as redemption. (FR-007)
6. THE System SHALL recompute the coupon-eligibility flag on every response without clearing a stale selection or blocking basket edits. (Edge case)
7. THE System SHALL let a valid coupon produce the agreed saving. Removing it SHALL restore the prior amount; invalid selections and repeat reads SHALL cause no extra saving or loss of balance. (SC-004, coupon part)

### Requirement 4: Use available gift points

**User Story:** As a member with gift points, I want to see how many I can apply and the amount that would remain payable, so that I can use the points journey without a basket edit becoming a purchase.

**Priority:** P3

**Notes**

- A member who has gift points can see how many they can apply and the amount that would remain payable.
- **Why this priority**: This supports the brief's points journey without making a basket edit into a purchase.
- **Independent Test**: Start with a known member balance, apply an eligible number of points, remove them, then request more than the balance.

#### Acceptance Criteria

1. WHILE a member has a sufficient balance and at least INR 10 eligible to offset, WHEN the member selects ten points under the D-6 working conversion THEN THE System SHALL identify INR 10 in points separately from coupon savings. Removing the selection SHALL restore the prior amount.
2. WHILE a member has no balance or requests more than the available balance, WHEN points are applied THEN THE System SHALL reject the request without changing the last valid selection. A guest SHALL NOT be able to use another person's points.
3. WHILE the total is INR 470 after a coupon (see Requirement 2), WHEN a member with sufficient balance selects ten points THEN THE System SHALL show a new payable of INR 460. Re-reading the basket SHALL NOT spend the points or mark the coupon redeemed. A request for 471 points against INR 470 SHALL be rejected even with sufficient balance.
4. WHILE an existing points selection becomes greater than the current balance or post-coupon payable, WHEN the member reviews or edits the cart THEN THE System SHALL keep the selection visible, return `pointsEligible` as false, and apply zero points. The shopper can still edit the cart or clear/replace the selection. A selection of zero SHALL omit this field.
5. THE System SHALL let only a member apply or clear whole gift points from their own available balance, at INR 1 per point. After any coupon, points MAY offset the remaining payable, including tax and delivery. A request beyond the balance or remaining payable SHALL be rejected without changing the prior selection. Neither a coupon nor points SHALL be consumed by cart activity: redemption occurs at order placement, outside F-004. (FR-008)
6. THE System SHALL, for a now-ineligible points selection, retain the selection, apply zero points, return `pointsEligible: false`, and allow cart edits; it SHALL omit the flag when no points are selected. (Edge case)
7. THE System SHALL let a valid points selection produce the agreed saving. Removing it SHALL restore the prior amount; invalid selections and repeat reads SHALL cause no loss of balance. (SC-004, points part)
