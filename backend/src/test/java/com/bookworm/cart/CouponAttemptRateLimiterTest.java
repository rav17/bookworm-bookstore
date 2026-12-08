package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.service.CouponAttemptRateLimiter;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.TooManyRequestsException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CouponAttemptRateLimiterTest {

    private final AtomicLong nanos = new AtomicLong();
    private final CouponAttemptRateLimiter limiter = new CouponAttemptRateLimiter(
            new CartPricingProperties(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 5, 900), nanos::get);
    private final UUID member = UUID.randomUUID();

    @Test
    void limitsFailuresPerMemberAndResetsAtTheWindowBoundary() {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> limiter.attempt(member, () -> { throw new RequestValidationException(); }))
                    .isInstanceOf(RequestValidationException.class);
        }
        assertThat(limiter.attempt(UUID.randomUUID(), () -> "other member")).isEqualTo("other member");
        nanos.set(Duration.ofMinutes(15).toNanos() - 1);
        assertThatThrownBy(() -> limiter.attempt(member, () -> "blocked"))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        failure -> assertThat(failure.retryAfterSeconds()).isEqualTo(1));
        nanos.incrementAndGet();
        assertThat(limiter.attempt(member, () -> "reset")).isEqualTo("reset");
    }

    @Test
    void successfulAndInfrastructureAttemptsDoNotConsumeTheFailureBudget() {
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(limiter.attempt(member, () -> "ok")).isEqualTo("ok");
            assertThatThrownBy(() -> limiter.attempt(member, () -> { throw new IllegalStateException("dependency"); }))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThat(limiter.attempt(member, () -> "still allowed")).isEqualTo("still allowed");
    }

    @Test
    void concurrentRequestsReserveTheBudgetBeforeCheckingTheCode() throws Exception {
        CountDownLatch admitted = new CountDownLatch(5);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(5)) {
            var requests = new java.util.ArrayList<java.util.concurrent.Future<String>>();
            try {
                for (int i = 0; i < 5; i++) {
                    requests.add(executor.submit(() -> limiter.attempt(member, () -> {
                        admitted.countDown();
                        try {
                            if (!release.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Limiter test timed out");
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(interrupted);
                        }
                        return "ok";
                    })));
                }
                assertThat(admitted.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> limiter.attempt(member, () -> "extra"))
                        .isInstanceOf(TooManyRequestsException.class);
            } finally {
                release.countDown();
            }
            for (var request : requests) {
                assertThat(request.get(5, TimeUnit.SECONDS)).isEqualTo("ok");
            }
        }
        assertThat(limiter.attempt(member, () -> "released")).isEqualTo("released");
    }
}
