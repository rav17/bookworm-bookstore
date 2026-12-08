package com.bookworm.shipping.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ReturnShipmentProgressData(
        UUID returnRequestId, String status, Instant occurredAt, boolean newlyRecorded) {

    public ReturnShipmentProgressData {
        Objects.requireNonNull(returnRequestId);
        Objects.requireNonNull(status);
        Objects.requireNonNull(occurredAt);
    }
}
