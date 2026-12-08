package com.bookworm.member.order;

import com.bookworm.member.address.MemberAddressData;
import com.bookworm.member.address.MemberAddressService;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@NamedInterface("order-address")
public class OrderAddressService {

    private final MemberAddressService addresses;

    public OrderAddressService(MemberAddressService addresses) {
        this.addresses = addresses;
    }

    @Transactional(readOnly = true)
    public OrderAddressData getOwnedAddress(UUID addressId) {
        MemberAddressData address = addresses.get(addressId);
        return new OrderAddressData(
                address.id(),
                address.recipientName(),
                address.contactPhone(),
                address.addressLine1(),
                address.addressLine2(),
                address.locality(),
                address.region(),
                address.postalCode(),
                address.countryCode());
    }
}
