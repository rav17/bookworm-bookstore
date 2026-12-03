package com.bookworm.platform.error;

/**
 * What an unexpected failure looks like once it is safe to log: the original class names and the
 * original stack frames (code locations, not data), and no message. Messages are where driver and
 * SQL text, hostnames, values and credentials end up, so none is ever carried over (constitution:
 * secure by default; FR-013). Each cause is sanitized the same way.
 */
final class SanitizedFailure extends RuntimeException {

    // A cause chain can in theory loop through two exceptions; stop well before it matters.
    private static final int MAX_CAUSES = 8;

    private SanitizedFailure(String originalClassName, SanitizedFailure cause) {
        super(originalClassName, cause, false, true);
    }

    static SanitizedFailure of(Throwable original) {
        return of(original, 0);
    }

    private static SanitizedFailure of(Throwable original, int depth) {
        Throwable cause = original.getCause();
        SanitizedFailure sanitizedCause = cause == null || depth >= MAX_CAUSES ? null : of(cause, depth + 1);
        SanitizedFailure sanitized = new SanitizedFailure(original.getClass().getName(), sanitizedCause);
        sanitized.setStackTrace(original.getStackTrace());
        return sanitized;
    }
}
