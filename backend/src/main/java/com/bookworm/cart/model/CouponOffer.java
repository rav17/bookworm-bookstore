package com.bookworm.cart.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "coupon_offer")
public class CouponOffer {

    public enum Kind {
        FIXED,
        PERCENT
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Kind kind;

    @Column(name = "fixed_amount", precision = 10, scale = 2)
    private BigDecimal fixedAmount;

    @Column(precision = 5, scale = 2)
    private BigDecimal percentage;

    @Column(name = "minimum_subtotal", precision = 10, scale = 2)
    private BigDecimal minimumSubtotal;

    @Column(name = "maximum_discount", precision = 10, scale = 2)
    private BigDecimal maximumDiscount;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(nullable = false)
    private boolean enabled;

    protected CouponOffer() {}

    public CouponOffer(UUID id, String code, Kind kind, BigDecimal fixedAmount, BigDecimal percentage,
            BigDecimal minimumSubtotal, BigDecimal maximumDiscount, Instant startsAt, Instant endsAt, boolean enabled) {
        this.id = Objects.requireNonNull(id);
        this.code = normalizeCode(code);
        this.kind = Objects.requireNonNull(kind);
        if (kind == Kind.FIXED && (fixedAmount == null || percentage != null)
                || kind == Kind.PERCENT && (percentage == null || fixedAmount != null)) {
            throw new IllegalArgumentException("Coupon kind must have exactly one corresponding discount value");
        }
        validateAmount(fixedAmount);
        validateAmount(minimumSubtotal);
        validateAmount(maximumDiscount);
        if (percentage != null && (percentage.signum() <= 0
                || percentage.compareTo(new BigDecimal("100")) > 0
                || percentage.stripTrailingZeros().scale() > 2)) {
            throw new IllegalArgumentException("Coupon percentage must be in (0, 100] with at most two decimal places");
        }
        this.startsAt = Objects.requireNonNull(startsAt);
        this.endsAt = Objects.requireNonNull(endsAt);
        if (!endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Coupon validity window must increase");
        }
        this.fixedAmount = fixedAmount;
        this.percentage = percentage;
        this.minimumSubtotal = minimumSubtotal;
        this.maximumDiscount = maximumDiscount;
        this.enabled = enabled;
    }

    public static String normalizeCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Coupon code is required");
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (normalized.isBlank() || normalized.length() > 64) {
            throw new IllegalArgumentException("Coupon code must contain between 1 and 64 characters");
        }
        return normalized;
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount != null && (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 2
                || amount.compareTo(new BigDecimal("99999999.99")) > 0)) {
            throw new IllegalArgumentException("Coupon amount must fit a nonnegative NUMERIC(10, 2)");
        }
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public Kind kind() {
        return kind;
    }

    public BigDecimal fixedAmount() {
        return fixedAmount;
    }

    public BigDecimal percentage() {
        return percentage;
    }

    public BigDecimal minimumSubtotal() {
        return minimumSubtotal;
    }

    public BigDecimal maximumDiscount() {
        return maximumDiscount;
    }

    public Instant startsAt() {
        return startsAt;
    }

    public Instant endsAt() {
        return endsAt;
    }

    public boolean enabled() {
        return enabled;
    }
}
