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

@Entity
@Table(name = "return_shipment")
public class ReturnShipment {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "return_request_id", nullable = false, updatable = false)
    private UUID returnRequestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReturnShipmentStatus status;

    @Column(nullable = false, length = 2000, updatable = false)
    private String instructions;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ReturnShipment() {}

    public ReturnShipment(UUID returnRequestId, String instructions, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.returnRequestId = Objects.requireNonNull(returnRequestId);
        this.status = ReturnShipmentStatus.INSTRUCTIONS_ISSUED;
        this.instructions = Objects.requireNonNull(instructions);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID returnRequestId() {
        return returnRequestId;
    }

    public ReturnShipmentStatus status() {
        return status;
    }

    public String instructions() {
        return instructions;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public boolean markInTransit(Instant at) {
        if (status != ReturnShipmentStatus.INSTRUCTIONS_ISSUED) {
            return false;
        }
        status = ReturnShipmentStatus.IN_TRANSIT;
        updatedAt = Objects.requireNonNull(at);
        return true;
    }

    public boolean markReceived(Instant at) {
        if (status != ReturnShipmentStatus.IN_TRANSIT) {
            return false;
        }
        status = ReturnShipmentStatus.RECEIVED;
        updatedAt = Objects.requireNonNull(at);
        return true;
    }

    public boolean close(Instant at) {
        if (status != ReturnShipmentStatus.RECEIVED) {
            return false;
        }
        status = ReturnShipmentStatus.CLOSED;
        updatedAt = Objects.requireNonNull(at);
        return true;
    }
}
