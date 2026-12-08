package com.bookworm.cart.persistence;

import com.bookworm.cart.model.CouponRedemption;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CouponRedemptionRepository extends Repository<CouponRedemption, CouponRedemption.Id> {
    boolean existsByIdCouponIdAndIdMemberId(UUID couponId, UUID memberId);
}
