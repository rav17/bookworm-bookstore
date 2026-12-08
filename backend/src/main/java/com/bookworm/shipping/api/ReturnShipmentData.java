package com.bookworm.shipping.api;

import java.util.Objects;
import java.util.UUID;

public record ReturnShipmentData(
        UUID returnRequestId, String status, String instructions, boolean newlyCreated) {

    public ReturnShipmentData {
        Objects.requireNonNull(returnRequestId);
        Objects.requireNonNull(status);
        Objects.requireNonNull(instructions);
    }
}
