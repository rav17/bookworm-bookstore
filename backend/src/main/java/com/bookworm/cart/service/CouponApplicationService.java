package com.bookworm.cart.service;

import com.bookworm.cart.model.CouponOffer;
import com.bookworm.cart.persistence.CouponOfferRepository;
import com.bookworm.cart.persistence.CouponRedemptionRepository;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CouponApplicationService {

    private final CouponOfferRepository offers;
    private final CouponRedemptionRepository redemptions;
    private final Clock clock;
    private final CouponAttemptRateLimiter attempts;

    public CouponApplicationService(CouponOfferRepository offers, CouponRedemptionRepository redemptions,
            Clock clock, CouponAttemptRateLimiter attempts) {
        this.offers = offers;
        this.redemptions = redemptions;
        this.clock = clock;
        this.attempts = attempts;
    }

    public Selection apply(UUID memberId, String code, BigDecimal subtotal) {
        return attempts.attempt(memberId, () -> {
            String normalized;
            try {
                normalized = CouponOffer.normalizeCode(code);
            } catch (IllegalArgumentException invalidCode) {
                throw new RequestValidationException();
            }
            CouponOffer offer = offers.findByCode(normalized).orElseThrow(RequestValidationException::new);
            Selection selection = evaluate(memberId, offer, subtotal);
            if (!selection.eligible()) {
                throw new RequestValidationException();
            }
            return selection;
        });
    }

    public Selection preview(UUID memberId, UUID couponId, BigDecimal subtotal) {
        CouponOffer offer = offers.findById(couponId)
                .orElseThrow(() -> new IllegalStateException("Selected coupon is missing"));
        return evaluate(memberId, offer, subtotal);
    }

    private Selection evaluate(UUID memberId, CouponOffer offer, BigDecimal subtotal) {
        if (subtotal.signum() < 0) {
            throw new IllegalArgumentException("Merchandise subtotal cannot be negative");
        }
        Instant now = clock.instant();
        boolean eligible = offer.enabled() && !now.isBefore(offer.startsAt()) && now.isBefore(offer.endsAt())
                && (offer.minimumSubtotal() == null || subtotal.compareTo(offer.minimumSubtotal()) >= 0)
                && !redemptions.existsByIdCouponIdAndIdMemberId(offer.id(), memberId);
        BigDecimal discount = BigDecimal.ZERO;
        if (eligible) {
            discount = offer.kind() == CouponOffer.Kind.FIXED
                    ? offer.fixedAmount()
                    : subtotal.multiply(offer.percentage()).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
            if (offer.maximumDiscount() != null) {
                discount = discount.min(offer.maximumDiscount());
            }
            discount = discount.min(subtotal);
        }
        return new Selection(offer.id(), offer.code(), eligible, discount.setScale(2, RoundingMode.UNNECESSARY));
    }

    public record Selection(UUID couponId, String code, boolean eligible, BigDecimal discount) {}
}
