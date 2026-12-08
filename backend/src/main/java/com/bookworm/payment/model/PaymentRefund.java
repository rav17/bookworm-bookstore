package com.bookworm.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payment_refund")
public class PaymentRefund {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private PaymentAttempt payment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private PaymentRefundOperation operation;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentRefundStatus status;

    @Column(name = "gateway_reference", length = 255)
    private String gatewayReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PaymentRefund() {}

    public PaymentRefund(
            PaymentAttempt payment,
            PaymentRefundOperation operation,
            String idempotencyKey,
            String requestFingerprint,
            BigDecimal amount,
            Instant createdAt) {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Refund amount must be positive");
        }
        this.id = UUID.randomUUID();
        this.payment = payment;
        this.operation = operation;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.amount = amount;
        this.status = PaymentRefundStatus.PROCESSING;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public PaymentAttempt payment() {
        return payment;
    }

    public PaymentRefundOperation operation() {
        return operation;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public BigDecimal amount() {
        return amount;
    }

    public PaymentRefundStatus status() {
        return status;
    }

    public String gatewayReference() {
        return gatewayReference;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant completedAt() {
        return completedAt;
    }

    public void resolve(PaymentRefundStatus status, String gatewayReference, Instant completedAt) {
        if (status == PaymentRefundStatus.PROCESSING
                || completedAt.isBefore(createdAt)
                || completedAt.isBefore(updatedAt)
                || this.status == PaymentRefundStatus.FAILED
                || this.status == PaymentRefundStatus.SUCCEEDED) {
            throw new IllegalArgumentException("Invalid refund outcome transition");
        }
        this.status = status;
        this.gatewayReference = gatewayReference;
        this.updatedAt = completedAt;
        this.completedAt = status == PaymentRefundStatus.UNKNOWN ? null : completedAt;
    }
}
