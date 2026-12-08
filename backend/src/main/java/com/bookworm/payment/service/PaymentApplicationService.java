package com.bookworm.payment.service;

import com.bookworm.contract.model.PaymentRequest;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayRequest;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class PaymentApplicationService {

    private final OrderPaymentContextService contexts;
    private final PaymentTransactionService transactions;
    private final PaymentGateway gateway;
    private final PaymentFinalizationService finalization;

    public PaymentApplicationService(
            OrderPaymentContextService contexts,
            PaymentTransactionService transactions,
            PaymentGateway gateway,
            PaymentFinalizationService finalization) {
        this.contexts = contexts;
        this.transactions = transactions;
        this.gateway = gateway;
        this.finalization = finalization;
    }

    public PaymentResult pay(UUID memberId, UUID orderId, String structuredKey, PaymentRequest request) {
        String idempotencyKey = IdempotencyKeyNormalizer.normalize(structuredKey);
        OrderPaymentContext order = contexts.getForPayment(memberId, orderId);
        PaymentMethod method = validateRequest(order.payable().signum(), request);
        String fingerprint = fingerprint(memberId, orderId, method);
        PaymentTransactionService.Reservation reservation;
        try {
            reservation = transactions.reserve(memberId, order, idempotencyKey, fingerprint, method);
        } catch (DataIntegrityViolationException concurrentReservation) {
            Optional<PaymentTransactionService.Reservation> recovered = transactions.recoverConcurrentReservation(
                    memberId, order, idempotencyKey, fingerprint, method);
            if (recovered.isEmpty()) {
                throw concurrentReservation;
            }
            reservation = recovered.orElseThrow();
        }

        if (reservation.status() == PaymentSubmissionStatus.NOT_REQUIRED) {
            return finalization.completeWithoutCharge(reservation);
        }
        if (reservation.status() == PaymentSubmissionStatus.EXPIRED) {
            return finalization.current(reservation);
        }
        if (!reservation.gatewayCallRequired()) {
            return finalization.current(reservation);
        }

        var outcome = gateway.charge(new PaymentGatewayRequest(
                reservation.attemptId(), reservation.method(), order.payable(), order.currency(), request.getToken()));
        return finalization.applyGatewayOutcome(reservation, outcome);
    }

    private static PaymentMethod validateRequest(int payableSign, PaymentRequest request) {
        String token = request == null ? null : request.getToken();
        if (token != null && isRawCardData(token)) {
            throw new RequestValidationException();
        }

        if (payableSign == 0) {
            if (request != null && (request.getMethod() != null || token != null)) {
                throw new RequestValidationException();
            }
            return null;
        }

        if (request == null
                || request.getMethod() == null
                || token == null
                || token.isBlank()
                || token.length() > 256) {
            throw new RequestValidationException();
        }
        return PaymentMethod.valueOf(request.getMethod().name());
    }

    private static boolean isRawCardData(String token) {
        String digits = token.replaceAll("[\\s-]", "");
        return digits.matches("\\d{12,19}") || digits.matches("\\d{3,4}");
    }

    private static String fingerprint(UUID memberId, UUID orderId, PaymentMethod method) {
        String canonical = String.join(
                "|",
                "bookworm-pay-order-v1",
                memberId.toString(),
                orderId.toString(),
                method == null ? "" : method.name());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the payment request fingerprint", impossible);
        }
    }
}
