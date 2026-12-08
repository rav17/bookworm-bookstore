package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.contract.model.PaymentRequest;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayRequest;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.service.PaymentApplicationService;
import com.bookworm.payment.service.PaymentFinalizationService;
import com.bookworm.payment.service.PaymentTransactionService;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("1e50997e-a328-4e31-b410-58cc8dca72d4");
    private static final UUID ORDER_ID = UUID.fromString("a0d7b79d-55e8-47d7-b264-fddce2582c93");
    private static final UUID ATTEMPT_ID = UUID.fromString("a86e214a-97ef-4efb-b42c-05a8ce18841d");
    private static final UUID SUBMISSION_ID = UUID.fromString("c5cecb8b-f84b-4828-aa64-c5a358fc2fa8");

    @Mock
    private OrderPaymentContextService contexts;

    @Mock
    private PaymentTransactionService transactions;

    @Mock
    private PaymentGateway gateway;

    @Mock
    private PaymentFinalizationService finalization;

    private PaymentApplicationService payments;

    @BeforeEach
    void setUp() {
        payments = new PaymentApplicationService(contexts, transactions, gateway, finalization);
    }

    @Test
    void sendsOnlyTheServerRecordedAmountAndNeverFingerprintsTheReplacementToken() {
        OrderPaymentContext order = context(new BigDecimal("125.40"));
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(order);
        PaymentTransactionService.Reservation initial = activeReservation(PaymentMethod.CREDIT_CARD, true);
        PaymentTransactionService.Reservation replayReservation = activeReservation(PaymentMethod.CREDIT_CARD, false);
        when(transactions.reserve(eq(MEMBER_ID), eq(order), anyString(), anyString(), any()))
                .thenReturn(initial, replayReservation);
        when(gateway.charge(any(PaymentGatewayRequest.class)))
                .thenReturn(new PaymentGatewayResult(PaymentAttemptStatus.CAPTURED, ATTEMPT_ID.toString()));
        PaymentResult expected = new PaymentResult();
        when(finalization.applyGatewayOutcome(initial, new PaymentGatewayResult(
                        PaymentAttemptStatus.CAPTURED, ATTEMPT_ID.toString())))
                .thenReturn(expected);
        when(finalization.current(replayReservation)).thenReturn(expected);

        PaymentResult first = payments.pay(
                MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", request("tok_success"));
        PaymentResult replay = payments.pay(
                MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", request("replacement-token"));

        ArgumentCaptor<PaymentGatewayRequest> gatewayRequest = ArgumentCaptor.forClass(PaymentGatewayRequest.class);
        verify(gateway).charge(gatewayRequest.capture());
        assertThat(first).isSameAs(expected);
        assertThat(replay).isSameAs(expected);
        assertThat(gatewayRequest.getValue().amount()).isEqualByComparingTo("125.40");
        assertThat(gatewayRequest.getValue().currency()).isEqualTo("INR");
        assertThat(gatewayRequest.getValue().token()).isEqualTo("tok_success");

        ArgumentCaptor<String> fingerprints = ArgumentCaptor.forClass(String.class);
        verify(transactions, org.mockito.Mockito.times(2))
                .reserve(eq(MEMBER_ID), eq(order), anyString(), fingerprints.capture(), eq(PaymentMethod.CREDIT_CARD));
        assertThat(fingerprints.getAllValues()).containsOnly(fingerprints.getValue());
    }

    @Test
    void rejectsMissingInstructionsAndRawCardDataBeforeCreatingASubmission() {
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(context(new BigDecimal("5.00")));

        assertThatThrownBy(() -> payments.pay(
                        MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", null))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> payments.pay(
                        MEMBER_ID,
                        ORDER_ID,
                        "\"7fe7fe02-06da-422d-a23f-01a978c31398\"",
                        new PaymentRequest().method(PaymentRequest.MethodEnum.UPI)))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> payments.pay(
                        MEMBER_ID,
                        ORDER_ID,
                        "\"7fe7fe02-06da-422d-a23f-01a978c31398\"",
                        request("4111 1111 1111 1111")))
                .isInstanceOf(RequestValidationException.class)
                .hasMessageNotContaining("4111 1111 1111 1111");

        verify(transactions, never()).reserve(any(), any(), anyString(), anyString(), any());
        verify(gateway, never()).charge(any());
    }

    @Test
    void mapsEveryContractMethodToTheGatewayPort() {
        OrderPaymentContext order = context(new BigDecimal("25.00"));
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(order);
        when(transactions.reserve(eq(MEMBER_ID), eq(order), anyString(), anyString(), any()))
                .thenAnswer(invocation -> activeReservation(invocation.getArgument(4), true));
        when(gateway.charge(any(PaymentGatewayRequest.class)))
                .thenReturn(new PaymentGatewayResult(PaymentAttemptStatus.DECLINED, ATTEMPT_ID.toString()));
        when(finalization.applyGatewayOutcome(any(), any())).thenReturn(new PaymentResult());

        for (PaymentRequest.MethodEnum method : PaymentRequest.MethodEnum.values()) {
            payments.pay(
                    MEMBER_ID,
                    ORDER_ID,
                    "\"" + UUID.randomUUID() + "\"",
                    new PaymentRequest().method(method).token("opaque-token"));
        }

        ArgumentCaptor<PaymentGatewayRequest> requests = ArgumentCaptor.forClass(PaymentGatewayRequest.class);
        verify(gateway, org.mockito.Mockito.times(PaymentRequest.MethodEnum.values().length))
                .charge(requests.capture());
        assertThat(requests.getAllValues())
                .extracting(PaymentGatewayRequest::method)
                .containsExactly(PaymentMethod.values());
        assertThat(requests.getAllValues()).allSatisfy(request -> {
            assertThat(request.amount()).isEqualByComparingTo("25.00");
            assertThat(request.currency()).isEqualTo("INR");
        });
    }

    @Test
    void completesZeroPayableWithoutAttemptOrGatewayCall() {
        OrderPaymentContext order = context(BigDecimal.ZERO);
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(order);
        PaymentTransactionService.Reservation reservation = new PaymentTransactionService.Reservation(
                SUBMISSION_ID,
                MEMBER_ID,
                ORDER_ID,
                PaymentSubmissionStatus.NOT_REQUIRED,
                null,
                null,
                null,
                false);
        when(transactions.reserve(eq(MEMBER_ID), eq(order), anyString(), anyString(), eq(null)))
                .thenReturn(reservation);
        PaymentResult expected = new PaymentResult();
        when(finalization.completeWithoutCharge(reservation)).thenReturn(expected);

        PaymentResult result = payments.pay(
                MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", new PaymentRequest());

        assertThat(result).isSameAs(expected);
        verify(finalization).completeWithoutCharge(reservation);
        verify(gateway, never()).charge(any());
    }

    @Test
    void sameKeyReplayDoesNotCallGatewayForAReplacementToken() {
        OrderPaymentContext order = context(new BigDecimal("5.00"));
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(order);
        PaymentTransactionService.Reservation reservation = new PaymentTransactionService.Reservation(
                SUBMISSION_ID,
                MEMBER_ID,
                ORDER_ID,
                PaymentSubmissionStatus.PROCESSING,
                PaymentMethod.CREDIT_CARD,
                ATTEMPT_ID,
                PaymentAttemptStatus.PROCESSING,
                false);
        when(transactions.reserve(eq(MEMBER_ID), eq(order), anyString(), anyString(), eq(PaymentMethod.CREDIT_CARD)))
                .thenReturn(reservation);
        when(finalization.current(reservation)).thenReturn(new PaymentResult());

        payments.pay(
                MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", request("tok_success"));
        payments.pay(
                MEMBER_ID, ORDER_ID, "\"7fe7fe02-06da-422d-a23f-01a978c31398\"", request("replacement-token"));

        ArgumentCaptor<String> fingerprints = ArgumentCaptor.forClass(String.class);
        verify(transactions, org.mockito.Mockito.times(2))
                .reserve(eq(MEMBER_ID), eq(order), anyString(), fingerprints.capture(), eq(PaymentMethod.CREDIT_CARD));
        assertThat(fingerprints.getAllValues()).containsOnly(fingerprints.getValue());
        verify(gateway, never()).charge(any());
    }

    @Test
    void recoversPersistedReservationAfterAConcurrentUniquenessConflict() {
        OrderPaymentContext order = context(new BigDecimal("25.00"));
        when(contexts.getForPayment(MEMBER_ID, ORDER_ID)).thenReturn(order);
        PaymentTransactionService.Reservation recovered = activeReservation(PaymentMethod.CREDIT_CARD, false);
        when(transactions.reserve(eq(MEMBER_ID), eq(order), anyString(), anyString(), eq(PaymentMethod.CREDIT_CARD)))
                .thenThrow(new DataIntegrityViolationException("concurrent unique-key reservation"));
        when(transactions.recoverConcurrentReservation(
                        eq(MEMBER_ID), eq(order), anyString(), anyString(), eq(PaymentMethod.CREDIT_CARD)))
                .thenReturn(Optional.of(recovered));
        PaymentResult expected = new PaymentResult();
        when(finalization.current(recovered)).thenReturn(expected);

        PaymentResult result = payments.pay(
                MEMBER_ID,
                ORDER_ID,
                "\"7fe7fe02-06da-422d-a23f-01a978c31398\"",
                request("replacement-token"));

        assertThat(result).isSameAs(expected);
        verify(transactions).recoverConcurrentReservation(
                eq(MEMBER_ID), eq(order), anyString(), anyString(), eq(PaymentMethod.CREDIT_CARD));
        verify(gateway, never()).charge(any());
    }

    private static PaymentTransactionService.Reservation activeReservation(PaymentMethod method, boolean gatewayCall) {
        return new PaymentTransactionService.Reservation(
                SUBMISSION_ID,
                MEMBER_ID,
                ORDER_ID,
                PaymentSubmissionStatus.PROCESSING,
                method,
                ATTEMPT_ID,
                PaymentAttemptStatus.PROCESSING,
                gatewayCall);
    }

    private static PaymentRequest request(String token) {
        return new PaymentRequest().method(PaymentRequest.MethodEnum.CREDIT_CARD).token(token);
    }

    private static OrderPaymentContext context(BigDecimal payable) {
        return new OrderPaymentContext(
                ORDER_ID,
                MEMBER_ID,
                OrderPaymentContext.Status.PENDING_PAYMENT,
                payable,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                payable,
                "INR",
                Instant.parse("2026-01-01T10:00:00Z"),
                null,
                Instant.parse("2026-01-01T10:15:00Z"),
                java.util.List.of(),
                java.util.List.of());
    }
}
