package com.bookworm.member.web;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthenticationRateLimitProperties.class)
public class AuthenticationRateLimitConfiguration {

    @Bean
    Ticker authenticationAttemptTicker() {
        return Ticker.systemTicker();
    }

    @Bean
    Cache<String, AuthenticationAttemptWindow> authenticationAttemptCache(
            AuthenticationRateLimitProperties properties, Ticker ticker) {
        return Caffeine.newBuilder()
                .maximumSize(properties.cacheMaxSize())
                .expireAfterWrite(Duration.ofHours(1))
                .ticker(ticker)
                .build();
    }

    @Bean
    FilterRegistrationBean<AuthenticationRateLimitFilter> authenticationRateLimitFilterRegistration(
            Cache<String, AuthenticationAttemptWindow> authenticationAttemptCache,
            Ticker ticker,
            JsonMapper jsonMapper) {
        FilterRegistrationBean<AuthenticationRateLimitFilter> registration =
                new FilterRegistrationBean<>(new AuthenticationRateLimitFilter(
                        authenticationAttemptCache, ticker, jsonMapper));
        registration.setOrder(Ordered.LOWEST_PRECEDENCE);
        registration.addUrlPatterns("/api/v1/members", "/api/v1/auth/session");
        return registration;
    }
}
