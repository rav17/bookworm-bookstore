package com.bookworm.order.service;

import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderStatus;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContext.Item;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderPaymentContextTransactionService implements OrderPaymentContextService {

    private final OrderRepository orders;
    private final OrderExpiryEffects expiryEffects;
    private final Clock clock;

    public OrderPaymentContextTransactionService(
            OrderRepository orders, OrderExpiryEffects expiryEffects, Clock clock) {
        this.orders = orders;
        this.expiryEffects = expiryEffects;
        this.clock = clock;
    }

    @Override
    @Transactional
    public OrderPaymentContext getForPayment(UUID memberId, UUID orderId) {
        Order order = orders.findForUpdateByIdAndMemberId(orderId, memberId)
                .orElseThrow(ResourceNotFoundException::new);
        Instant now = clock.instant();
        if (order.status() == OrderStatus.PENDING_PAYMENT && !now.isBefore(order.expiresAt())) {
            expiryEffects.expire(order, now);
        }

        return new OrderPaymentContext(
                order.id(),
                order.memberId(),
                OrderPaymentContext.Status.valueOf(order.status().name()),
                order.subtotal(),
                order.tax(),
                order.delivery(),
                order.couponDiscount(),
                order.pointsValue(),
                order.payable(),
                order.currencyCode(),
                order.placedAt(),
                order.confirmedAt(),
                order.expiresAt(),
                order.lines().stream()
                        .map(line -> new Item(
                                line.bookFormatId(),
                                line.title(),
                                line.formatCode(),
                                line.deliveryClass(),
                                line.quantity(),
                                line.unitPrice(),
                                line.lineTotal()))
                        .toList(),
                order.statusHistory().stream()
                        .map(status -> new OrderPaymentContext.StatusChange(status.status(), status.changedAt()))
                        .toList());
    }
}
