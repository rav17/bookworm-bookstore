package com.bookworm.order.service;

import com.bookworm.order.model.Order;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.FulfillmentService;
import com.bookworm.shipping.api.ShipmentProgressData;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderShipmentProgressTransactionService {

    private final OrderRepository orders;
    private final FulfillmentService fulfillment;
    private final Clock clock;

    public OrderShipmentProgressTransactionService(
            OrderRepository orders, FulfillmentService fulfillment, Clock clock) {
        this.orders = orders;
        this.fulfillment = fulfillment;
        this.clock = clock;
    }

    @Transactional
    public ShipmentProgressData record(
            UUID orderId, UUID operatorId, String idempotencyKey, String status, String reference) {
        Order order = orders.findForUpdateById(orderId).orElseThrow(ResourceNotFoundException::new);
        ShipmentProgressData progress =
                fulfillment.recordProgress(orderId, operatorId, idempotencyKey, status, reference);
        if (progress.newlyRecorded()) {
            boolean changed = switch (progress.status()) {
                case "SHIPPED" -> order.ship(progress.occurredAt());
                case "DELIVERED" -> order.deliver(progress.occurredAt());
                default -> false;
            };
            if (!changed) {
                throw new ResourceConflictException();
            }
        }
        return progress;
    }
}
