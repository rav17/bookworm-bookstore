package com.bookworm.shipping.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ShipmentProgressData(UUID orderId, String status, Instant occurredAt, boolean newlyRecorded) {

    public ShipmentProgressData {
        Objects.requireNonNull(orderId);
        Objects.requireNonNull(status);
        Objects.requireNonNull(occurredAt);
    }
}
