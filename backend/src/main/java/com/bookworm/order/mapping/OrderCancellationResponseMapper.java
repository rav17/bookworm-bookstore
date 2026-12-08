package com.bookworm.order.mapping;

import com.bookworm.contract.model.OrderCancellation;
import com.bookworm.order.model.CancellationRequest;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

@Component
public class OrderCancellationResponseMapper {

    public OrderCancellation toContract(CancellationRequest cancellation) {
        return new OrderCancellation(
                cancellation.orderId(),
                OrderCancellation.StatusEnum.CANCELLED,
                cancellation.acceptedAt().atOffset(ZoneOffset.UTC),
                OrderCancellation.RefundStatusEnum.valueOf(cancellation.refundStatus().name()),
                cancellation.refundAmount(),
                OrderCancellation.CurrencyCodeEnum.valueOf(cancellation.currencyCode()));
    }
}
