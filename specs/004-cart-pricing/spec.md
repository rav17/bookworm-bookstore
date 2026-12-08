# Feature Specification: Cart & Pricing (F-004)

**Feature Branch**: Not created; requirements work on `main`.

**Created**: 2026-12-04

**Status**: Requirements approved for planning on 2026-12-04 after review of scope, pricing examples, baseline results and demo-policy limitations. The user approved the revised plan and tasks and authorized implementation on 2026-12-04.

**Input**: Next milestone in the [approved solution roadmap](../../docs/solution-plan.md): CRT-01 through CRT-05, with guest access per D-5 and pricing defaults to confirm per D-6.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Build and edit my basket (Priority: P1)

A visitor can select a book and format, choose how many copies to buy, and come back to the same basket during the guest session. A signed-in member can resume their own basket after signing out and signing back in.

**Why this priority**: A shopper needs a private selection of books before a price or order is meaningful.

**Independent Test**: Use two separate guest sessions and two member accounts. Add, change and remove selections in one basket; compare its contents, count and ownership before and after signing in and out.

**Acceptance Scenarios**:

1. **Given** an empty basket, **when** a guest adds two copies of one format and one of another, **then** there are two lines and a count of three. Adding the first format again increments its line, not the number of lines.
2. **Given** a line of three copies, **when** the shopper sets its quantity to one and then removes it, **then** the count falls by two and then one. Removing the last line returns an empty basket with no delivery fee and zero payable.
3. **Given** two guest copies and two member copies of the same format with three in stock, **when** the guest signs into that account, **then** the member sees one line of four, flagged for correction. Retrying sign-in still shows four. Unrelated lines remain, and signing out does not reveal the basket to the next visitor.
4. **Given** two shoppers, **when** one requests the other's basket or attempts to change it, **then** no basket contents are disclosed or changed. An expired guest session does not regain the old basket.

### User Story 2 - Understand what I would pay (Priority: P1)

A shopper sees an itemised price before checkout, including the price of the selected format rather than the lowest price advertised for the book.

**Why this priority**: A correct, explainable total is necessary before the shopper decides whether to buy.

**Independent Test**: Price known selections, change a quantity, and compare the breakdown with independent arithmetic. Repeat after changing a catalogue price and when a client supplies its own total.

**Acceptance Scenarios**:

1. **Given** one item at INR 149 and another at INR 359, **when** the applicable tax is INR 62, delivery is free and the applicable discount is INR 100, **then** the subtotal is INR 508 and the payable total is INR 470, not INR 580.
2. **Given** different prices for two formats of one book, **when** the shopper changes format or quantity, **then** the line and basket totals reflect the current selected catalogue price and quantity. A shopper cannot override the price, tax, balance or total by supplying different values.
3. **Given** changed availability, **when** the shopper reviews the basket, **then** unavailable selections are identified; the basket is not presented as ready to order. Viewing or changing a basket does not reserve stock.
4. **Given** a basket containing a physical book, **when** its merchandise subtotal is INR 498.99, 499.00, or 499.01, **then** the delivery fee is respectively INR 40, 40, or 0 under the demo rules. A digital-only basket with the same subtotal has no delivery fee.

### User Story 3 - Apply a coupon (Priority: P2)

A member can see the effect of an eligible coupon before deciding to place an order.

**Why this priority**: A shopper needs to know whether a promotional offer applies and how much it saves.

**Independent Test**: Compare the same basket without a coupon, with an eligible fixed or percentage coupon, and with an expired or previously used coupon.

**Acceptance Scenarios**:

1. **Given** a member and an eligible coupon, **when** the member applies and then removes it, **then** the breakdown shows the discount and then restores the undiscounted price. Repeated reads do not multiply the discount.
2. **Given** an unknown, expired, or previously redeemed one-use coupon, **when** a member attempts to apply it, **then** the coupon is rejected and the previously valid selection and totals are unchanged.
3. **Given** merchandise of INR 149.95, **when** a valid 10% coupon is applied, **then** coupon savings are INR 15.00, not INR 14.99. Applying a second valid coupon replaces, rather than stacks with, the first.
4. **Given** a selected coupon becomes expired, disabled, redeemed, or below its minimum subtotal, **when** the member reads or edits the cart, **then** the code remains selected, `couponEligible` is false, and its savings are zero. The member can still edit items or clear/replace the coupon. Eligible selected coupons return true; guests and carts without a coupon omit this field.

### User Story 4 - Use available gift points (Priority: P3)

A member who has gift points can see how many they can apply and the amount that would remain payable.

**Why this priority**: This supports the brief's points journey without making a basket edit into a purchase.

**Independent Test**: Start with a known member balance, apply an eligible number of points, remove them, then request more than the balance.

**Acceptance Scenarios**:

1. **Given** a sufficient balance and at least INR 10 eligible to offset, **when** a member selects ten points under the D-6 working conversion, **then** the breakdown identifies INR 10 in points separately from coupon savings. Removing the selection restores the prior amount.
2. **Given** no balance or a request exceeding the available balance, **when** points are applied, **then** the request is rejected without changing the last valid selection. A guest cannot use another person's points.
3. **Given** the INR 470 total in US2 after a coupon, **when** a member with sufficient balance selects ten points, **then** the new payable is INR 460. Re-reading the basket does not spend the points or mark the coupon redeemed. A request for 471 points against INR 470 is rejected even with sufficient balance.
4. **Given** an existing points selection becomes greater than the current balance or post-coupon payable, **when** the member reviews or edits the cart, **then** the selection remains visible, `pointsEligible` is false, and zero points are applied. The shopper can still edit the cart or clear/replace the selection. A selection of zero omits this field.

