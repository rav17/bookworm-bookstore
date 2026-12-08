package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.payment.adapter.mock.MockPaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayRequest;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MockPaymentGatewayTest {

    private final MockPaymentGateway gateway = new MockPaymentGateway();

    @Test
    void handlesSupportedMethodsAndDeterministicPaymentOutcomes() {
        PaymentMethod[] methods = PaymentMethod.values();
        for (int index = 0; index < methods.length; index++) {
            var result = gateway.charge(request(UUID.randomUUID(), methods[index], "tok_success"));
            assertThat(result.status()).isEqualTo(PaymentAttemptStatus.CAPTURED);
        }
        assertThat(gateway.charge(request(UUID.randomUUID(), PaymentMethod.CREDIT_CARD, "tok_declined")).status())
                .isEqualTo(PaymentAttemptStatus.DECLINED);
        assertThat(gateway.charge(request(UUID.randomUUID(), PaymentMethod.CREDIT_CARD, "tok_processing")).status())
                .isEqualTo(PaymentAttemptStatus.PROCESSING);
    }

    @Test
    void usesStableReferencesForUnknownAndTimeoutOutcomes() {
        UUID attemptId = UUID.randomUUID();

        assertThat(gateway.charge(request(attemptId, PaymentMethod.CREDIT_CARD, "tok_timeout_after_capture")).status())
                .isEqualTo(PaymentAttemptStatus.UNKNOWN);
        assertThat(gateway.paymentStatus(attemptId).status()).isEqualTo(PaymentAttemptStatus.CAPTURED);
        assertThat(gateway.charge(request(attemptId, PaymentMethod.CREDIT_CARD, "tok_declined")).status())
                .isEqualTo(PaymentAttemptStatus.CAPTURED);
    }

    @Test
    void unknownBeforeProcessingResolvesThroughTheSameStableAttempt() {
        UUID attemptId = UUID.randomUUID();

        assertThat(gateway.charge(request(
                        attemptId, PaymentMethod.CREDIT_CARD, "tok_unknown_before_processing"))
                        .status())
                .isEqualTo(PaymentAttemptStatus.UNKNOWN);
        assertThat(gateway.paymentStatus(attemptId).status()).isEqualTo(PaymentAttemptStatus.PROCESSING);
        assertThat(gateway.paymentStatus(attemptId).status()).isEqualTo(PaymentAttemptStatus.CAPTURED);
        assertThat(gateway.charge(request(attemptId, PaymentMethod.CREDIT_CARD, "tok_declined")).status())
                .isEqualTo(PaymentAttemptStatus.CAPTURED);
    }

    @Test
    void rejectsRawCardDataWithoutEchoingTheSensitiveValue() {
        for (String token : new String[] {"4111 1111 1111 1111", "123", "1234"}) {
            assertThatThrownBy(() -> gateway.charge(request(UUID.randomUUID(), PaymentMethod.CREDIT_CARD, token)))
                    .isInstanceOf(RequestValidationException.class)
                    .hasMessageNotContaining(token);
        }
    }

    @Test
    void redactsTokenFromGatewayRequestStringRepresentation() {
        PaymentGatewayRequest request = request(UUID.randomUUID(), PaymentMethod.CREDIT_CARD, "opaque-sensitive-token");

        assertThat(request.toString()).contains("[REDACTED]").doesNotContain("opaque-sensitive-token");
    }

    @Test
    void refundsUseTheSameStableReferenceAndCanRemainUnknownBeforeResolution() {
        UUID paymentId = UUID.randomUUID();
        UUID refundId = UUID.randomUUID();
        gateway.charge(request(paymentId, PaymentMethod.CREDIT_CARD, "tok_refund_unknown"));
        PaymentRefundGatewayRequest refund = new PaymentRefundGatewayRequest(
                refundId,
                paymentId,
                PaymentRefundOperation.REFUND,
                new BigDecimal("10.00"),
                "INR");

        assertThat(gateway.refund(refund).status()).isEqualTo(PaymentRefundStatus.UNKNOWN);
        assertThat(gateway.refundStatus(refundId).status()).isEqualTo(PaymentRefundStatus.PROCESSING);
        assertThat(gateway.refundStatus(refundId).status()).isEqualTo(PaymentRefundStatus.SUCCEEDED);
    }

    private static PaymentGatewayRequest request(UUID id, PaymentMethod method, String token) {
        return new PaymentGatewayRequest(id, method, new BigDecimal("10.00"), "INR", token);
    }
}
