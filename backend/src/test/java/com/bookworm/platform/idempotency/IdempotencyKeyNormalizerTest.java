package com.bookworm.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.platform.error.RequestValidationException;
import org.junit.jupiter.api.Test;

class IdempotencyKeyNormalizerTest {

    @Test
    void normalizesQuotedUuidToCanonicalLowercase() {
        assertThat(IdempotencyKeyNormalizer.normalize("\"018F0000-0000-7000-8000-000000000003\""))
                .isEqualTo("018f0000-0000-7000-8000-000000000003");
    }

    @Test
    void rejectsMissingQuotesWrongLengthAndInvalidUuid() {
        assertThatThrownBy(() -> IdempotencyKeyNormalizer.normalize(null))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> IdempotencyKeyNormalizer.normalize("018f0000-0000-7000-8000-000000000003"))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> IdempotencyKeyNormalizer.normalize("\"not-a-uuid\""))
                .isInstanceOf(RequestValidationException.class);
    }
}
