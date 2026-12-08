package com.bookworm.payment.adapter.mock;

import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayRequest;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.gateway.PaymentRefundGatewayResult;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.platform.error.RequestValidationException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class MockPaymentGateway implements PaymentGateway {

    private final ConcurrentMap<UUID, PaymentAttemptStatus> paymentOutcomes = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, AtomicInteger> paymentStatusLookups = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, RefundPlan> refundPlans = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, RefundState> refundOutcomes = new ConcurrentHashMap<>();

    @Override
    public PaymentGatewayResult charge(PaymentGatewayRequest request) {
        validateToken(request.token());
        PaymentAttemptStatus existing = paymentOutcomes.get(request.attemptId());
        if (existing != null) {
            return paymentResult(request.attemptId(), existing);
        }

        PaymentAttemptStatus initial = switch (request.token()) {
            case "tok_success", "tok_refund_unknown", "tok_refund_failed" -> PaymentAttemptStatus.CAPTURED;
            case "tok_declined" -> PaymentAttemptStatus.DECLINED;
            case "tok_processing", "tok_unknown_before_processing" -> PaymentAttemptStatus.PROCESSING;
            case "tok_unknown" -> PaymentAttemptStatus.UNKNOWN;
            case "tok_timeout_after_capture" -> PaymentAttemptStatus.CAPTURED;
            default -> throw new RequestValidationException();
        };
        PaymentAttemptStatus prior = paymentOutcomes.putIfAbsent(request.attemptId(), initial);
        PaymentAttemptStatus recorded = prior == null ? initial : prior;
        if (prior == null) {
            if (request.token().equals("tok_timeout_after_capture")) {
                refundPlans.put(request.attemptId(), RefundPlan.successful());
                return paymentResult(request.attemptId(), PaymentAttemptStatus.UNKNOWN);
            }
            if (request.token().equals("tok_unknown_before_processing")) {
                paymentStatusLookups.putIfAbsent(request.attemptId(), new AtomicInteger());
                return paymentResult(request.attemptId(), PaymentAttemptStatus.UNKNOWN);
            }
            if (request.token().equals("tok_refund_unknown")) {
                refundPlans.put(request.attemptId(), RefundPlan.delayedSuccess());
            } else if (request.token().equals("tok_refund_failed")) {
                refundPlans.put(request.attemptId(), RefundPlan.failed());
            }
        }
        return paymentResult(request.attemptId(), recorded);
    }

    @Override
    public PaymentGatewayResult paymentStatus(UUID attemptId) {
        AtomicInteger lookups = paymentStatusLookups.get(attemptId);
        if (lookups != null && lookups.incrementAndGet() >= 2) {
            paymentOutcomes.replace(attemptId, PaymentAttemptStatus.PROCESSING, PaymentAttemptStatus.CAPTURED);
            paymentStatusLookups.remove(attemptId, lookups);
        }
        return paymentResult(attemptId, paymentOutcomes.getOrDefault(attemptId, PaymentAttemptStatus.UNKNOWN));
    }

    @Override
    public PaymentRefundGatewayResult refund(PaymentRefundGatewayRequest request) {
        RefundState existing = refundOutcomes.get(request.refundId());
        if (existing != null) {
            return refundResult(request.refundId(), existing.current());
        }

        RefundPlan plan = refundPlans.getOrDefault(request.paymentId(), RefundPlan.successful());
        RefundState initial = new RefundState(plan.finalStatus(), plan.lookupsBeforeFinal());
        RefundState prior = refundOutcomes.putIfAbsent(request.refundId(), initial);
        if (prior != null) {
            return refundResult(request.refundId(), prior.current());
        }
        return refundResult(
                request.refundId(),
                plan.delayed() ? PaymentRefundStatus.UNKNOWN : plan.finalStatus());
    }

    @Override
    public PaymentRefundGatewayResult refundStatus(UUID refundId) {
        RefundState state = refundOutcomes.get(refundId);
        if (state == null) {
            return refundResult(refundId, PaymentRefundStatus.UNKNOWN);
        }
        return refundResult(refundId, state.next());
    }

    private static void validateToken(String token) {
        if (token == null || token.isBlank() || token.length() > 256) {
            throw new RequestValidationException();
        }
        String digits = token.replaceAll("[\\s-]", "");
        if (digits.matches("\\d{12,19}") || digits.matches("\\d{3,4}")) {
            throw new RequestValidationException();
        }
    }

    private static PaymentGatewayResult paymentResult(UUID attemptId, PaymentAttemptStatus status) {
        return new PaymentGatewayResult(status, attemptId.toString());
    }

    private static PaymentRefundGatewayResult refundResult(UUID refundId, PaymentRefundStatus status) {
        return new PaymentRefundGatewayResult(status, refundId.toString());
    }

    private record RefundPlan(PaymentRefundStatus finalStatus, int lookupsBeforeFinal, boolean delayed) {

        static RefundPlan successful() {
            return new RefundPlan(PaymentRefundStatus.SUCCEEDED, 0, false);
        }

        static RefundPlan delayedSuccess() {
            return new RefundPlan(PaymentRefundStatus.SUCCEEDED, 1, true);
        }

        static RefundPlan failed() {
            return new RefundPlan(PaymentRefundStatus.FAILED, 0, false);
        }
    }

    private static final class RefundState {

        private final PaymentRefundStatus finalStatus;
        private final AtomicInteger pendingLookups;

        private RefundState(PaymentRefundStatus finalStatus, int pendingLookups) {
            this.finalStatus = finalStatus;
            this.pendingLookups = new AtomicInteger(pendingLookups);
        }

        PaymentRefundStatus current() {
            return pendingLookups.get() > 0 ? PaymentRefundStatus.UNKNOWN : finalStatus;
        }

        PaymentRefundStatus next() {
            return pendingLookups.getAndUpdate(value -> Math.max(0, value - 1)) > 0
                    ? PaymentRefundStatus.PROCESSING
                    : finalStatus;
        }
    }
}
