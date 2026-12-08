package com.bookworm.cart.service;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.TooManyRequestsException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class CouponAttemptRateLimiter {

    private final Cache<UUID, Window> attempts;
    private final Ticker ticker;
    private final long windowNanos;
    private final int limit;

    public CouponAttemptRateLimiter(CartPricingProperties properties, Ticker ticker) {
        Duration window = Duration.ofSeconds(properties.couponAttemptWindowSeconds());
        this.windowNanos = window.toNanos();
        this.limit = properties.couponMaxFailedAttempts();
        this.ticker = ticker;
        this.attempts = Caffeine.newBuilder().maximumSize(10_000).expireAfterAccess(window).ticker(ticker).build();
    }

    public <T> T attempt(UUID memberId, Supplier<T> action) {
        long now = ticker.read();
        Window window = attempts.asMap().compute(memberId, (ignored, current) -> {
            Window active = current == null || now - current.startedAt >= windowNanos ? new Window(now) : current;
            if (active.attempts.get() >= limit) {
                long remaining = windowNanos - (now - active.startedAt);
                throw new TooManyRequestsException(Math.max(1, Math.ceilDiv(remaining, 1_000_000_000L)));
            }
            active.attempts.incrementAndGet();
            return active;
        });
        boolean failedValidation = false;
        try {
            return action.get();
        } catch (RequestValidationException invalid) {
            failedValidation = true;
            throw invalid;
        } finally {
            if (!failedValidation) {
                window.attempts.decrementAndGet();
            }
        }
    }

    private static final class Window {
        private final long startedAt;
        private final AtomicInteger attempts = new AtomicInteger();

        private Window(long startedAt) {
            this.startedAt = startedAt;
        }
    }
}
