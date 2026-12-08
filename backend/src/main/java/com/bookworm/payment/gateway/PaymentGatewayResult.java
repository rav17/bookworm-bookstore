package com.bookworm.payment.gateway;

import com.bookworm.payment.model.PaymentAttemptStatus;

public record PaymentGatewayResult(PaymentAttemptStatus status, String gatewayReference) {}
