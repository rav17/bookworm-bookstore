package com.bookworm.order.persistence;

import com.bookworm.order.model.ReturnLine;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReturnLineRepository extends JpaRepository<ReturnLine, UUID> {

    @Query(
            value = """
                    SELECT COALESCE(SUM(line.requested_quantity), 0)
                    FROM order_return_line line
                    JOIN order_return_request request ON request.id = line.return_request_id
                    WHERE line.order_line_id = :orderLineId
                      AND request.status <> 'REJECTED'
                    """,
            nativeQuery = true)
    long requestedQuantityForActiveReturns(@Param("orderLineId") UUID orderLineId);

    @Query(
            value = """
                    SELECT COALESCE(SUM(line.requested_quantity * order_line.unit_price), 0)
                    FROM order_return_line line
                    JOIN order_return_request request ON request.id = line.return_request_id
                    JOIN order_line ON order_line.id = line.order_line_id
                    WHERE request.order_id = :orderId AND request.status IN ('ACCEPTED', 'REFUND_PENDING', 'REFUNDED')
                    """,
            nativeQuery = true)
    java.math.BigDecimal previouslyReturnedSubtotal(@Param("orderId") UUID orderId);

    @Query(
            value = """
                    SELECT COALESCE(SUM(line.allocated_cash_refund), 0)
                    FROM order_return_line line
                    JOIN order_return_request request ON request.id = line.return_request_id
                    WHERE request.order_id = :orderId AND request.status IN ('ACCEPTED', 'REFUND_PENDING', 'REFUNDED')
                    """,
            nativeQuery = true)
    java.math.BigDecimal previouslyAllocatedCash(@Param("orderId") UUID orderId);

    @Query(
            value = """
                    SELECT COALESCE(SUM(line.allocated_points), 0)
                    FROM order_return_line line
                    JOIN order_return_request request ON request.id = line.return_request_id
                    WHERE request.order_id = :orderId AND request.status IN ('ACCEPTED', 'REFUND_PENDING', 'REFUNDED')
                    """,
            nativeQuery = true)
    long previouslyAllocatedPoints(@Param("orderId") UUID orderId);
}
