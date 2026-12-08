package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "order_return_line")
public class ReturnLine {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_request_id", nullable = false, updatable = false)
    private ReturnRequest request;

    @Column(name = "order_line_id", nullable = false, updatable = false)
    private UUID orderLineId;

    @Column(name = "book_format_id", nullable = false, updatable = false)
    private UUID bookFormatId;

    @Column(name = "requested_quantity", nullable = false, updatable = false)
    private long requestedQuantity;

    @Column(name = "accepted_quantity")
    private Long acceptedQuantity;

    @Column(name = "allocated_cash_refund", precision = 38, scale = 2)
    private BigDecimal allocatedCashRefund;

    @Column(name = "allocated_points")
    private Long allocatedPoints;

    protected ReturnLine() {}

    ReturnLine(ReturnRequest request, ReturnRequest.LineData data) {
        this.id = UUID.randomUUID();
        this.request = Objects.requireNonNull(request);
        this.orderLineId = Objects.requireNonNull(data.orderLineId());
        this.bookFormatId = Objects.requireNonNull(data.bookFormatId());
        if (data.requestedQuantity() < 1) {
            throw new IllegalArgumentException("Return quantities must be positive");
        }
        this.requestedQuantity = data.requestedQuantity();
    }

    public UUID orderLineId() {
        return orderLineId;
    }

    public UUID bookFormatId() {
        return bookFormatId;
    }

    public long requestedQuantity() {
        return requestedQuantity;
    }

    public Long acceptedQuantity() {
        return acceptedQuantity;
    }

    public BigDecimal allocatedCashRefund() {
        return allocatedCashRefund;
    }

    public Long allocatedPoints() {
        return allocatedPoints;
    }

    void acceptRequestedQuantity() {
        acceptedQuantity = requestedQuantity;
    }

    void reject() {
        acceptedQuantity = 0L;
        allocatedCashRefund = BigDecimal.ZERO.setScale(2);
        allocatedPoints = 0L;
    }

    public void allocate(BigDecimal cash, long points) {
        if (acceptedQuantity == null) {
            throw new IllegalStateException("Return line must be accepted before allocation");
        }
        allocatedCashRefund = Objects.requireNonNull(cash);
        allocatedPoints = points;
    }
}
