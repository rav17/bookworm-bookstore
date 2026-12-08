package com.bookworm.payment.service;

import com.bookworm.payment.api.PaymentRefundResult;
import com.bookworm.payment.api.PaymentRefundService;
import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentRefundApplicationService implements PaymentRefundService {

    private final PaymentRefundTransactionService transactions;
    private final PaymentGateway gateway;

    public PaymentRefundApplicationService(PaymentRefundTransactionService transactions, PaymentGateway gateway) {
        this.transactions = transactions;
        this.gateway = gateway;
    }

    @Override
    public PaymentRefundResult refund(UUID paymentAttemptId, UUID idempotencyKey, BigDecimal amount) {
        if (paymentAttemptId == null || idempotencyKey == null || amount == null) {
            throw new RequestValidationException();
        }
        String fingerprint = fingerprint(paymentAttemptId, amount);
        var reservation = transactions.reserve(paymentAttemptId, idempotencyKey, fingerprint, amount);
        PaymentRefundTransactionService.RefundSnapshot result;
        if (reservation.gatewayCallRequired()) {
            var gatewayResult = gateway.refund(new PaymentRefundGatewayRequest(
                    reservation.refundId(),
                    reservation.paymentId(),
                    PaymentRefundOperation.REFUND,
                    reservation.amount(),
                    "INR"));
            result = transactions.applyGatewayOutcome(reservation.refundId(), gatewayResult);
        } else {
            result = transactions.current(reservation.refundId());
        }
        return new PaymentRefundResult(
                result.refundId(),
                result.paymentId(),
                result.amount(),
                PaymentRefundResult.Status.valueOf(result.status().name()));
    }

    private static String fingerprint(UUID paymentAttemptId, BigDecimal amount) {
        String canonical = String.join(
                "|", "bookworm-refund-v1", PaymentRefundOperation.REFUND.name(), paymentAttemptId.toString(),
                amount.stripTrailingZeros().toPlainString());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the refund request fingerprint", impossible);
        }
    }
}
