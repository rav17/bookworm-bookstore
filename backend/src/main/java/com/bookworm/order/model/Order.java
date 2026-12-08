package com.bookworm.order.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "customer_order")
public class Order {

    private static final Duration PAYMENT_WINDOW = Duration.ofMinutes(15);

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrderStatus status;

    @Column(name = "placed_at", nullable = false, updatable = false)
    private Instant placedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "estimated_delivery_date", updatable = false)
    private LocalDate estimatedDeliveryDate;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal tax;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal delivery;

    @Column(name = "coupon_discount", nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal couponDiscount;

    @Column(name = "points_value", nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal pointsValue;

    @Column(nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal payable;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    @Column(name = "coupon_id", updatable = false)
    private UUID couponId;

    @Column(name = "points_used", nullable = false, updatable = false)
    private long pointsUsed;

    @Column(name = "delivery_address_id", updatable = false)
    private UUID deliveryAddressId;

    @Embedded
    private OrderAddressSnapshot addressSnapshot;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<OrderLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("changedAt ASC")
    private List<OrderStatusHistory> statusHistory = new ArrayList<>();

    protected Order() {}

    public static Order pendingPayment(
            UUID memberId,
            Instant placedAt,
            BigDecimal subtotal,
            BigDecimal tax,
            BigDecimal delivery,
            BigDecimal couponDiscount,
            BigDecimal pointsValue,
            BigDecimal payable,
            UUID couponId,
            long pointsUsed,
            UUID deliveryAddressId,
            OrderAddressSnapshot addressSnapshot,
            LocalDate estimatedDeliveryDate,
            List<LineData> lines) {
        Order order = new Order();
        order.id = UUID.randomUUID();
        order.memberId = memberId;
        order.status = OrderStatus.PENDING_PAYMENT;
        order.placedAt = placedAt;
        order.expiresAt = placedAt.plus(PAYMENT_WINDOW);
        order.subtotal = subtotal;
        order.tax = tax;
        order.delivery = delivery;
        order.couponDiscount = couponDiscount;
        order.pointsValue = pointsValue;
        order.payable = payable;
        order.currencyCode = "INR";
        order.couponId = couponId;
        order.pointsUsed = pointsUsed;
        order.deliveryAddressId = deliveryAddressId;
        order.addressSnapshot = addressSnapshot;
        order.estimatedDeliveryDate = estimatedDeliveryDate;
        lines.forEach(line -> order.lines.add(new OrderLine(order, line)));
        order.statusHistory.add(new OrderStatusHistory(order, OrderStatus.PENDING_PAYMENT, placedAt));
        return order;
    }

    public UUID id() {
        return id;
    }

    public UUID memberId() {
        return memberId;
    }

    public OrderStatus status() {
        return status;
    }

    public Instant placedAt() {
        return placedAt;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant confirmedAt() {
        return confirmedAt;
    }

    public LocalDate estimatedDeliveryDate() {
        return estimatedDeliveryDate;
    }

    public BigDecimal subtotal() {
        return subtotal;
    }

    public BigDecimal tax() {
        return tax;
    }

    public BigDecimal delivery() {
        return delivery;
    }

    public BigDecimal couponDiscount() {
        return couponDiscount;
    }

    public BigDecimal pointsValue() {
        return pointsValue;
    }

    public BigDecimal payable() {
        return payable;
    }

    public String currencyCode() {
        return currencyCode;
    }

    public UUID couponId() {
        return couponId;
    }

    public long pointsUsed() {
        return pointsUsed;
    }

    public UUID deliveryAddressId() {
        return deliveryAddressId;
    }

    public OrderAddressSnapshot addressSnapshot() {
        return addressSnapshot;
    }

    public List<OrderLine> lines() {
        return List.copyOf(lines);
    }

    public List<OrderStatusHistory> statusHistory() {
        return List.copyOf(statusHistory);
    }

    public boolean confirm(Instant confirmedAt) {
        Objects.requireNonNull(confirmedAt);
        if (status != OrderStatus.PENDING_PAYMENT
                || confirmedAt.isBefore(placedAt)
                || !confirmedAt.isBefore(expiresAt)) {
            return false;
        }
        status = OrderStatus.CONFIRMED;
        this.confirmedAt = confirmedAt;
        statusHistory.add(new OrderStatusHistory(this, OrderStatus.CONFIRMED, confirmedAt));
        return true;
    }

    public boolean expire(Instant expiredAt) {
        Objects.requireNonNull(expiredAt);
        if (status != OrderStatus.PENDING_PAYMENT || expiredAt.isBefore(expiresAt)) {
            return false;
        }
        status = OrderStatus.EXPIRED;
        statusHistory.add(new OrderStatusHistory(this, OrderStatus.EXPIRED, expiredAt));
        return true;
    }

    public boolean ship(Instant shippedAt) {
        Objects.requireNonNull(shippedAt);
        if (status != OrderStatus.CONFIRMED
                || confirmedAt == null
                || shippedAt.isBefore(confirmedAt)) {
            return false;
        }
        status = OrderStatus.SHIPPED;
        statusHistory.add(new OrderStatusHistory(this, OrderStatus.SHIPPED, shippedAt));
        return true;
    }

    public boolean deliver(Instant deliveredAt) {
        Objects.requireNonNull(deliveredAt);
        Instant shippedAt = latestStatusChangeAt();
        if (status != OrderStatus.SHIPPED || shippedAt == null || deliveredAt.isBefore(shippedAt)) {
            return false;
        }
        status = OrderStatus.DELIVERED;
        statusHistory.add(new OrderStatusHistory(this, OrderStatus.DELIVERED, deliveredAt));
        return true;
    }

    public boolean cancel(Instant cancelledAt) {
        Objects.requireNonNull(cancelledAt);
        if (status != OrderStatus.CONFIRMED
                || confirmedAt == null
                || cancelledAt.isBefore(confirmedAt)) {
            return false;
        }
        status = OrderStatus.CANCELLED;
        statusHistory.add(new OrderStatusHistory(this, OrderStatus.CANCELLED, cancelledAt));
        return true;
    }

    private Instant latestStatusChangeAt() {
        return statusHistory.isEmpty() ? null : statusHistory.get(statusHistory.size() - 1).changedAt();
    }

    public record LineData(
            UUID bookId,
            UUID bookFormatId,
            String title,
            String formatCode,
            String deliveryClass,
            long quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {}
}
