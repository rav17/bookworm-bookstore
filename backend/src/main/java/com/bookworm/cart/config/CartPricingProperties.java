package com.bookworm.cart.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("bookworm.cart.pricing")
public record CartPricingProperties(
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal taxRate,
        @NotNull @DecimalMin("0.0") BigDecimal physicalDeliveryFee,
        @NotNull @DecimalMin("0.0") BigDecimal freeDeliveryThreshold,
        @Min(1) @DefaultValue("5") int couponMaxFailedAttempts,
        @Min(1) @DefaultValue("900") long couponAttemptWindowSeconds) {}
