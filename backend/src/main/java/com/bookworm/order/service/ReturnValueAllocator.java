package com.bookworm.order.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ReturnValueAllocator {

    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

    public Allocation allocate(
            BigDecimal orderSubtotal,
            BigDecimal orderDiscount,
            BigDecimal orderTax,
            long orderPoints,
            BigDecimal returnedSubtotal,
            BigDecimal previouslyReturnedSubtotal,
            BigDecimal previouslyRefundedCash) {
        requireNonnegative(orderSubtotal);
        requireNonnegative(orderDiscount);
        requireNonnegative(orderTax);
        requireNonnegative(returnedSubtotal);
        requireNonnegative(previouslyReturnedSubtotal);
        requireNonnegative(previouslyRefundedCash);
        if (orderSubtotal.signum() <= 0 || orderPoints < 0 || previouslyReturnedSubtotal.compareTo(orderSubtotal) > 0) {
            throw new IllegalArgumentException("Return allocation inputs are outside the original order value");
        }

        BigDecimal cumulativeReturned = previouslyReturnedSubtotal.add(returnedSubtotal);
        if (cumulativeReturned.compareTo(orderSubtotal) > 0) {
            throw new IllegalArgumentException("Returned merchandise cannot exceed the original order subtotal");
        }

        BigDecimal targetDiscount = proportional(orderDiscount, cumulativeReturned, orderSubtotal);
        BigDecimal targetTax = proportional(orderTax, cumulativeReturned, orderSubtotal);
        long targetPoints = BigDecimal.valueOf(orderPoints)
                .multiply(cumulativeReturned)
                .divide(orderSubtotal, 0, RoundingMode.HALF_UP)
                .longValueExact();
        BigDecimal previousDiscount = proportional(orderDiscount, previouslyReturnedSubtotal, orderSubtotal);
        BigDecimal previousTax = proportional(orderTax, previouslyReturnedSubtotal, orderSubtotal);
        long previousPoints = BigDecimal.valueOf(orderPoints)
                .multiply(previouslyReturnedSubtotal)
                .divide(orderSubtotal, 0, RoundingMode.HALF_UP)
                .longValueExact();

        BigDecimal discount = targetDiscount.subtract(previousDiscount);
        BigDecimal tax = targetTax.subtract(previousTax);
        long points = targetPoints - previousPoints;
        if (discount.signum() < 0 || tax.signum() < 0 || points < 0) {
            throw new IllegalArgumentException("Previous allocations exceed the cumulative return allocation");
        }

        BigDecimal cumulativeCash = cumulativeReturned
                .subtract(targetDiscount)
                .add(targetTax)
                .subtract(BigDecimal.valueOf(targetPoints))
                .max(ZERO_MONEY)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal cash = cumulativeCash.subtract(previouslyRefundedCash).max(ZERO_MONEY);
        return new Allocation(
                cash.setScale(2, RoundingMode.HALF_UP), discount, tax, points);
    }

    private static BigDecimal proportional(BigDecimal amount, BigDecimal returned, BigDecimal subtotal) {
        return amount.multiply(returned).divide(subtotal, 2, RoundingMode.HALF_UP).min(amount);
    }

    private static void requireNonnegative(BigDecimal amount) {
        Objects.requireNonNull(amount);
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Return allocation money must be nonnegative with at most two decimals");
        }
    }

    public record Allocation(BigDecimal cashRefund, BigDecimal discount, BigDecimal tax, long points) {}
}
