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
@Table(name = "payment_attempt")
public class PaymentAttempt {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, updatable = false)
    private PaymentSubmission submission;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private PaymentMethod method;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentAttemptStatus status;

    @Column(name = "gateway_reference", length = 255)
    private String gatewayReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PaymentAttempt() {}

    public PaymentAttempt(
            PaymentSubmission submission,
            UUID orderId,
            UUID memberId,
            PaymentMethod method,
            BigDecimal amount,
            Instant createdAt) {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Payment attempt amount must be positive");
        }
        this.id = UUID.randomUUID();
        this.submission = submission;
        this.orderId = orderId;
        this.memberId = memberId;
        this.method = method;
        this.amount = amount;
        this.currencyCode = "INR";
        this.status = PaymentAttemptStatus.PROCESSING;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public PaymentSubmission submission() {
        return submission;
    }

    public UUID orderId() {
        return orderId;
    }

    public UUID memberId() {
        return memberId;
    }

    public PaymentMethod method() {
        return method;
    }

    public BigDecimal amount() {
        return amount;
    }

    public String currencyCode() {
        return currencyCode;
    }

    public PaymentAttemptStatus status() {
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

    public void resolve(PaymentAttemptStatus status, String gatewayReference, Instant completedAt) {
        if (status == PaymentAttemptStatus.PROCESSING
                || completedAt.isBefore(createdAt)
                || completedAt.isBefore(updatedAt)
                || this.status == PaymentAttemptStatus.DECLINED
                || this.status == PaymentAttemptStatus.CAPTURED) {
            throw new IllegalArgumentException("Invalid payment attempt outcome transition");
        }
        this.status = status;
        this.gatewayReference = gatewayReference;
        this.updatedAt = completedAt;
        this.completedAt = status == PaymentAttemptStatus.UNKNOWN ? null : completedAt;
    }
}
