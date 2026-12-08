package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.bookworm.order.service.ReturnValueAllocator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ReturnValueAllocatorTest {

    private final ReturnValueAllocator allocator = new ReturnValueAllocator();

    @Test
    void allocatesOrderBenefitsProportionallyAcrossSequentialPartialReturns() {
        var first = allocator.allocate(
                money("100"), money("10"), money("12"), 4, money("25"), money("0"), money("0"));
        var second = allocator.allocate(
                money("100"), money("10"), money("12"), 4, money("25"), money("25"), first.cashRefund());
        var last = allocator.allocate(
                money("100"), money("10"), money("12"), 4, money("50"), money("50"),
                first.cashRefund().add(second.cashRefund()));

        assertThat(first.cashRefund()).isEqualByComparingTo("24.50");
        assertThat(second.cashRefund()).isEqualByComparingTo("24.50");
        assertThat(last.cashRefund()).isEqualByComparingTo("49.00");
        assertThat(first.points() + second.points() + last.points()).isEqualTo(4);
        assertThat(first.cashRefund().add(second.cashRefund()).add(last.cashRefund()))
                .isEqualByComparingTo("98.00");
    }

    @Test
    void cumulativeRoundingNeverRefundsMoreCashOrPointsThanOriginalAllocations() {
        var first = allocator.allocate(
                money("3"), money("0.01"), money("0.02"), 1, money("1"), money("0"), money("0"));
        var second = allocator.allocate(
                money("3"), money("0.01"), money("0.02"), 1, money("1"), money("1"), first.cashRefund());
        var last = allocator.allocate(
                money("3"), money("0.01"), money("0.02"), 1, money("1"), money("2"),
                first.cashRefund().add(second.cashRefund()));

        assertThat(first.cashRefund().add(second.cashRefund()).add(last.cashRefund()))
                .isEqualByComparingTo("2.01");
        assertThat(first.points() + second.points() + last.points()).isEqualTo(1);
        assertThat(first.discount().add(second.discount()).add(last.discount())).isEqualByComparingTo("0.01");
        assertThat(first.tax().add(second.tax()).add(last.tax())).isEqualByComparingTo("0.02");
    }

    @Test
    void zeroCashReturnStillRetainsItsProportionalPointsAllocation() {
        var allocation = allocator.allocate(
                money("50"), money("0"), money("6"), 70, money("50"), money("0"), money("0"));

        assertThat(allocation.cashRefund()).isEqualByComparingTo("0.00");
        assertThat(allocation.points()).isEqualTo(70);
    }

    @Test
    void rejectsCumulativeReturnsAboveOriginalSubtotal() {
        assertThatIllegalArgumentException().isThrownBy(() -> allocator.allocate(
                money("10"), money("0"), money("1"), 0, money("1"), money("10"), money("10")));
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
