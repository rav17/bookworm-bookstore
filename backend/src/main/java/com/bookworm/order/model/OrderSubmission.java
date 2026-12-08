package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_submission")
public class OrderSubmission {

    public static final String PLACE_ORDER = "PLACE_ORDER";

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(nullable = false, length = 32, updatable = false)
    private String operation;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderSubmission() {}

    public OrderSubmission(
            UUID memberId, String idempotencyKey, String requestFingerprint, UUID orderId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.memberId = memberId;
        this.operation = PLACE_ORDER;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.orderId = orderId;
        this.createdAt = createdAt;
    }

    public UUID memberId() {
        return memberId;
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

    public UUID orderId() {
        return orderId;
    }
}
