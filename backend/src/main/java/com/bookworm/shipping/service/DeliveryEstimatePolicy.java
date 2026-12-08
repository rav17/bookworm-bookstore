package com.bookworm.shipping.service;

import com.bookworm.shipping.api.DeliveryEstimateData;
import com.bookworm.shipping.config.ShippingProperties;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class DeliveryEstimatePolicy {

    private static final String INDIA_COUNTRY_CODE = "IN";
    private static final String INDIAN_PIN_PATTERN = "[1-9][0-9]{5}";

    private final ShippingProperties properties;
    private final Clock clock;

    public DeliveryEstimatePolicy(ShippingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public Optional<DeliveryEstimateData> estimate(String postalCode, String countryCode) {
        if (!INDIA_COUNTRY_CODE.equals(countryCode)
                || postalCode == null
                || !postalCode.matches(INDIAN_PIN_PATTERN)) {
            return Optional.empty();
        }

        return properties.getEstimateDaysByPinPrefix().entrySet().stream()
                .filter(zone -> postalCode.startsWith(zone.getKey()))
                .max(Comparator.comparingInt(zone -> zone.getKey().length()))
                .map(zone -> new DeliveryEstimateData(
                        clock.instant().atZone(ZoneOffset.UTC).toLocalDate().plusDays(zone.getValue()),
                        zone.getKey(),
                        true));
    }
}
