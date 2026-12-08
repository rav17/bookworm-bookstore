package com.bookworm.order.web;

import com.bookworm.contract.api.CancellationsApi;
import com.bookworm.contract.model.OrderCancellation;
import com.bookworm.order.service.OrderCancellationService;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderCancellationController implements CancellationsApi {

    private final OrderCancellationService cancellations;

    public OrderCancellationController(OrderCancellationService cancellations) {
        this.cancellations = cancellations;
    }

    @Override
    public ResponseEntity<OrderCancellation> cancelOrder(String idempotencyKey, UUID orderId) {
        return ResponseEntity.ok(cancellations.cancel(idempotencyKey, orderId));
    }

    @Override
    public ResponseEntity<OrderCancellation> getOrderCancellation(UUID orderId) {
        return ResponseEntity.ok(cancellations.get(orderId));
    }
}
