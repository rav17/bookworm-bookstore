package com.bookworm.member.address;

public record CreateMemberAddressCommand(
        String recipientName,
        String contactPhone,
        String addressLine1,
        String addressLine2,
        String locality,
        String region,
        String postalCode,
        String countryCode,
        String label) {}
