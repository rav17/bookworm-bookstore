package com.bookworm.cart.model;

import java.util.List;

public record CartSnapshot(List<CartSelection> items, String couponCode, long pointsSelected, Long availablePoints) {

    public CartSnapshot {
        items = List.copyOf(items);
        if (pointsSelected < 0 || availablePoints != null && availablePoints < 0) {
            throw new IllegalArgumentException("Cart points must not be negative");
        }
    }

    public long itemCount() {
        return items.stream().map(CartSelection::quantity).reduce(0L, Math::addExact);
    }
}
