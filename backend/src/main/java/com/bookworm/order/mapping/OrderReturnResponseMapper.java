package com.bookworm.order.mapping;

import com.bookworm.contract.model.OrderReturn;
import com.bookworm.contract.model.OrderReturnLinesInner;
import com.bookworm.order.model.ReturnRequest;
import com.bookworm.order.model.ReturnRequestStatus;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OrderReturnResponseMapper {

    public OrderReturn toContract(ReturnRequest request) {
        List<OrderReturnLinesInner> lines = request.lines().stream()
                .map(line -> new OrderReturnLinesInner(
                                line.bookFormatId(), Math.toIntExact(line.requestedQuantity()))
                        .acceptedQuantity(line.acceptedQuantity() == null
                                ? null
                                : Math.toIntExact(line.acceptedQuantity())))
                .toList();
        OrderReturn response = new OrderReturn(
                request.id(),
                request.orderId(),
                OrderReturn.ReasonEnum.valueOf(request.reason()),
                OrderReturn.StatusEnum.valueOf(request.status().name()),
                OffsetDateTime.ofInstant(request.requestedAt(), ZoneOffset.UTC),
                lines,
                request.returnShipmentInstructions(),
                OrderReturn.RefundStatusEnum.valueOf(request.refundStatus().name()));
        response.returnShipmentStatus(shipmentStatus(request.status()));
        response.cashRefundAmount(request.cashRefundAmount());
        response.pointsRecredited(request.pointsRecredited());
        return response;
    }

    private static OrderReturn.ReturnShipmentStatusEnum shipmentStatus(ReturnRequestStatus status) {
        return switch (status) {
            case REQUESTED -> OrderReturn.ReturnShipmentStatusEnum.INSTRUCTIONS_ISSUED;
            case IN_TRANSIT -> OrderReturn.ReturnShipmentStatusEnum.IN_TRANSIT;
            case RECEIVED -> OrderReturn.ReturnShipmentStatusEnum.RECEIVED;
            case ACCEPTED, REJECTED, REFUND_PENDING, REFUNDED -> OrderReturn.ReturnShipmentStatusEnum.CLOSED;
        };
    }
}
