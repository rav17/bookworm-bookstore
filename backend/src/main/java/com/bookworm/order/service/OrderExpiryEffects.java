package com.bookworm.order.service;

import com.bookworm.cart.order.CartOrderCheckoutService;
import com.bookworm.catalog.order.CatalogOrderStockService;
import com.bookworm.catalog.order.CatalogOrderStockService.Reservation;
import com.bookworm.order.model.Order;
import com.bookworm.shipping.api.FulfillmentService;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
class OrderExpiryEffects {

    private final CatalogOrderStockService catalog;
    private final CartOrderCheckoutService cart;
    private final FulfillmentService fulfillment;

    OrderExpiryEffects(
            CatalogOrderStockService catalog, CartOrderCheckoutService cart, FulfillmentService fulfillment) {
        this.catalog = catalog;
        this.cart = cart;
        this.fulfillment = fulfillment;
    }

    boolean expire(Order order, Instant expiredAt) {
        if (!order.expire(expiredAt)) {
            return false;
        }
        fulfillment.cancelPendingPayment(order.id());
        catalog.release(order.lines().stream()
                .map(line -> new Reservation(line.bookId(), line.quantity()))
                .toList());
        cart.restoreExpiredOrder(order.memberId(), order.couponId(), order.id(), order.pointsUsed());
        return true;
    }
}
