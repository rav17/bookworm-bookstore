package com.bookworm.payment.model;

public enum PaymentSubmissionStatus {
    NOT_REQUIRED,
    PROCESSING,
    UNKNOWN,
    DECLINED,
    SUCCEEDED,
    EXPIRED,
    COMPENSATION_PENDING,
    COMPENSATED
}
