package com.bookworm.member.address;

import java.time.Instant;
import java.util.UUID;

public record MemberAddressData(
        UUID id,
        String recipientName,
        String contactPhone,
        String addressLine1,
        String addressLine2,
        String locality,
        String region,
        String postalCode,
        String countryCode,
        String label,
        boolean isDefault,
        Instant createdAt,
        Instant updatedAt) {}