### Edge Cases

- Unknown book/format, unavailable book, non-whole or nonpositive quantity: reject the addition or quantity change without changing the basket. Use removal to delete a line.
- Two selected formats share the same book's stock. Compare the total copies of that book with available stock, not each line against an independent allowance.
- A previously valid selection can become unavailable or a discount can expire. Report the affected selection; do not silently substitute another format or keep quoting a stale discount.
- The user approved the explicit coupon-eligibility flag during US3 implementation review. Recompute it on every response without clearing a stale selection or blocking basket edits.
- The user approved the corresponding points behavior during US4 implementation review: retain a now-ineligible selection, apply zero points, return `pointsEligible: false`, and allow cart edits; omit the flag when no points are selected.
- Check the delivery threshold just below, exactly at, and just above it. Discounts or points must never produce a negative payable amount.
- Refreshing a basket or retrying sign-in must not duplicate transferred items or apply the same benefit twice.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001 (CRT-01)**: Guests and members MUST be able to retrieve their own basket and add a currently offered book format in a positive whole quantity. Adding the same book and format again MUST combine quantities.
- **FR-002 (CRT-02)**: Shoppers MUST be able to set a line quantity and remove a line. The returned count for the future badge MUST be the sum of quantities, not the number of distinct lines.
- **FR-003 (CRT-01, D-5)**: Guest access MUST be limited to the current guest session. On successful sign-in, the bookstore MUST transfer guest lines once to the member's basket, sum identical book/format lines, and retain every selection. It MUST flag unavailable lines for correction rather than silently cap or drop quantities. A failed sign-in MUST NOT transfer items. The member basket survives sign-out, but is no longer accessible from the signed-out session.
- **FR-004 (CRT-01, CRT-02)**: For an addition or quantity increase, the bookstore MUST check current availability across all selected formats of the book and reject an overstock increase without partial changes. A shopper MUST be able to reduce or remove a stale line. Basket activity MUST NOT reserve or decrement stock.
- **FR-005 (CRT-03)**: The bookstore MUST calculate each line from its current catalogue format price, recompute on review and changes, and return INR line amounts, merchandise subtotal, tax, delivery, coupon savings, applied point value and final payable. Client-supplied prices, totals and owner identities MUST NOT determine the result.
- **FR-006 (CRT-03, D-6)**: The payable amount MUST reconcile as subtotal + tax + delivery - coupon savings - point value. Demo tax is 12.2% of the merchandise subtotal before benefits, excluding delivery, rounded once per basket to the nearest whole rupee (half up). For any physical item, charge INR 40 if the pre-benefit merchandise subtotal is at or below INR 499; above that threshold delivery is free. Digital-only or empty baskets incur no delivery charge. The rate, threshold and fee MUST be configurable. An empty basket has zero payable.
- **FR-007 (CRT-04, D-6)**: Only a member may apply one eligible fixed or percentage coupon at a time, removable or replaceable. It discounts merchandise only, capped at the subtotal; percentage savings round half up to the nearest paise. Invalid selections MUST NOT replace a valid one. A coupon already redeemed by that account is ineligible; a basket preview does not count as redemption.
- **FR-008 (CRT-05, D-6)**: Only a member may apply or clear whole gift points from their own available balance, at INR 1 per point. After any coupon, points may offset the remaining payable, including tax and delivery. A request beyond the balance or remaining payable MUST be rejected without changing the prior selection. Neither a coupon nor points are consumed by cart activity: redemption occurs at order placement, outside F-004.
- **FR-009 (preservation)**: Existing public catalogue prices and availability, member sign-in/out, and private member data MUST retain their existing behavior. F-004 MUST NOT create an order, charge a shopper, or implement a checkout screen.

### Key Entities

- **Basket and line**: A guest's or member's selection; each line combines one book, one format, and a quantity.
- **Price breakdown**: The current amounts explaining how catalogue prices, charges and benefits produce the amount payable.
- **Coupon and points selection**: The promotion and number of points a member wants to use; eligibility depends on the offer and the member's available benefits, not on a claimed balance.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In the add/update/remove journey (US1), the sum of line quantities equals the returned count after every change, and removing the last item leaves zero payable.
- **SC-002**: In the guest-to-member and cross-shopper cases (US1), sign-in follows the agreed policy exactly once and another shopper can neither read nor change any of the first shopper's items.
- **SC-003**: The wireframe example reconciles to exactly INR 470. Every reviewed example, including a quantity change and the delivery threshold cases, reconciles to its itemised total under the same approved rule set.
- **SC-004**: A valid coupon and a valid points selection each produce the agreed saving. Removing them restores the prior amount; invalid selections and repeat reads cause no extra saving or loss of balance.
- **SC-005**: An availability or price change is reflected at the next basket review; all basket-only scenarios leave stock and order counts unchanged. Existing catalogue detail and member-session regression journeys still pass.

## Assumptions

- [F-002](../002-member-access/spec.md) provides member identity and sign-in; [F-003](../003-catalogue-discovery/spec.md) provides format-specific prices and book-level availability. The catalogue's advertised starting price is not a cart price for every format.
- On 2026-12-04 the user delegated the three policy choices. This draft uses the sign-in merge, demo pricing and preview-only benefits described above. These are project decisions, not legal tax guidance or rules attributed to the brief. The INR 149/359 prices are acceptance examples, not required changes to catalogue seed prices.
- F-004 provides cart behavior and price information, including the badge count. F-005 owns order placement and reservation, F-006 payments, F-007 shipping operations and cancellation, and F-009 the customer-facing screens. Coupon administration, points earning and wallet management are not new customer journeys in this slice.
