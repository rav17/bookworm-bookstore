package com.bookworm.order.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "order_return_request")
public class ReturnRequest {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "idempotency_key", nullable = false, length = 36, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(nullable = false, length = 32, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReturnRequestStatus status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "return_shipment_instructions", nullable = false, length = 2000, updatable = false)
    private String returnShipmentInstructions;

    @Column(name = "cash_refund_amount", precision = 38, scale = 2)
    private BigDecimal cashRefundAmount;

    @Column(name = "points_recredited")
    private Long pointsRecredited;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false, length = 32)
    private OrderRefundStatus refundStatus;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("bookFormatId ASC")
    private List<ReturnLine> lines = new ArrayList<>();

    protected ReturnRequest() {}

    public ReturnRequest(
            UUID orderId,
            UUID memberId,
            String idempotencyKey,
            String requestFingerprint,
            String reason,
            Instant requestedAt,
            String instructions,
            List<LineData> lines) {
        this.id = UUID.randomUUID();
        this.orderId = Objects.requireNonNull(orderId);
        this.memberId = Objects.requireNonNull(memberId);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.requestFingerprint = Objects.requireNonNull(requestFingerprint);
        this.reason = Objects.requireNonNull(reason);
        this.status = ReturnRequestStatus.REQUESTED;
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.returnShipmentInstructions = Objects.requireNonNull(instructions);
        this.refundStatus = OrderRefundStatus.NOT_STARTED;
        lines.forEach(line -> this.lines.add(new ReturnLine(this, line)));
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public UUID memberId() {
        return memberId;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public String reason() {
        return reason;
    }

    public ReturnRequestStatus status() {
        return status;
    }

    public Instant requestedAt() {
        return requestedAt;
    }

    public String returnShipmentInstructions() {
        return returnShipmentInstructions;
    }

    public BigDecimal cashRefundAmount() {
        return cashRefundAmount;
    }

    public Long pointsRecredited() {
        return pointsRecredited;
    }

    public OrderRefundStatus refundStatus() {
        return refundStatus;
    }

    public List<ReturnLine> lines() {
        return List.copyOf(lines);
    }

    public void markInTransit() {
        requireStatus(ReturnRequestStatus.REQUESTED);
        status = ReturnRequestStatus.IN_TRANSIT;
    }

    public void markReceived() {
        if (status != ReturnRequestStatus.REQUESTED && status != ReturnRequestStatus.IN_TRANSIT) {
            throw new IllegalStateException("Return shipment cannot be received from its current state");
        }
        status = ReturnRequestStatus.RECEIVED;
    }

    public void accept(BigDecimal cashRefundAmount, long pointsRecredited) {
        requireStatus(ReturnRequestStatus.RECEIVED);
        this.cashRefundAmount = Objects.requireNonNull(cashRefundAmount);
        this.pointsRecredited = pointsRecredited;
        this.refundStatus = cashRefundAmount.signum() > 0 ? OrderRefundStatus.PENDING : OrderRefundStatus.NOT_REQUIRED;
        this.status = cashRefundAmount.signum() > 0 ? ReturnRequestStatus.REFUND_PENDING : ReturnRequestStatus.ACCEPTED;
        lines.forEach(ReturnLine::acceptRequestedQuantity);
    }

    public void reject() {
        requireStatus(ReturnRequestStatus.RECEIVED);
        status = ReturnRequestStatus.REJECTED;
        lines.forEach(ReturnLine::reject);
    }

    public void recordRefundOutcome(OrderRefundStatus outcome) {
        if (refundStatus == OrderRefundStatus.NOT_REQUIRED) {
            return;
        }
        refundStatus = Objects.requireNonNull(outcome);
        if (outcome == OrderRefundStatus.SUCCEEDED) {
            status = ReturnRequestStatus.REFUNDED;
        }
    }

    private void requireStatus(ReturnRequestStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Return request is not in the required state");
        }
    }

    public record LineData(UUID orderLineId, UUID bookFormatId, long requestedQuantity) {}
}
