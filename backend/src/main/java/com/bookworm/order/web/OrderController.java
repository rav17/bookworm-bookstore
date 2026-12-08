package com.bookworm.order.web;

import com.bookworm.contract.api.CheckoutApi;
import com.bookworm.contract.api.OrdersApi;
import com.bookworm.contract.model.Cart;
import com.bookworm.contract.model.CheckoutQuote;
import com.bookworm.contract.model.Order;
import com.bookworm.contract.model.OrderPage;
import com.bookworm.contract.model.PlaceOrderRequest;
import com.bookworm.order.mapping.OrderResponseMapper;
import com.bookworm.order.service.OrderBuyAgainService;
import com.bookworm.order.service.OrderPlacementService;
import com.bookworm.order.service.OrderQueryService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController implements CheckoutApi, OrdersApi {

    private final OrderPlacementService placements;
    private final OrderQueryService queries;
    private final OrderBuyAgainService buyAgain;

    public OrderController(
            OrderPlacementService placements, OrderQueryService queries, OrderBuyAgainService buyAgain) {
        this.placements = placements;
        this.queries = queries;
        this.buyAgain = buyAgain;
    }

    @Override
    public ResponseEntity<CheckoutQuote> getCheckoutQuote(UUID addressId) {
        return ResponseEntity.ok(placements.quote(addressId));
    }

    @Override
    public ResponseEntity<OrderPage> listOrders(Integer page, Integer size) {
        return ResponseEntity.ok(queries.list(page, size));
    }

    @Override
    public ResponseEntity<Order> getOrder(UUID orderId) {
        return ResponseEntity.ok(queries.get(orderId));
    }

    @Override
    public ResponseEntity<Order> placeOrder(String idempotencyKey, PlaceOrderRequest placeOrderRequest) {
        Order order = placements.place(idempotencyKey, placeOrderRequest);
        return ResponseEntity.created(URI.create("/api/v1/orders/" + order.getId())).body(order);
    }

    @Override
    public ResponseEntity<Cart> buyAgain(String idempotencyKey, UUID orderId) {
        return ResponseEntity.ok(buyAgain.buyAgain(idempotencyKey, orderId));
    }
}
