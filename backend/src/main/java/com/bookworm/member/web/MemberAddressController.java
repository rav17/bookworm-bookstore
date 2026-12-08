package com.bookworm.member.web;

import com.bookworm.contract.api.AddressesApi;
import com.bookworm.contract.model.DeliveryAddress;
import com.bookworm.contract.model.DeliveryAddressInput;
import com.bookworm.contract.model.DeliveryAddressPatch;
import com.bookworm.member.address.CreateMemberAddressCommand;
import com.bookworm.member.address.MemberAddressData;
import com.bookworm.member.address.MemberAddressService;
import com.bookworm.member.address.UpdateMemberAddressCommand;
import java.net.URI;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class MemberAddressController implements AddressesApi {

    private static final String ADDRESS_COLLECTION = "/api/v1/members/me/addresses";
    private static final Set<String> ASSIGNED_COUNTRY_CODES = Set.of(Locale.getISOCountries());

    private final MemberAddressService addressService;

    public MemberAddressController(MemberAddressService addressService) {
        this.addressService = addressService;
    }

    @Override
    public ResponseEntity<List<DeliveryAddress>> listMemberAddresses() {
        return ResponseEntity.ok(addressService.list().stream().map(MemberAddressController::toContract).toList());
    }

    @Override
    public ResponseEntity<DeliveryAddress> createMemberAddress(DeliveryAddressInput input) {
        if (input.getRecipientName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        requireAssignedCountryCode(input.getCountryCode());
        MemberAddressData created = addressService.create(new CreateMemberAddressCommand(
                input.getRecipientName(),
                input.getContactPhone(),
                input.getAddressLine1(),
                input.getAddressLine2(),
                input.getLocality(),
                input.getRegion(),
                input.getPostalCode(),
                input.getCountryCode(),
                input.getLabel()));
        URI location = URI.create(ADDRESS_COLLECTION + "/" + created.id());
        return ResponseEntity.created(location).body(toContract(created));
    }

    @Override
    public ResponseEntity<DeliveryAddress> getMemberAddress(UUID addressId) {
        return ResponseEntity.ok(toContract(addressService.get(addressId)));
    }

    @Override
    public ResponseEntity<Void> deleteMemberAddress(UUID addressId) {
        addressService.delete(addressId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<DeliveryAddress> updateMemberAddress(UUID addressId, DeliveryAddressPatch patch) {
        UpdateMemberAddressCommand command = new UpdateMemberAddressCommand(
                patch.getRecipientName(),
                patch.getContactPhone(),
                patch.getAddressLine1(),
                patch.getAddressLine2(),
                patch.getLocality(),
                patch.getRegion(),
                patch.getPostalCode(),
                patch.getCountryCode(),
                patch.getLabel());
        if (command.countryCode() != null) {
            requireAssignedCountryCode(command.countryCode());
        }
        if (command.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (command.recipientName() != null && command.recipientName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return ResponseEntity.ok(toContract(addressService.update(addressId, command)));
    }

    @Override
    public ResponseEntity<DeliveryAddress> setDefaultMemberAddress(UUID addressId) {
        return ResponseEntity.ok(toContract(addressService.setDefault(addressId)));
    }

    private static DeliveryAddress toContract(MemberAddressData address) {
        DeliveryAddress response = new DeliveryAddress()
                .id(address.id())
                .recipientName(address.recipientName())
                .contactPhone(address.contactPhone())
                .addressLine1(address.addressLine1())
                .addressLine2(address.addressLine2())
                .locality(address.locality())
                .region(address.region())
                .postalCode(address.postalCode())
                .countryCode(address.countryCode())
                .label(address.label())
                .isDefault(address.isDefault())
                .createdAt(address.createdAt().atOffset(ZoneOffset.UTC))
                .updatedAt(address.updatedAt().atOffset(ZoneOffset.UTC));
        return response;
    }

    private static void requireAssignedCountryCode(String countryCode) {
        if (!ASSIGNED_COUNTRY_CODES.contains(countryCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
