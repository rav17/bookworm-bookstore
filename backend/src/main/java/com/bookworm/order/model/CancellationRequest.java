package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "order_cancellation")
public class CancellationRequest {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false, length = 32)
    private OrderRefundStatus refundStatus;

    @Column(name = "refund_amount", nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal refundAmount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    protected CancellationRequest() {}

    public CancellationRequest(
            UUID orderId,
            UUID memberId,
            String idempotencyKey,
            String requestFingerprint,
            Instant acceptedAt,
            BigDecimal refundAmount) {
        this.id = UUID.randomUUID();
        this.orderId = Objects.requireNonNull(orderId);
        this.memberId = Objects.requireNonNull(memberId);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.requestFingerprint = Objects.requireNonNull(requestFingerprint);
        this.acceptedAt = Objects.requireNonNull(acceptedAt);
        this.refundAmount = Objects.requireNonNull(refundAmount);
        if (refundAmount.signum() < 0 || refundAmount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Cancellation refund amount must be non-negative with two decimals");
        }
        this.currencyCode = "INR";
        this.refundStatus = refundAmount.signum() == 0 ? OrderRefundStatus.NOT_REQUIRED : OrderRefundStatus.PENDING;
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public UUID memberId() {
        return memberId;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public Instant acceptedAt() {
        return acceptedAt;
    }

    public OrderRefundStatus refundStatus() {
        return refundStatus;
    }

    public BigDecimal refundAmount() {
        return refundAmount;
    }

    public String currencyCode() {
        return currencyCode;
    }

    public void recordRefundStatus(OrderRefundStatus status) {
        Objects.requireNonNull(status);
        if (refundStatus == OrderRefundStatus.SUCCEEDED || refundStatus == OrderRefundStatus.FAILED) {
            return;
        }
        refundStatus = status;
    }
}
