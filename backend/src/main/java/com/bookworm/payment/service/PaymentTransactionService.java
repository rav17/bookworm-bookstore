package com.bookworm.payment.service;

import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentMethod;
import com.bookworm.payment.model.PaymentSubmission;
import com.bookworm.payment.model.PaymentSubmissionStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentSubmissionRepository;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.PaymentInProgressException;
import com.bookworm.platform.error.ResourceConflictException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentTransactionService {

    private static final List<PaymentAttemptStatus> ACTIVE_ATTEMPT_STATUSES =
            List.of(PaymentAttemptStatus.PROCESSING, PaymentAttemptStatus.UNKNOWN, PaymentAttemptStatus.CAPTURED);

    private final PaymentSubmissionRepository submissions;
    private final PaymentAttemptRepository attempts;
    private final Clock clock;

    public PaymentTransactionService(
            PaymentSubmissionRepository submissions, PaymentAttemptRepository attempts, Clock clock) {
        this.submissions = submissions;
        this.attempts = attempts;
        this.clock = clock;
    }

    @Transactional
    public Reservation reserve(
            UUID memberId,
            OrderPaymentContext order,
            String idempotencyKey,
            String requestFingerprint,
            PaymentMethod method) {
        var existing = submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                memberId, PaymentSubmission.PAY_ORDER, idempotencyKey);
        if (existing.isPresent()) {
            PaymentSubmission submission = existing.orElseThrow();
            if (!submission.requestFingerprint().equals(requestFingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            if (submission.status() == PaymentSubmissionStatus.PROCESSING
                    || submission.status() == PaymentSubmissionStatus.UNKNOWN) {
                throw new PaymentInProgressException();
            }
            PaymentAttempt attempt = attempts.findBySubmission_Id(submission.id()).orElse(null);
            return reservation(submission, attempt, method, false);
        }

        if (order.status() == OrderPaymentContext.Status.CONFIRMED) {
            throw new ResourceConflictException();
        }

        Instant now = clock.instant();
        if (order.status() == OrderPaymentContext.Status.EXPIRED) {
            PaymentSubmission submission = submissions.saveAndFlush(new PaymentSubmission(
                    memberId,
                    order.orderId(),
                    idempotencyKey,
                    requestFingerprint,
                    PaymentSubmissionStatus.EXPIRED,
                    now));
            return reservation(submission, null, method, false);
        }

        if (order.payable().signum() == 0) {
            PaymentSubmission submission = submissions.saveAndFlush(new PaymentSubmission(
                    memberId,
                    order.orderId(),
                    idempotencyKey,
                    requestFingerprint,
                    PaymentSubmissionStatus.NOT_REQUIRED,
                    now));
            return reservation(submission, null, null, false);
        }

        if (attempts.findByOrderIdAndStatusIn(order.orderId(), ACTIVE_ATTEMPT_STATUSES).size() > 0) {
            throw new PaymentInProgressException();
        }

        PaymentSubmission submission = submissions.saveAndFlush(new PaymentSubmission(
                memberId,
                order.orderId(),
                idempotencyKey,
                requestFingerprint,
                PaymentSubmissionStatus.PROCESSING,
                now));
        PaymentAttempt attempt = attempts.saveAndFlush(new PaymentAttempt(
                submission, order.orderId(), memberId, method, order.payable(), now));
        return reservation(submission, attempt, method, true);
    }

    @Transactional
    public Optional<Reservation> recoverConcurrentReservation(
            UUID memberId,
            OrderPaymentContext order,
            String idempotencyKey,
            String requestFingerprint,
            PaymentMethod method) {
        var existing = submissions.findForUpdateByMemberIdAndOperationAndIdempotencyKey(
                memberId, PaymentSubmission.PAY_ORDER, idempotencyKey);
        if (existing.isPresent()) {
            PaymentSubmission submission = existing.orElseThrow();
            if (!submission.requestFingerprint().equals(requestFingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            if (submission.status() == PaymentSubmissionStatus.PROCESSING
                    || submission.status() == PaymentSubmissionStatus.UNKNOWN) {
                throw new PaymentInProgressException();
            }
            PaymentAttempt attempt = attempts.findBySubmission_Id(submission.id()).orElse(null);
            return Optional.of(reservation(submission, attempt, method, false));
        }

        if (!attempts.findByOrderIdAndStatusIn(order.orderId(), ACTIVE_ATTEMPT_STATUSES).isEmpty()) {
            throw new PaymentInProgressException();
        }
        return Optional.empty();
    }

    private static Reservation reservation(
            PaymentSubmission submission, PaymentAttempt attempt, PaymentMethod method, boolean gatewayCallRequired) {
        return new Reservation(
                submission.id(),
                submission.memberId(),
                submission.orderId(),
                submission.status(),
                method,
                attempt == null ? null : attempt.id(),
                attempt == null ? null : attempt.status(),
                gatewayCallRequired);
    }

    public record Reservation(
            UUID submissionId,
            UUID memberId,
            UUID orderId,
            PaymentSubmissionStatus status,
            PaymentMethod method,
            UUID attemptId,
            PaymentAttemptStatus attemptStatus,
            boolean gatewayCallRequired) {}
}
