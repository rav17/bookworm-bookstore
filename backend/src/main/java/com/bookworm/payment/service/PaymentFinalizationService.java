package com.bookworm.payment.service;

import com.bookworm.contract.model.Order;
import com.bookworm.contract.model.Order.CurrencyEnum;
import com.bookworm.contract.model.Order.StatusEnum;
import com.bookworm.contract.model.OrderLine;
import com.bookworm.contract.model.OrderLine.DeliveryClassEnum;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.contract.model.PaymentResult.MethodEnum;
import com.bookworm.contract.model.PriceBreakdown;
import com.bookworm.contract.model.StatusChange;
import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.order.payment.OrderPaymentConfirmationService.ConfirmationOutcome;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentRefund;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentSubmission;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import com.bookworm.payment.persistence.PaymentSubmissionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentFinalizationService {

    private final PaymentAttemptRepository attempts;
    private final PaymentRefundRepository refunds;
    private final PaymentSubmissionRepository submissions;
    private final OrderPaymentConfirmationService confirmations;
    private final OrderPaymentContextService contexts;
    private final Clock clock;

    public PaymentFinalizationService(
            PaymentAttemptRepository attempts,
            PaymentRefundRepository refunds,
            PaymentSubmissionRepository submissions,
            OrderPaymentConfirmationService confirmations,
            OrderPaymentContextService contexts,
            Clock clock) {
        this.attempts = attempts;
        this.refunds = refunds;
        this.submissions = submissions;
        this.confirmations = confirmations;
        this.contexts = contexts;
        this.clock = clock;
    }

    @Transactional
    public PaymentResult completeWithoutCharge(PaymentTransactionService.Reservation reservation) {
        ConfirmationOutcome outcome = confirmations.confirm(reservation.orderId());
        PaymentSubmission submission = submissions.findById(reservation.submissionId()).orElseThrow();
        PaymentSubmissionStatus status = outcome == ConfirmationOutcome.EXPIRED
                ? PaymentSubmissionStatus.EXPIRED
                : PaymentSubmissionStatus.NOT_REQUIRED;
        if (outcome == ConfirmationOutcome.INVALID_TRANSITION) {
            throw new IllegalStateException("A zero-payable order could not be confirmed");
        }
        submission.updateStatus(status, clock.instant());
        OrderPaymentContext context = contexts.getForPayment(reservation.memberId(), reservation.orderId());
        return response(context, reservation, status);
    }

    @Transactional
    public PaymentResult applyGatewayOutcome(
            PaymentTransactionService.Reservation reservation, PaymentGatewayResult gatewayResult) {
        PaymentAttempt attempt = attempts.findForUpdateById(reservation.attemptId()).orElseThrow();
        return applyGatewayOutcome(attempt, reservation, gatewayResult);
    }

    @Transactional
    public PaymentResult applyReconciledGatewayOutcome(UUID attemptId, PaymentGatewayResult gatewayResult) {
        PaymentAttempt attempt = attempts.findForUpdateById(attemptId).orElseThrow();
        PaymentSubmission submission = attempt.submission();
        PaymentTransactionService.Reservation reservation = new PaymentTransactionService.Reservation(
                submission.id(),
                submission.memberId(),
                submission.orderId(),
                submission.status(),
                attempt.method(),
                attempt.id(),
                attempt.status(),
                false);
        return applyGatewayOutcome(attempt, reservation, gatewayResult);
    }

    private PaymentResult applyGatewayOutcome(
            PaymentAttempt attempt,
            PaymentTransactionService.Reservation reservation,
            PaymentGatewayResult gatewayResult) {
        PaymentSubmission submission = attempt.submission();

        if (attempt.status() == PaymentAttemptStatus.CAPTURED
                || attempt.status() == PaymentAttemptStatus.DECLINED) {
            OrderPaymentContext current = contexts.getForPayment(reservation.memberId(), reservation.orderId());
            return response(current, reservation, submission.status());
        }

        Instant now = clock.instant();
        PaymentAttemptStatus outcome = gatewayResult.status();
        if (outcome == PaymentAttemptStatus.PROCESSING) {
            return response(
                    contexts.getForPayment(reservation.memberId(), reservation.orderId()),
                    reservation,
                    PaymentSubmissionStatus.PROCESSING);
        }

        attempt.resolve(outcome, gatewayResult.gatewayReference(), now);
        PaymentSubmissionStatus submissionStatus = switch (outcome) {
            case UNKNOWN -> PaymentSubmissionStatus.UNKNOWN;
            case DECLINED -> PaymentSubmissionStatus.DECLINED;
            case CAPTURED -> confirmOrder(attempt, reservation.orderId(), now);
            case PROCESSING -> throw new IllegalStateException("Processing outcomes are not final");
        };
        submission.updateStatus(submissionStatus, now);
        OrderPaymentContext context = contexts.getForPayment(reservation.memberId(), reservation.orderId());
        return response(context, reservation, submissionStatus);
    }

    @Transactional
    public PaymentResult current(PaymentTransactionService.Reservation reservation) {
        OrderPaymentContext context = contexts.getForPayment(reservation.memberId(), reservation.orderId());
        return response(context, reservation, reservation.status());
    }

    private PaymentSubmissionStatus confirmOrder(PaymentAttempt attempt, UUID orderId, Instant now) {
        ConfirmationOutcome outcome = confirmations.confirm(orderId);
        return switch (outcome) {
            case CONFIRMED, ALREADY_CONFIRMED -> PaymentSubmissionStatus.SUCCEEDED;
            case EXPIRED, INVALID_TRANSITION -> {
                createCompensationIfMissing(attempt, now);
                yield PaymentSubmissionStatus.COMPENSATION_PENDING;
            }
        };
    }

    private void createCompensationIfMissing(PaymentAttempt attempt, Instant now) {
        String idempotencyKey = attempt.id().toString();
        if (refunds.findForUpdateByPaymentIdAndOperationAndIdempotencyKey(
                        attempt.id(), PaymentRefundOperation.COMPENSATION, idempotencyKey)
                .isEmpty()) {
            refunds.saveAndFlush(new PaymentRefund(
                    attempt,
                    PaymentRefundOperation.COMPENSATION,
                    idempotencyKey,
                    compensationFingerprint(attempt.id()),
                    attempt.amount(),
                    now));
        }
    }

    private static String compensationFingerprint(UUID attemptId) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("bookworm-compensation-v1|" + attemptId).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the compensation fingerprint", impossible);
        }
    }

    private static PaymentResult response(
            OrderPaymentContext context,
            PaymentTransactionService.Reservation reservation,
            PaymentSubmissionStatus submissionStatus) {
        PaymentResult result = new PaymentResult(
                PaymentResult.StatusEnum.valueOf(resultStatus(submissionStatus).name()),
                reservation.submissionId(),
                context.payable(),
                PaymentResult.CurrencyEnum.valueOf(context.currency()),
                toContractOrder(context));
        if (reservation.method() != null) {
            result.method(MethodEnum.valueOf(reservation.method().name()));
        }
        if (reservation.attemptId() != null) {
            result.paymentAttemptId(reservation.attemptId());
        }
        return result;
    }

    private static PaymentResult.StatusEnum resultStatus(PaymentSubmissionStatus status) {
        return switch (status) {
            case NOT_REQUIRED -> PaymentResult.StatusEnum.NOT_REQUIRED;
            case PROCESSING, UNKNOWN -> PaymentResult.StatusEnum.PROCESSING;
            case DECLINED -> PaymentResult.StatusEnum.DECLINED;
            case SUCCEEDED -> PaymentResult.StatusEnum.SUCCEEDED;
            case EXPIRED -> PaymentResult.StatusEnum.EXPIRED;
            case COMPENSATION_PENDING -> PaymentResult.StatusEnum.COMPENSATION_PENDING;
            case COMPENSATED -> PaymentResult.StatusEnum.COMPENSATED;
        };
    }

    private static Order toContractOrder(OrderPaymentContext context) {
        List<OrderLine> lines = context.items().stream()
                .map(item -> new OrderLine(
                        item.bookFormatId(),
                        item.title(),
                        item.format(),
                        DeliveryClassEnum.valueOf(item.deliveryClass()),
                        item.quantity(),
                        item.unitPrice(),
                        item.lineTotal()))
                .toList();
        List<StatusChange> history = context.statusHistory().stream()
                .map(change -> new StatusChange(
                        com.bookworm.contract.model.StatusChange.StatusEnum.valueOf(change.status()),
                        OffsetDateTime.ofInstant(change.changedAt(), ZoneOffset.UTC)))
                .toList();
        Order order = new Order(
                context.orderId(),
                OffsetDateTime.ofInstant(context.placedAt(), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(context.expiresAt(), ZoneOffset.UTC),
                StatusEnum.valueOf(context.status().name()),
                lines,
                new PriceBreakdown(
                        context.subtotal(),
                        context.tax(),
                        context.delivery(),
                        context.couponDiscount(),
                        context.pointsValue(),
                        context.payable()),
                CurrencyEnum.valueOf(context.currency()),
                history);
        Instant confirmedAt = context.confirmedAt();
        if (confirmedAt != null) {
            order.confirmedAt(OffsetDateTime.ofInstant(confirmedAt, ZoneOffset.UTC));
        }
        return order;
    }
}
