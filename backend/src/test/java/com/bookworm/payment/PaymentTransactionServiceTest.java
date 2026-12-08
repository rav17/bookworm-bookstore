package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentSubmission;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentSubmissionRepository;
import com.bookworm.payment.service.PaymentTransactionService;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.PaymentInProgressException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentTransactionServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("1e50997e-a328-4e31-b410-58cc8dca72d4");
    private static final UUID ORDER_ID = UUID.fromString("a0d7b79d-55e8-47d7-b264-fddce2582c93");
    private static final String KEY = "7fe7fe02-06da-422d-a23f-01a978c31398";
    private static final String FINGERPRINT = "a".repeat(64);
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private PaymentSubmissionRepository submissions;

    @Mock
    private PaymentAttemptRepository attempts;

    @Mock
    private Clock clock;

    private PaymentTransactionService transactions;

    @BeforeEach
    void setUp() {
        transactions = new PaymentTransactionService(submissions, attempts, clock);
    }

    @Test
    void sameKeyInFlightSubmissionReturnsPaymentInProgress() {
        PaymentSubmission existing = submission(PaymentSubmissionStatus.PROCESSING);
        when(submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                        MEMBER_ID, PaymentSubmission.PAY_ORDER, KEY))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> transactions.reserve(
                        MEMBER_ID, context(), KEY, FINGERPRINT, PaymentMethod.UPI))
                .isInstanceOf(PaymentInProgressException.class);
    }

    @Test
    void sameKeyWithChangedInstructionsRemainsAnIdempotencyReuseError() {
        PaymentSubmission existing = submission(PaymentSubmissionStatus.PROCESSING);
        when(submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                        MEMBER_ID, PaymentSubmission.PAY_ORDER, KEY))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> transactions.reserve(
                        MEMBER_ID, context(), KEY, "b".repeat(64), PaymentMethod.DEBIT_CARD))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void concurrentDistinctKeyRecoversAsPaymentInProgress() {
        when(submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                        MEMBER_ID, PaymentSubmission.PAY_ORDER, KEY))
                .thenReturn(Optional.empty());
        when(attempts.findByOrderIdAndStatusIn(eq(ORDER_ID), anyList()))
                .thenReturn(List.of(org.mockito.Mockito.mock(PaymentAttempt.class)));

        assertThatThrownBy(() -> transactions.recoverConcurrentReservation(
                        MEMBER_ID, context(), KEY, FINGERPRINT, PaymentMethod.UPI))
                .isInstanceOf(PaymentInProgressException.class);
    }

    @Test
    void persistsSubmissionAndAttemptBeforeReturningGatewayWork() {
        when(clock.instant()).thenReturn(NOW);
        when(submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                        MEMBER_ID, PaymentSubmission.PAY_ORDER, KEY))
                .thenReturn(Optional.empty());
        when(attempts.findByOrderIdAndStatusIn(eq(ORDER_ID), anyList())).thenReturn(List.of());
        when(submissions.saveAndFlush(any(PaymentSubmission.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(attempts.saveAndFlush(any(PaymentAttempt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentTransactionService.Reservation reservation =
                transactions.reserve(MEMBER_ID, context(), KEY, FINGERPRINT, PaymentMethod.UPI);

        assertThat(reservation.gatewayCallRequired()).isTrue();
        assertThat(reservation.status()).isEqualTo(PaymentSubmissionStatus.PROCESSING);
        assertThat(reservation.attemptStatus()).isEqualTo(PaymentAttemptStatus.PROCESSING);
        InOrder writes = inOrder(submissions, attempts);
        writes.verify(submissions).saveAndFlush(any(PaymentSubmission.class));
        writes.verify(attempts).saveAndFlush(any(PaymentAttempt.class));
    }

    private static PaymentSubmission submission(PaymentSubmissionStatus status) {
        return new PaymentSubmission(MEMBER_ID, ORDER_ID, KEY, FINGERPRINT, status, NOW);
    }

    private static OrderPaymentContext context() {
        return new OrderPaymentContext(
                ORDER_ID,
                MEMBER_ID,
                OrderPaymentContext.Status.PENDING_PAYMENT,
                new BigDecimal("25.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("25.00"),
                "INR",
                NOW,
                null,
                NOW.plusSeconds(900),
                List.of(),
                List.of());
    }
}
