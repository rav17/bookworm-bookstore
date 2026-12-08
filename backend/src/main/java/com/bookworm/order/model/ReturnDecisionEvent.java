package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "order_return_decision_event")
public class ReturnDecisionEvent {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "return_request_id", nullable = false, updatable = false)
    private UUID returnRequestId;

    @Column(name = "operator_member_id", nullable = false, updatable = false)
    private UUID operatorMemberId;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(nullable = false, length = 16, updatable = false)
    private String decision;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected ReturnDecisionEvent() {}

    public ReturnDecisionEvent(
            UUID returnRequestId,
            UUID operatorMemberId,
            String idempotencyKey,
            String requestFingerprint,
            String decision,
            Instant occurredAt) {
        this.id = UUID.randomUUID();
        this.returnRequestId = Objects.requireNonNull(returnRequestId);
        this.operatorMemberId = Objects.requireNonNull(operatorMemberId);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.requestFingerprint = Objects.requireNonNull(requestFingerprint);
        this.decision = Objects.requireNonNull(decision);
        this.occurredAt = Objects.requireNonNull(occurredAt);
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public String decision() {
        return decision;
    }
}
