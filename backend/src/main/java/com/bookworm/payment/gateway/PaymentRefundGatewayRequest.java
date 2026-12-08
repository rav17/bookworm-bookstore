package com.bookworm.payment.gateway;

import com.bookworm.payment.model.PaymentRefundOperation;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRefundGatewayRequest(
        UUID refundId,
        UUID paymentId,
        PaymentRefundOperation operation,
        BigDecimal amount,
        String currency) {}
