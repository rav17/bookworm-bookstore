package com.bookworm.order.service;

import com.bookworm.cart.order.CartOrderCheckoutData;
import com.bookworm.catalog.order.CatalogOrderStockService;
import com.bookworm.member.order.OrderAddressData;
import com.bookworm.shipping.api.DeliveryEstimateData;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CheckoutReviewFingerprint {

    public String calculate(
            UUID memberId,
            CartOrderCheckoutData cart,
            java.util.List<CatalogOrderStockService.Offer> offers,
            OrderAddressData address,
            DeliveryEstimateData estimate) {
        Map<UUID, CatalogOrderStockService.Offer> offersByFormat = offers.stream()
                .collect(Collectors.toMap(CatalogOrderStockService.Offer::bookFormatId, Function.identity()));

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-checkout-review-v1");
            write(canonical, memberId.toString());
            write(canonical, cart.couponId() == null ? null : cart.couponId().toString());
            write(canonical, cart.couponEligible());
            write(canonical, cart.pointsSelected());
            write(canonical, cart.pointsEligible());
            write(canonical, cart.subtotal().toPlainString());
            write(canonical, cart.tax().toPlainString());
            write(canonical, cart.delivery().toPlainString());
            write(canonical, cart.couponDiscount().toPlainString());
            write(canonical, cart.pointsValue().toPlainString());
            write(canonical, cart.payable().toPlainString());
            write(canonical, cart.items().size());

            for (CartOrderCheckoutData.Line line : cart.items().stream()
                    .sorted(Comparator.comparing(CartOrderCheckoutData.Line::bookFormatId))
                    .toList()) {
                CatalogOrderStockService.Offer offer = offersByFormat.get(line.bookFormatId());
                if (offer == null) {
                    throw new IllegalStateException("The checkout offer is missing from the catalog snapshot");
                }
                write(canonical, line.bookId().toString());
                write(canonical, line.bookFormatId().toString());
                write(canonical, offer.title());
                write(canonical, line.formatCode());
                write(canonical, line.currency());
                write(canonical, line.physical());
                write(canonical, offer.availableQuantity());
                write(canonical, line.quantity());
                write(canonical, line.unitPrice().toPlainString());
                write(canonical, line.lineTotal().toPlainString());
            }

            write(canonical, address == null ? null : address.id().toString());
            if (address != null) {
                write(canonical, address.recipientName());
                write(canonical, address.contactPhone());
                write(canonical, address.addressLine1());
                write(canonical, address.addressLine2());
                write(canonical, address.locality());
                write(canonical, address.region());
                write(canonical, address.postalCode());
                write(canonical, address.countryCode());
            }
            write(canonical, estimate == null ? null : estimate.estimatedDeliveryDate().toString());
            write(canonical, estimate == null ? null : estimate.zonePrefix());
            write(canonical, estimate != null && estimate.approximate());
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the checkout review", impossible);
        }
    }

    private static void write(DataOutputStream output, String value) throws IOException {
        if (value == null) {
            output.writeInt(-1);
            return;
        }
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private static void write(DataOutputStream output, long value) throws IOException {
        output.writeLong(value);
    }

    private static void write(DataOutputStream output, boolean value) throws IOException {
        output.writeBoolean(value);
    }
}
