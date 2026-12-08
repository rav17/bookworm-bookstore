package com.bookworm.cart.persistence;

import com.bookworm.cart.model.CouponOffer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CouponOfferRepository extends Repository<CouponOffer, UUID> {
    Optional<CouponOffer> findById(UUID id);
    Optional<CouponOffer> findByCode(String code);
}
