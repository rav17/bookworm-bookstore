package com.bookworm.shipping.api;

import java.time.LocalDate;
import java.util.Objects;

public record DeliveryEstimateData(LocalDate estimatedDeliveryDate, String zonePrefix, boolean approximate) {

    public DeliveryEstimateData {
        Objects.requireNonNull(estimatedDeliveryDate);
        Objects.requireNonNull(zonePrefix);
        if (!approximate) {
            throw new IllegalArgumentException("A local delivery estimate must be marked approximate");
        }
    }
}
