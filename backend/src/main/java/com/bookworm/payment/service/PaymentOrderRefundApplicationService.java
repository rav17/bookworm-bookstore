package com.bookworm.payment.service;

import com.bookworm.order.api.RefundWorkOutcome;
import com.bookworm.order.api.RefundWorkService;
import com.bookworm.payment.api.PaymentOrderRefundService;
import com.bookworm.payment.api.PaymentRefundService;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.platform.error.ResourceConflictException;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class PaymentOrderRefundApplicationService implements PaymentOrderRefundService {

    private static final List<PaymentAttemptStatus> CAPTURED = List.of(PaymentAttemptStatus.CAPTURED);

    private final RefundWorkService refundWork;
    private final PaymentAttemptRepository attempts;
    private final PaymentRefundService refunds;

    public PaymentOrderRefundApplicationService(
            RefundWorkService refundWork, PaymentAttemptRepository attempts, PaymentRefundService refunds) {
        this.refundWork = refundWork;
        this.attempts = attempts;
        this.refunds = refunds;
    }

    @Override
    public int processPending(int batchSize) {
        if (batchSize < 1 || batchSize > 500) {
            throw new IllegalArgumentException("Refund batch size must be between 1 and 500");
        }

        var workItems = refundWork.findPending(batchSize);
        for (var work : workItems) {
            var capturedAttempts = attempts.findByOrderIdAndStatusIn(work.orderId(), CAPTURED);
            if (capturedAttempts.size() != 1) {
                throw new ResourceConflictException();
            }

            var result = refunds.refund(capturedAttempts.getFirst().id(), work.id(), work.amount());
            refundWork.recordOutcome(
                    work.id(),
                    RefundWorkOutcome.valueOf(result.status().name()),
                    "PAYMENT_" + result.status().name());
        }
        return workItems.size();
    }
}
