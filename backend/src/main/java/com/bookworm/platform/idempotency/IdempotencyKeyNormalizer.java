package com.bookworm.platform.idempotency;

import com.bookworm.platform.error.RequestValidationException;
import java.util.UUID;

public final class IdempotencyKeyNormalizer {

    private IdempotencyKeyNormalizer() {}

    public static String normalize(String structuredKey) {
        if (structuredKey == null || structuredKey.length() != 38
                || structuredKey.charAt(0) != '"' || structuredKey.charAt(37) != '"') {
            throw new RequestValidationException();
        }
        try {
            return UUID.fromString(structuredKey.substring(1, 37)).toString();
        } catch (IllegalArgumentException invalidUuid) {
            throw new RequestValidationException();
        }
    }
}
