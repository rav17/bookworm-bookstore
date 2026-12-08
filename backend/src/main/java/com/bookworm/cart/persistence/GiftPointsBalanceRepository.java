package com.bookworm.cart.persistence;

import com.bookworm.cart.model.GiftPointsBalance;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface GiftPointsBalanceRepository extends Repository<GiftPointsBalance, UUID> {
    Optional<GiftPointsBalance> findById(UUID memberId);
}
