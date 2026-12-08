package com.bookworm.member.address;

public record UpdateMemberAddressCommand(
        String recipientName,
        String contactPhone,
        String addressLine1,
        String addressLine2,
        String locality,
        String region,
        String postalCode,
        String countryCode,
        String label) {

    public boolean isEmpty() {
        return recipientName == null
                && contactPhone == null
                && addressLine1 == null
                && addressLine2 == null
                && locality == null
                && region == null
                && postalCode == null
                && countryCode == null
                && label == null;
    }
}
