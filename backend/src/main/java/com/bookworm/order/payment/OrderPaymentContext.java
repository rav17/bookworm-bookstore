package com.bookworm.order.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderPaymentContext(
        UUID orderId,
        UUID memberId,
        Status status,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal delivery,
        BigDecimal couponDiscount,
        BigDecimal pointsValue,
        BigDecimal payable,
        String currency,
        Instant placedAt,
        Instant confirmedAt,
        Instant expiresAt,
        List<Item> items,
        List<StatusChange> statusHistory) {

    public OrderPaymentContext {
        items = List.copyOf(items);
        statusHistory = List.copyOf(statusHistory);
    }

    public record Item(
            UUID bookFormatId,
            String title,
            String format,
            String deliveryClass,
            long quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {}

    public record StatusChange(String status, Instant changedAt) {}

    public enum Status {
        PENDING_PAYMENT,
        CONFIRMED,
        EXPIRED
    }
}
