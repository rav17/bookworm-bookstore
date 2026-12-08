package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import com.bookworm.payment.persistence.PaymentSubmissionRepository;
import com.bookworm.payment.service.PaymentFinalizationService;
import com.bookworm.payment.service.PaymentTransactionService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PaymentFinalizationServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("1e50997e-a328-4e31-b410-58cc8dca72d4");
    private static final UUID ORDER_ID = UUID.fromString("a0d7b79d-55e8-47d7-b264-fddce2582c93");
    private static final UUID SUBMISSION_ID = UUID.fromString("c5cecb8b-f84b-4828-aa64-c5a358fc2fa8");
    private static final UUID ATTEMPT_ID = UUID.fromString("a86e214a-97ef-4efb-b42c-05a8ce18841d");
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @ParameterizedTest(name = "{0} with {1} returns {2} and order {3}")
    @MethodSource("visibleOutcomes")
    void paymentResultAndOrderStateAgree(
            PaymentMethod method,
            PaymentSubmissionStatus submissionStatus,
            com.bookworm.contract.model.PaymentResult.StatusEnum expectedResult,
            OrderPaymentContext.Status expectedOrderStatus) {
        PaymentAttemptRepository attempts = mock(PaymentAttemptRepository.class);
        PaymentRefundRepository refunds = mock(PaymentRefundRepository.class);
        PaymentSubmissionRepository submissions = mock(PaymentSubmissionRepository.class);
        OrderPaymentConfirmationService confirmations = mock(OrderPaymentConfirmationService.class);
        OrderPaymentContextService contexts = mock(OrderPaymentContextService.class);
        PaymentFinalizationService finalization = new PaymentFinalizationService(
                attempts, refunds, submissions, confirmations, contexts, Clock.systemUTC());

        PaymentTransactionService.Reservation reservation = new PaymentTransactionService.Reservation(
                SUBMISSION_ID,
                MEMBER_ID,
                ORDER_ID,
                submissionStatus,
                method,
                ATTEMPT_ID,
                attemptStatus(submissionStatus),
                false);
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(context(expectedOrderStatus));

        var result = finalization.current(reservation);

        assertThat(result.getStatus()).isEqualTo(expectedResult);
        assertThat(result.getMethod()).isEqualTo(
                com.bookworm.contract.model.PaymentResult.MethodEnum.valueOf(method.name()));
        assertThat(result.getOrder().getStatus()).isEqualTo(
                com.bookworm.contract.model.Order.StatusEnum.valueOf(expectedOrderStatus.name()));
        assertThat(result.getOrder().getId()).isEqualTo(ORDER_ID);
    }

    private static Stream<Arguments> visibleOutcomes() {
        return Stream.of(PaymentMethod.values())
                .flatMap(method -> Stream.of(
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.SUCCEEDED,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.SUCCEEDED,
                                        OrderPaymentContext.Status.CONFIRMED),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.DECLINED,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.DECLINED,
                                        OrderPaymentContext.Status.PENDING_PAYMENT),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.PROCESSING,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.PROCESSING,
                                        OrderPaymentContext.Status.PENDING_PAYMENT),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.UNKNOWN,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.PROCESSING,
                                        OrderPaymentContext.Status.PENDING_PAYMENT),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.EXPIRED,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.EXPIRED,
                                        OrderPaymentContext.Status.EXPIRED),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.COMPENSATION_PENDING,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.COMPENSATION_PENDING,
                                        OrderPaymentContext.Status.EXPIRED),
                                Arguments.of(
                                        method,
                                        PaymentSubmissionStatus.COMPENSATED,
                                        com.bookworm.contract.model.PaymentResult.StatusEnum.COMPENSATED,
                                        OrderPaymentContext.Status.EXPIRED)))
                .toList()
                .stream();
    }

    private static PaymentAttemptStatus attemptStatus(PaymentSubmissionStatus status) {
        return switch (status) {
            case SUCCEEDED, COMPENSATION_PENDING, COMPENSATED -> PaymentAttemptStatus.CAPTURED;
            case DECLINED -> PaymentAttemptStatus.DECLINED;
            case PROCESSING -> PaymentAttemptStatus.PROCESSING;
            case UNKNOWN -> PaymentAttemptStatus.UNKNOWN;
            case EXPIRED -> PaymentAttemptStatus.UNKNOWN;
            case NOT_REQUIRED -> throw new IllegalArgumentException("A payment method is required for this outcome");
        };
    }

    private static OrderPaymentContext context(OrderPaymentContext.Status status) {
        return new OrderPaymentContext(
                ORDER_ID,
                MEMBER_ID,
                status,
                new BigDecimal("25.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("25.00"),
                "INR",
                NOW.minusSeconds(60),
                status == OrderPaymentContext.Status.CONFIRMED ? NOW : null,
                NOW.plusSeconds(840),
                List.of(),
                List.of());
    }
}
