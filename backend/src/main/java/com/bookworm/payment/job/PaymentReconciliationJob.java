package com.bookworm.payment.job;

import com.bookworm.payment.service.PaymentReconciliationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "bookworm.payments.reconciliation.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationJob {

    private final PaymentReconciliationService reconciliation;
    private final int batchSize;

    public PaymentReconciliationJob(
            PaymentReconciliationService reconciliation,
            @Value("${bookworm.payments.reconciliation.batch-size:100}") int batchSize) {
        this.reconciliation = reconciliation;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${bookworm.payments.reconciliation.fixed-delay:PT1M}")
    public void reconcilePendingPayments() {
        reconciliation.reconcilePending(batchSize);
    }
}
