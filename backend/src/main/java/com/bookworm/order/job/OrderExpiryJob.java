package com.bookworm.order.job;

import com.bookworm.order.service.OrderExpiryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "bookworm.orders.expiry.enabled", havingValue = "true", matchIfMissing = true)
public class OrderExpiryJob {

    private final OrderExpiryService expiries;
    private final int batchSize;

    public OrderExpiryJob(
            OrderExpiryService expiries,
            @Value("${bookworm.orders.expiry.batch-size:100}") int batchSize) {
        this.expiries = expiries;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${bookworm.orders.expiry.fixed-delay:PT1M}")
    public void expireDueOrders() {
        expiries.expireDueOrders(batchSize);
    }
}
