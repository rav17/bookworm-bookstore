package com.bookworm.shipping.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "return_shipment_event")
public class ReturnShipmentEvent {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "return_shipment_id", nullable = false, updatable = false)
    private UUID returnShipmentId;

    @Column(name = "operator_member_id", nullable = false, updatable = false)
    private UUID operatorMemberId;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private ReturnShipmentStatus status;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(length = 100, updatable = false)
    private String reference;

    protected ReturnShipmentEvent() {}

    public ReturnShipmentEvent(
            UUID returnShipmentId,
            UUID operatorMemberId,
            String idempotencyKey,
            String requestFingerprint,
            ReturnShipmentStatus status,
            Instant occurredAt,
            String reference) {
        this.id = UUID.randomUUID();
        this.returnShipmentId = Objects.requireNonNull(returnShipmentId);
        this.operatorMemberId = Objects.requireNonNull(operatorMemberId);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.requestFingerprint = Objects.requireNonNull(requestFingerprint);
        this.status = Objects.requireNonNull(status);
        this.occurredAt = Objects.requireNonNull(occurredAt);
        this.reference = reference;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public ReturnShipmentStatus status() {
        return status;
    }

    public Instant occurredAt() {
        return occurredAt;
    }
}
