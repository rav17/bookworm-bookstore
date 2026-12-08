package com.bookworm.shipping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.bookworm.shipping.config.ShippingProperties;
import com.bookworm.shipping.service.DeliveryEstimatePolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShippingEstimateServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T23:30:00Z"), ZoneOffset.UTC);

    @Test
    void returnsDeterministicApproximateDateUsingMostSpecificConfiguredPrefix() {
        ShippingProperties properties = new ShippingProperties();
        properties.setEstimateDaysByPinPrefix(Map.of("110", 5, "110001", 2));
        DeliveryEstimatePolicy policy = new DeliveryEstimatePolicy(properties, CLOCK);

        var estimate = policy.estimate("110001", "IN").orElseThrow();

        assertThat(estimate.estimatedDeliveryDate()).isEqualTo(LocalDate.parse("2026-12-08"));
        assertThat(estimate.zonePrefix()).isEqualTo("110001");
        assertThat(estimate.approximate()).isTrue();
    }

    @Test
    void returnsNoEstimateForUnsupportedOrMalformedDestination() {
        ShippingProperties properties = new ShippingProperties();
        properties.setEstimateDaysByPinPrefix(Map.of("110", 5));
        DeliveryEstimatePolicy policy = new DeliveryEstimatePolicy(properties, CLOCK);

        assertThat(policy.estimate("560001", "IN")).isEmpty();
        assertThat(policy.estimate("0110001", "IN")).isEmpty();
        assertThat(policy.estimate("110001", "US")).isEmpty();
        assertThat(policy.estimate(null, "IN")).isEmpty();
    }

    @Test
    void rejectsInvalidConfiguredPrefixesAndDayBands() {
        ShippingProperties invalidPrefix = new ShippingProperties();
        invalidPrefix.setEstimateDaysByPinPrefix(Map.of("011", 5));

        assertThatIllegalStateException().isThrownBy(invalidPrefix::validate);

        ShippingProperties invalidDays = new ShippingProperties();
        invalidDays.setEstimateDaysByPinPrefix(Map.of("110", 0));

        assertThatIllegalStateException().isThrownBy(invalidDays::validate);
    }
}
