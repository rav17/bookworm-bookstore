package com.bookworm.payment.service;

import com.bookworm.payment.gateway.PaymentRefundGatewayResult;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentRefund;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentRefundTransactionService {

    private static final List<PaymentRefundStatus> RESERVED_REFUND_STATUSES =
            List.of(PaymentRefundStatus.PROCESSING, PaymentRefundStatus.UNKNOWN, PaymentRefundStatus.SUCCEEDED);

    private final PaymentAttemptRepository attempts;
    private final PaymentRefundRepository refunds;
    private final Clock clock;

    public PaymentRefundTransactionService(
            PaymentAttemptRepository attempts, PaymentRefundRepository refunds, Clock clock) {
        this.attempts = attempts;
        this.refunds = refunds;
        this.clock = clock;
    }

    @Transactional
    public RefundReservation reserve(UUID paymentId, UUID idempotencyKey, String fingerprint, BigDecimal amount) {
        if (paymentId == null || idempotencyKey == null || fingerprint == null || !fingerprint.matches("[0-9a-f]{64}")) {
            throw new RequestValidationException();
        }
        BigDecimal normalizedAmount = normalizeAmount(amount);
        PaymentAttempt payment = attempts.findForUpdateById(paymentId).orElseThrow(ResourceNotFoundException::new);
        if (payment.status() != PaymentAttemptStatus.CAPTURED) {
            throw new ResourceConflictException();
        }

        var existing = refunds.findForUpdateByPaymentIdAndOperationAndIdempotencyKey(
                paymentId, PaymentRefundOperation.REFUND, idempotencyKey.toString());
        if (existing.isPresent()) {
            PaymentRefund refund = existing.orElseThrow();
            if (!refund.requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            return reservation(refund, false);
        }

        BigDecimal alreadyReserved =
                refunds.sumAmountsByPaymentIdAndStatusIn(paymentId, RESERVED_REFUND_STATUSES);
        if (normalizedAmount.compareTo(payment.amount().subtract(alreadyReserved)) > 0) {
            throw new ResourceConflictException();
        }

        PaymentRefund refund = refunds.saveAndFlush(new PaymentRefund(
                payment,
                PaymentRefundOperation.REFUND,
                idempotencyKey.toString(),
                fingerprint,
                normalizedAmount,
                clock.instant()));
        return reservation(refund, true);
    }

    @Transactional
    public RefundSnapshot applyGatewayOutcome(UUID refundId, PaymentRefundGatewayResult gatewayResult) {
        PaymentRefund refund = refunds.findForUpdateById(refundId).orElseThrow();
        if (refund.status() == PaymentRefundStatus.FAILED || refund.status() == PaymentRefundStatus.SUCCEEDED) {
            return snapshot(refund);
        }
        if (gatewayResult.status() == PaymentRefundStatus.PROCESSING) {
            return snapshot(refund);
        }

        var now = clock.instant();
        refund.resolve(gatewayResult.status(), gatewayResult.gatewayReference(), now);
        if (refund.operation() == PaymentRefundOperation.COMPENSATION
                && gatewayResult.status() == PaymentRefundStatus.SUCCEEDED) {
            refund.payment().submission().updateStatus(PaymentSubmissionStatus.COMPENSATED, now);
        }
        return snapshot(refund);
    }

    @Transactional(readOnly = true)
    public RefundSnapshot current(UUID refundId) {
        return refunds.findById(refundId)
                .map(PaymentRefundTransactionService::snapshot)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new RequestValidationException();
        }
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException invalidScale) {
            throw new RequestValidationException();
        }
    }

    private static RefundReservation reservation(PaymentRefund refund, boolean gatewayCallRequired) {
        return new RefundReservation(
                refund.id(),
                refund.payment().id(),
                refund.amount(),
                refund.status(),
                gatewayCallRequired);
    }

    private static RefundSnapshot snapshot(PaymentRefund refund) {
        return new RefundSnapshot(refund.id(), refund.payment().id(), refund.amount(), refund.status());
    }

    public record RefundReservation(
            UUID refundId, UUID paymentId, BigDecimal amount, PaymentRefundStatus status, boolean gatewayCallRequired) {}

    public record RefundSnapshot(UUID refundId, UUID paymentId, BigDecimal amount, PaymentRefundStatus status) {}
}
