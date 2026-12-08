package com.bookworm.order.service;

import com.bookworm.order.model.Order;
import com.bookworm.order.persistence.OrderRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderExpiryService {

    private static final int BOOK_EXPIRY_BATCH_SIZE = 100;

    private final OrderRepository orders;
    private final OrderExpiryEffects effects;
    private final Clock clock;

    public OrderExpiryService(OrderRepository orders, OrderExpiryEffects effects, Clock clock) {
        this.orders = orders;
        this.effects = effects;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int expireDueOrders(int batchSize) {
        requireBatchSize(batchSize);
        Instant now = clock.instant();
        return expireSelected(orders.findDueOrderIdsForUpdate(now, batchSize), now);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int expireDueOrdersForBooks(Collection<UUID> bookIds) {
        if (bookIds.isEmpty()) {
            return 0;
        }
        Instant now = clock.instant();
        int expired = 0;
        List<UUID> due;
        do {
            due = orders.findDueOrderIdsForBooksForUpdate(now, bookIds, BOOK_EXPIRY_BATCH_SIZE);
            expired += expireSelected(due, now);
        } while (due.size() == BOOK_EXPIRY_BATCH_SIZE);
        return expired;
    }

    private int expireSelected(List<UUID> orderIds, Instant now) {
        int expired = 0;
        for (UUID orderId : orderIds) {
            Order order = orders.findForUpdateById(orderId)
                    .orElseThrow(() -> new IllegalStateException("A locked due order disappeared"));
            if (effects.expire(order, now)) {
                expired++;
            }
        }
        return expired;
    }

    private static void requireBatchSize(int batchSize) {
        if (batchSize < 1 || batchSize > 500) {
            throw new IllegalArgumentException("Expiry batch size must be between 1 and 500");
        }
    }
}
