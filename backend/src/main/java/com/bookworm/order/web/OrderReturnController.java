package com.bookworm.order.web;

import com.bookworm.contract.api.ReturnsApi;
import com.bookworm.contract.model.OrderReturn;
import com.bookworm.contract.model.OrderReturnPage;
import com.bookworm.contract.model.ReturnRequestInput;
import com.bookworm.order.service.OrderReturnService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderReturnController implements ReturnsApi {

    private final OrderReturnService returns;

    public OrderReturnController(OrderReturnService returns) {
        this.returns = returns;
    }

    @Override
    public ResponseEntity<OrderReturn> requestOrderReturn(
            String idempotencyKey, UUID orderId, ReturnRequestInput returnRequestInput) {
        OrderReturn created = returns.request(idempotencyKey, orderId, returnRequestInput);
        return ResponseEntity.created(URI.create("/api/v1/orders/" + orderId + "/returns/" + created.getId()))
                .body(created);
    }

    @Override
    public ResponseEntity<OrderReturnPage> listOrderReturns(UUID orderId) {
        return ResponseEntity.ok(returns.list(orderId));
    }
}
