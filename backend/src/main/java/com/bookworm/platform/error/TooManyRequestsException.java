package com.bookworm.platform.error;

public final class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super("Request limit reached");
        if (retryAfterSeconds < 1) {
            throw new IllegalArgumentException("Retry delay must be positive");
        }
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
