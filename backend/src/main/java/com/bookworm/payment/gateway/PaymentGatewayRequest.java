package com.bookworm.payment.gateway;

import com.bookworm.payment.model.PaymentMethod;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentGatewayRequest(
        UUID attemptId, PaymentMethod method, BigDecimal amount, String currency, String token) {

    @Override
    public String toString() {
        return "PaymentGatewayRequest[attemptId=" + attemptId + ", method=" + method + ", amount=" + amount
                + ", currency=" + currency + ", token=[REDACTED]]";
    }
}
