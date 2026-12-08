package com.bookworm.shipping.config;

import jakarta.annotation.PostConstruct;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bookworm.shipping")
public class ShippingProperties {

    private Map<String, Integer> estimateDaysByPinPrefix = new LinkedHashMap<>();
    private String returnInstructions;

    public Map<String, Integer> getEstimateDaysByPinPrefix() {
        return estimateDaysByPinPrefix;
    }

    public void setEstimateDaysByPinPrefix(Map<String, Integer> estimateDaysByPinPrefix) {
        this.estimateDaysByPinPrefix = estimateDaysByPinPrefix == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(estimateDaysByPinPrefix);
    }

    public String getReturnInstructions() {
        return returnInstructions;
    }

    public void setReturnInstructions(String returnInstructions) {
        this.returnInstructions = returnInstructions;
    }

    @PostConstruct
    public void validate() {
        estimateDaysByPinPrefix.forEach((prefix, days) -> {
            if (prefix == null || !prefix.matches("[1-9][0-9]{2,5}") || days == null || days < 1 || days > 30) {
                throw new IllegalStateException("Shipping estimate zones require valid Indian PIN prefixes and 1-30 day bands");
            }
        });
        if (returnInstructions != null && returnInstructions.length() > 2000) {
            throw new IllegalStateException("Shipping return instructions must not exceed 2000 characters");
        }
    }
}
