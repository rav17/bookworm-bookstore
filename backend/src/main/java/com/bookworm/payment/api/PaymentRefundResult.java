package com.bookworm.payment.api;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRefundResult(UUID refundId, UUID paymentAttemptId, BigDecimal amount, Status status) {

    public enum Status {
        PROCESSING,
        UNKNOWN,
        FAILED,
        SUCCEEDED
    }
}
