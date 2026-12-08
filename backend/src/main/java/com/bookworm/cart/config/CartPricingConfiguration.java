package com.bookworm.cart.config;

import com.bookworm.cart.service.CouponAttemptRateLimiter;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CartPricingProperties.class)
public class CartPricingConfiguration {

    @Bean
    CouponAttemptRateLimiter couponAttemptRateLimiter(CartPricingProperties properties) {
        return new CouponAttemptRateLimiter(properties, Ticker.systemTicker());
    }
}
