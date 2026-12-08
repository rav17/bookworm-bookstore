package com.bookworm.order.engagement;

import com.bookworm.order.persistence.OrderRepository;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderEngagementService implements OrderEngagementApi {

    private final OrderRepository orders;

    public OrderEngagementService(OrderRepository orders) {
        this.orders = orders;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> qualifyingPurchasedBookIds(UUID memberId) {
        return orders.findQualifyingPurchasedBookIds(Objects.requireNonNull(memberId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasQualifyingPurchase(UUID memberId, UUID bookId) {
        return orders.existsQualifyingPurchase(
                Objects.requireNonNull(memberId), Objects.requireNonNull(bookId));
    }
}
