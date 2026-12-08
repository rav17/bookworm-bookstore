package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bookworm.payment.gateway.PaymentRefundGatewayResult;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentRefund;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.payment.model.PaymentSubmission;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import com.bookworm.payment.service.PaymentRefundTransactionService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentRefundTransactionServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID MEMBER_ID = UUID.fromString("1e50997e-a328-4e31-b410-58cc8dca72d4");
    private static final UUID ORDER_ID = UUID.fromString("a0d7b79d-55e8-47d7-b264-fddce2582c93");
    private static final String KEY = "7fe7fe02-06da-422d-a23f-01a978c31398";

    @Mock
    private PaymentAttemptRepository attempts;

    @Mock
    private PaymentRefundRepository refunds;

    private PaymentRefundTransactionService transactions;

    @BeforeEach
    void setUp() {
        transactions = new PaymentRefundTransactionService(
                attempts, refunds, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void successfulCompensationMarksTheOriginalSubmissionCompensatedExactlyOnce() {
        PaymentSubmission submission = new PaymentSubmission(
                MEMBER_ID, ORDER_ID, KEY, "a".repeat(64), PaymentSubmissionStatus.COMPENSATION_PENDING, NOW);
        PaymentAttempt payment = org.mockito.Mockito.mock(PaymentAttempt.class);
        when(payment.submission()).thenReturn(submission);
        PaymentRefund refund = new PaymentRefund(
                payment,
                PaymentRefundOperation.COMPENSATION,
                KEY,
                "b".repeat(64),
                new BigDecimal("25.00"),
                NOW);
        when(refunds.findForUpdateById(refund.id())).thenReturn(Optional.of(refund));

        transactions.applyGatewayOutcome(
                refund.id(), new PaymentRefundGatewayResult(PaymentRefundStatus.SUCCEEDED, "stable-refund"));
        transactions.applyGatewayOutcome(
                refund.id(), new PaymentRefundGatewayResult(PaymentRefundStatus.FAILED, "late-failure"));

        assertThat(refund.status()).isEqualTo(PaymentRefundStatus.SUCCEEDED);
        assertThat(refund.gatewayReference()).isEqualTo("stable-refund");
        assertThat(refund.completedAt()).isEqualTo(NOW);
        assertThat(submission.status()).isEqualTo(PaymentSubmissionStatus.COMPENSATED);
    }

    @Test
    void unknownRefundOutcomeRemainsUnresolvedForTheNextReconciliation() {
        PaymentAttempt payment = org.mockito.Mockito.mock(PaymentAttempt.class);
        PaymentRefund refund = new PaymentRefund(
                payment,
                PaymentRefundOperation.REFUND,
                KEY,
                "b".repeat(64),
                new BigDecimal("10.00"),
                NOW);
        when(refunds.findForUpdateById(refund.id())).thenReturn(Optional.of(refund));

        transactions.applyGatewayOutcome(
                refund.id(), new PaymentRefundGatewayResult(PaymentRefundStatus.UNKNOWN, "stable-refund"));

        assertThat(refund.status()).isEqualTo(PaymentRefundStatus.UNKNOWN);
        assertThat(refund.gatewayReference()).isEqualTo("stable-refund");
        assertThat(refund.completedAt()).isNull();
    }
}
