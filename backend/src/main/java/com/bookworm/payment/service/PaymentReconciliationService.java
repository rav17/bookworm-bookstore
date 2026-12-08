package com.bookworm.payment.service;

import com.bookworm.payment.gateway.PaymentGateway;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.gateway.PaymentRefundGatewayResult;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.model.PaymentRefundStatus;
import com.bookworm.payment.persistence.PaymentAttemptRepository;
import com.bookworm.payment.persistence.PaymentRefundRepository;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class PaymentReconciliationService {

    private static final List<PaymentAttemptStatus> RECONCILABLE_STATUSES =
            List.of(PaymentAttemptStatus.PROCESSING, PaymentAttemptStatus.UNKNOWN);
    private static final List<PaymentRefundStatus> RECONCILABLE_REFUND_STATUSES =
            List.of(PaymentRefundStatus.PROCESSING, PaymentRefundStatus.UNKNOWN);

    private final PaymentAttemptRepository attempts;
    private final PaymentRefundRepository refunds;
    private final PaymentGateway gateway;
    private final PaymentFinalizationService finalization;
    private final PaymentRefundTransactionService refundTransactions;

    public PaymentReconciliationService(
            PaymentAttemptRepository attempts,
            PaymentRefundRepository refunds,
            PaymentGateway gateway,
            PaymentFinalizationService finalization,
            PaymentRefundTransactionService refundTransactions) {
        this.attempts = attempts;
        this.refunds = refunds;
        this.gateway = gateway;
        this.finalization = finalization;
        this.refundTransactions = refundTransactions;
    }

    public int reconcilePending(int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("Reconciliation batch size must be positive");
        }

        var page = PageRequest.of(0, batchSize);
        var pending = attempts.findPendingForReconciliation(RECONCILABLE_STATUSES, page);
        var pendingRefunds = refunds.findPendingForReconciliation(RECONCILABLE_REFUND_STATUSES, page);

        for (var attempt : pending) {
            var outcome = gateway.paymentStatus(attempt.id());
            finalization.applyReconciledGatewayOutcome(attempt.id(), outcome);
        }

        for (var refund : pendingRefunds) {
            PaymentRefundGatewayResult outcome;
            if (refund.status() == PaymentRefundStatus.PROCESSING) {
                outcome = gateway.refund(new PaymentRefundGatewayRequest(
                        refund.id(),
                        refund.payment().id(),
                        refund.operation(),
                        refund.amount(),
                        "INR"));
            } else {
                outcome = gateway.refundStatus(refund.id());
            }
            refundTransactions.applyGatewayOutcome(refund.id(), outcome);
        }
        return pending.size() + pendingRefunds.size();
    }
}
