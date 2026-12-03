package com.bookworm.platform.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.List;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Non-secret application settings. Secrets must never be bound here because a binding failure
 * report echoes the offending value.
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @Valid @DefaultValue Cors cors, @Valid @DefaultValue Http http, @Valid @DefaultValue Health health) {

    /** Plain origin: scheme, host and optional port; no path, no trailing slash, no wildcard. */
    private static final String ORIGIN = "^https?://[A-Za-z0-9.-]+(:[0-9]{1,5})?$";

    public record Cors(@NotNull @DefaultValue List<@Pattern(regexp = ORIGIN) String> allowedOrigins) {}

    public record Http(@Positive @DefaultValue("1048576") long maxBodyBytes) {}

    public record Health(
            @NotNull @DurationMin(nanos = 1) @DurationMax(seconds = 10) @DefaultValue("2s") Duration cacheTtl) {}
}
