package com.bookworm.order.service;

import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderStatus;
import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.order.payment.OrderPaymentConfirmationService.ConfirmationOutcome;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.FulfillmentService;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderPaymentConfirmationTransactionService implements OrderPaymentConfirmationService {

    private final OrderRepository orders;
    private final OrderExpiryEffects expiryEffects;
    private final FulfillmentService fulfillment;
    private final Clock clock;

    public OrderPaymentConfirmationTransactionService(
            OrderRepository orders, OrderExpiryEffects expiryEffects, FulfillmentService fulfillment, Clock clock) {
        this.orders = orders;
        this.expiryEffects = expiryEffects;
        this.fulfillment = fulfillment;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ConfirmationOutcome confirm(UUID orderId) {
        Order order = orders.findForUpdateById(orderId).orElseThrow(ResourceNotFoundException::new);
        if (order.status() == OrderStatus.CONFIRMED) {
            return ConfirmationOutcome.ALREADY_CONFIRMED;
        }
        if (order.status() == OrderStatus.EXPIRED) {
            return ConfirmationOutcome.EXPIRED;
        }

        Instant now = clock.instant();
        if (now.isBefore(order.placedAt())) {
            return ConfirmationOutcome.INVALID_TRANSITION;
        }
        if (order.confirm(now)) {
            fulfillment.activateOnPayment(order.id());
            return ConfirmationOutcome.CONFIRMED;
        }
        if (expiryEffects.expire(order, now)) {
            return ConfirmationOutcome.EXPIRED;
        }
        throw new IllegalStateException("A pending order could not be confirmed or expired");
    }
}
