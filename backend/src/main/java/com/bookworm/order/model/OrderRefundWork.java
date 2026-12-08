package com.bookworm.order.model;

import com.bookworm.order.api.RefundWorkOutcome;
import com.bookworm.order.api.RefundWorkSourceType;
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

@Entity
@Table(name = "order_refund_work")
public class OrderRefundWork {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32, updatable = false)
    private RefundWorkSourceType sourceType;

    @Column(name = "source_id", nullable = false, updatable = false)
    private UUID sourceId;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RefundWorkOutcome status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_outcome_code", length = 64)
    private String lastOutcomeCode;

    protected OrderRefundWork() {}

    public OrderRefundWork(
            UUID orderId,
            RefundWorkSourceType sourceType,
            UUID sourceId,
            BigDecimal amount,
            Instant createdAt) {
        this.id = UUID.randomUUID();
        this.orderId = Objects.requireNonNull(orderId);
        this.sourceType = Objects.requireNonNull(sourceType);
        this.sourceId = Objects.requireNonNull(sourceId);
        this.amount = Objects.requireNonNull(amount);
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Refund work amount must be positive with at most two decimals");
        }
        this.currencyCode = "INR";
        this.status = RefundWorkOutcome.PENDING;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public UUID sourceId() {
        return sourceId;
    }

    public RefundWorkSourceType sourceType() {
        return sourceType;
    }

    public BigDecimal amount() {
        return amount;
    }

    public String currencyCode() {
        return currencyCode;
    }

    public RefundWorkOutcome status() {
        return status;
    }

    public void recordOutcome(RefundWorkOutcome outcome, String safeOutcomeCode, Instant now) {
        Objects.requireNonNull(outcome);
        Objects.requireNonNull(safeOutcomeCode);
        Objects.requireNonNull(now);
        if (status == RefundWorkOutcome.SUCCEEDED || status == RefundWorkOutcome.FAILED) {
            return;
        }
        status = outcome;
        lastOutcomeCode = safeOutcomeCode;
        attemptCount++;
        updatedAt = now;
    }
}
