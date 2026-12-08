package com.bookworm.member.order;

import java.util.UUID;

public record OrderAddressData(
        UUID id,
        String recipientName,
        String contactPhone,
        String addressLine1,
        String addressLine2,
        String locality,
        String region,
        String postalCode,
        String countryCode) {}
