package com.bookworm.shipping.api;

import java.time.LocalDate;
import java.util.UUID;

public record ShipmentData(
        UUID orderId,
        String recipientName,
        String contactPhone,
        String addressLine1,
        String addressLine2,
        String locality,
        String region,
        String postalCode,
        String countryCode,
        LocalDate estimatedDeliveryDate,
        String zonePrefix) {}
