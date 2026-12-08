package com.bookworm.payment.gateway;

import java.util.UUID;

public interface PaymentGateway {

    PaymentGatewayResult charge(PaymentGatewayRequest request);

    PaymentGatewayResult paymentStatus(UUID attemptId);

    PaymentRefundGatewayResult refund(PaymentRefundGatewayRequest request);

    PaymentRefundGatewayResult refundStatus(UUID refundId);
}
