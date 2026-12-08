package com.bookworm.cart.service;

import com.bookworm.cart.persistence.GiftPointsBalanceRepository;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GiftPointsService {

    private final GiftPointsBalanceRepository balances;

    public GiftPointsService(GiftPointsBalanceRepository balances) {
        this.balances = balances;
    }

    public long availablePoints(UUID memberId) {
        return balances.findById(Objects.requireNonNull(memberId))
                .map(balance -> balance.availablePoints())
                .orElse(0L);
    }

    public void validateSelection(UUID memberId, long points, BigDecimal payable) {
        if (points < 0 || payable == null || payable.signum() < 0
                || points > availablePoints(memberId)
                || BigDecimal.valueOf(points).compareTo(payable) > 0) {
            throw new RequestValidationException();
        }
    }

    public Assessment assess(UUID memberId, long points, BigDecimal payable) {
        if (points < 0 || payable == null || payable.signum() < 0) {
            throw new RequestValidationException();
        }
        long available = availablePoints(memberId);
        boolean eligible = points == 0
                || points <= available && BigDecimal.valueOf(points).compareTo(payable) <= 0;
        return new Assessment(eligible, available);
    }

    public record Assessment(boolean eligible, long availablePoints) {}
}
