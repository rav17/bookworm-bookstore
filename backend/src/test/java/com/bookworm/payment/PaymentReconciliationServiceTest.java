package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.gateway.PaymentRefundGatewayResult;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentRefund;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import com.bookworm.payment.service.PaymentFinalizationService;
import com.bookworm.payment.service.PaymentReconciliationService;
import com.bookworm.payment.service.PaymentRefundTransactionService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class PaymentReconciliationServiceTest {

    private static final UUID FIRST_ATTEMPT_ID = UUID.fromString("a86e214a-97ef-4efb-b42c-05a8ce18841d");
    private static final UUID SECOND_ATTEMPT_ID = UUID.fromString("c5cecb8b-f84b-4828-aa64-c5a358fc2fa8");

    @Mock
    private PaymentAttemptRepository attempts;

    @Mock
    private PaymentRefundRepository refunds;

    @Mock
    private PaymentGateway gateway;

    @Mock
    private PaymentFinalizationService finalization;

    @Mock
    private PaymentRefundTransactionService refundTransactions;

    private PaymentReconciliationService reconciliation;

    @BeforeEach
    void setUp() {
        reconciliation = new PaymentReconciliationService(attempts, refunds, gateway, finalization, refundTransactions);
    }

    @Test
    void reconcilesOnlyTheBoundedProcessingAndUnknownBatchByStableAttemptId() {
        PaymentAttempt first = attempt(FIRST_ATTEMPT_ID);
        PaymentAttempt second = attempt(SECOND_ATTEMPT_ID);
        PaymentGatewayResult firstResult = new PaymentGatewayResult(PaymentAttemptStatus.CAPTURED, "stable-first");
        PaymentGatewayResult secondResult = new PaymentGatewayResult(PaymentAttemptStatus.DECLINED, "stable-second");
        when(attempts.findPendingForReconciliation(
                        List.of(PaymentAttemptStatus.PROCESSING, PaymentAttemptStatus.UNKNOWN), PageRequest.of(0, 2)))
                .thenReturn(List.of(first, second));
        when(refunds.findPendingForReconciliation(
                        List.of(PaymentRefundStatus.PROCESSING, PaymentRefundStatus.UNKNOWN), PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(gateway.paymentStatus(FIRST_ATTEMPT_ID)).thenReturn(firstResult);
        when(gateway.paymentStatus(SECOND_ATTEMPT_ID)).thenReturn(secondResult);

        int reconciled = reconciliation.reconcilePending(2);

        assertThat(reconciled).isEqualTo(2);
        verify(finalization).applyReconciledGatewayOutcome(FIRST_ATTEMPT_ID, firstResult);
        verify(finalization).applyReconciledGatewayOutcome(SECOND_ATTEMPT_ID, secondResult);
    }

    @Test
    void retriesProcessingRefundByStableIdAndQueriesUnknownRefundStatus() {
        UUID paymentId = UUID.fromString("90dc7415-4e84-4c24-a882-7e6ea8d60d3b");
        UUID processingRefundId = UUID.fromString("607c349e-a01e-42d3-b710-5a51422b01df");
        UUID unknownRefundId = UUID.fromString("68735bae-852c-4882-b8f8-e65fe04c1f52");
        PaymentAttempt payment = mock(PaymentAttempt.class);
        when(payment.id()).thenReturn(paymentId);
        PaymentRefund processing = refund(processingRefundId, PaymentRefundStatus.PROCESSING);
        PaymentRefund unknown = refund(unknownRefundId, PaymentRefundStatus.UNKNOWN);
        when(processing.payment()).thenReturn(payment);
        when(processing.operation()).thenReturn(PaymentRefundOperation.COMPENSATION);
        when(processing.amount()).thenReturn(new BigDecimal("25.00"));
        PaymentRefundGatewayRequest request = new PaymentRefundGatewayRequest(
                processingRefundId, paymentId, PaymentRefundOperation.COMPENSATION, new BigDecimal("25.00"), "INR");
        PaymentRefundGatewayResult processingResult =
                new PaymentRefundGatewayResult(PaymentRefundStatus.PROCESSING, "stable-processing");
        PaymentRefundGatewayResult unknownResult =
                new PaymentRefundGatewayResult(PaymentRefundStatus.SUCCEEDED, "stable-unknown");
        when(attempts.findPendingForReconciliation(
                        List.of(PaymentAttemptStatus.PROCESSING, PaymentAttemptStatus.UNKNOWN), PageRequest.of(0, 4)))
                .thenReturn(List.of());
        when(refunds.findPendingForReconciliation(
                        List.of(PaymentRefundStatus.PROCESSING, PaymentRefundStatus.UNKNOWN), PageRequest.of(0, 4)))
                .thenReturn(List.of(processing, unknown));
        when(gateway.refund(request)).thenReturn(processingResult);
        when(gateway.refundStatus(unknownRefundId)).thenReturn(unknownResult);

        int reconciled = reconciliation.reconcilePending(4);

        assertThat(reconciled).isEqualTo(2);
        verify(refundTransactions).applyGatewayOutcome(processingRefundId, processingResult);
        verify(refundTransactions).applyGatewayOutcome(unknownRefundId, unknownResult);
    }

    @Test
    void rejectsNonPositiveBatchSize() {
        assertThatThrownBy(() -> reconciliation.reconcilePending(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static PaymentAttempt attempt(UUID id) {
        PaymentAttempt attempt = mock(PaymentAttempt.class);
        when(attempt.id()).thenReturn(id);
        return attempt;
    }

    private static PaymentRefund refund(UUID id, PaymentRefundStatus status) {
        PaymentRefund refund = mock(PaymentRefund.class);
        when(refund.id()).thenReturn(id);
        when(refund.status()).thenReturn(status);
        return refund;
    }
}
