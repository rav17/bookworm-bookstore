package com.bookworm.payment.job;

import com.bookworm.payment.api.PaymentOrderRefundService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "bookworm.payments.refunds.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentOrderRefundJob {

    private final PaymentOrderRefundService refunds;
    private final int batchSize;

    public PaymentOrderRefundJob(
            PaymentOrderRefundService refunds,
            @Value("${bookworm.payments.refunds.batch-size:100}") int batchSize) {
        this.refunds = refunds;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${bookworm.payments.refunds.fixed-delay:PT1M}")
    public void processPendingRefunds() {
        refunds.processPending(batchSize);
    }
}
