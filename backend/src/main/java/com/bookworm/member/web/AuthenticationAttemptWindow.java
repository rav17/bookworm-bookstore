package com.bookworm.member.web;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

final class AuthenticationAttemptWindow {

    private final long startedAtNanos;
    private final AtomicInteger attempts = new AtomicInteger();

    AuthenticationAttemptWindow(long startedAtNanos) {
        this.startedAtNanos = startedAtNanos;
    }

    boolean isExpired(long nowNanos, Duration duration) {
        return nowNanos - startedAtNanos >= duration.toNanos();
    }

    boolean reserve(int limit) {
        while (true) {
            int current = attempts.get();
            if (current >= limit) {
                return false;
            }
            if (attempts.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    void release() {
        attempts.decrementAndGet();
    }

    long retryAfterSeconds(long nowNanos, Duration duration) {
        long remainingNanos = Math.max(0, duration.toNanos() - (nowNanos - startedAtNanos));
        long wholeSeconds = remainingNanos / 1_000_000_000L;
        return Math.max(1, wholeSeconds + (remainingNanos % 1_000_000_000L == 0 ? 0 : 1));
    }
}
