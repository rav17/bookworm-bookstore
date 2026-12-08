package com.bookworm.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payment_submission")
public class PaymentSubmission {

    public static final String PAY_ORDER = "PAY_ORDER";

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(nullable = false, length = 32, updatable = false)
    private String operation;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentSubmissionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentSubmission() {}

    public PaymentSubmission(
            UUID memberId,
            UUID orderId,
            String idempotencyKey,
            String requestFingerprint,
            PaymentSubmissionStatus status,
            Instant createdAt) {
        this.id = UUID.randomUUID();
        this.memberId = memberId;
        this.orderId = orderId;
        this.operation = PAY_ORDER;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID memberId() {
        return memberId;
    }

    public UUID orderId() {
        return orderId;
    }

    public String operation() {
        return operation;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public PaymentSubmissionStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public void updateStatus(PaymentSubmissionStatus status, Instant updatedAt) {
        if (updatedAt.isBefore(createdAt) || updatedAt.isBefore(this.updatedAt)) {
            throw new IllegalArgumentException("Payment submission timestamps cannot move backwards");
        }
        this.status = status;
        this.updatedAt = updatedAt;
    }
}
