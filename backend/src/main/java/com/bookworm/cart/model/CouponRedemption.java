package com.bookworm.cart.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "coupon_redemption")
public class CouponRedemption {

    @EmbeddedId
    private Id id;

    @Column(name = "redeemed_at", nullable = false, updatable = false)
    private Instant redeemedAt;

    protected CouponRedemption() {}

    @Embeddable
    public static class Id implements Serializable {

        @Column(name = "coupon_id", nullable = false, updatable = false)
        private UUID couponId;

        @Column(name = "member_id", nullable = false, updatable = false)
        private UUID memberId;

        protected Id() {}

        @Override
        public boolean equals(Object other) {
            return this == other || other instanceof Id that
                    && Objects.equals(couponId, that.couponId) && Objects.equals(memberId, that.memberId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(couponId, memberId);
        }
    }
}
