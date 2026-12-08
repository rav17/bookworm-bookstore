package com.bookworm.cart.order;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CartOrderCheckoutData(
        UUID cartId,
        long cartVersion,
        UUID couponId,
        long pointsSelected,
        boolean couponEligible,
        boolean pointsEligible,
        List<Line> items,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal delivery,
        BigDecimal couponDiscount,
        BigDecimal pointsValue,
        BigDecimal payable) {

    public CartOrderCheckoutData {
        items = List.copyOf(items);
    }

    public record Line(
            UUID bookId,
            UUID bookFormatId,
            String formatCode,
            String currency,
            boolean physical,
            int availableQuantity,
            long quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {}
}
