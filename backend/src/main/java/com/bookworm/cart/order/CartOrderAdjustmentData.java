package com.bookworm.cart.order;

import java.util.Objects;
import java.util.UUID;

public record CartOrderAdjustmentData(
        UUID memberId, UUID orderId, SourceType sourceType, UUID sourceId, long points) {

    public CartOrderAdjustmentData {
        Objects.requireNonNull(memberId);
        Objects.requireNonNull(orderId);
        Objects.requireNonNull(sourceType);
        Objects.requireNonNull(sourceId);
        if (points <= 0) {
            throw new IllegalArgumentException("Points adjustment must be positive");
        }
    }

    public enum SourceType {
        CANCELLATION,
        RETURN
    }
}
