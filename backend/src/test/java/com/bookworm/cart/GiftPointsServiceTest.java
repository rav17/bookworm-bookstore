package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.cart.model.GiftPointsBalance;
import com.bookworm.cart.persistence.GiftPointsBalanceRepository;
import com.bookworm.cart.service.GiftPointsService;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GiftPointsServiceTest {

    private final GiftPointsBalanceRepository balances = mock(GiftPointsBalanceRepository.class);
    private final GiftPointsService service = new GiftPointsService(balances);
    private final UUID member = UUID.randomUUID();

    @BeforeEach
    void defaultBalanceIsAbsent() {
        when(balances.findById(member)).thenReturn(Optional.empty());
    }

    @Test
    void missingBalanceDefaultsToZeroAndDoesNotCreateOrDebitRows() {
        assertThat(service.availablePoints(member)).isZero();
        assertThatThrownBy(() -> service.validateSelection(member, 1, new BigDecimal("10.00")))
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void allowsWholePointsBoundedByBalanceAndRemainingPayable() {
        when(balances.findById(member)).thenReturn(Optional.of(new GiftPointsBalance(member, 10)));

        service.validateSelection(member, 10, new BigDecimal("470.00"));
        assertThat(service.assess(member, 10, new BigDecimal("470.00")).eligible()).isTrue();
        assertThat(service.availablePoints(member)).isEqualTo(10);
    }

    @Test
    void rejectsFractionsAndSelectionsOverBalanceOrPayable() {
        when(balances.findById(member)).thenReturn(Optional.of(new GiftPointsBalance(member, 10)));

        for (long selection : new long[] {-1, 11}) {
            assertThatThrownBy(() -> service.validateSelection(member, selection, new BigDecimal("470.00")))
                    .isInstanceOf(RequestValidationException.class);
        }
        assertThatThrownBy(() -> service.validateSelection(member, 11, new BigDecimal("470.00")))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> service.validateSelection(member, 10, new BigDecimal("9.99")))
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void staleSelectionsBecomeIneligibleWithoutMutatingTheAccountBalance() {
        when(balances.findById(member)).thenReturn(Optional.of(new GiftPointsBalance(member, 20)));

        var overPayable = service.assess(member, 10, new BigDecimal("9.00"));
        assertThat(overPayable.eligible()).isFalse();
        assertThat(overPayable.availablePoints()).isEqualTo(20);

        when(balances.findById(member)).thenReturn(Optional.of(new GiftPointsBalance(member, 5)));
        var overBalance = service.assess(member, 10, new BigDecimal("20.00"));
        assertThat(overBalance.eligible()).isFalse();
        assertThat(overBalance.availablePoints()).isEqualTo(5);
    }

    @Test
    void zeroSelectionIsEligibleAndDoesNotExposeAStaleBenefit() {
        var selection = service.assess(member, 0, BigDecimal.ZERO);

        assertThat(selection.eligible()).isTrue();
        assertThat(selection.availablePoints()).isZero();
    }

    @Test
    void balanceCannotBeNegative() {
        assertThatThrownBy(() -> new GiftPointsBalance(member, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
