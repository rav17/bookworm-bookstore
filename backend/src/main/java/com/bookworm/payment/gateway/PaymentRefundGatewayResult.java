package com.bookworm.payment.gateway;

import com.bookworm.payment.model.PaymentRefundStatus;

public record PaymentRefundGatewayResult(PaymentRefundStatus status, String gatewayReference) {}
