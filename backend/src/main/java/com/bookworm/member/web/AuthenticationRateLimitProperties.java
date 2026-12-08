package com.bookworm.member.web;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("bookworm.authentication.rate-limit")
public record AuthenticationRateLimitProperties(@Positive @DefaultValue("10000") long cacheMaxSize) {}
