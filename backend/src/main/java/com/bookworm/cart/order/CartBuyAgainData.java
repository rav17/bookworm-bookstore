package com.bookworm.cart.order;

import java.util.List;
import java.util.UUID;

public record CartBuyAgainData(List<Line> lines) {

    public CartBuyAgainData {
        lines = List.copyOf(lines);
    }

    public record Line(UUID bookFormatId, long quantity) {}
}
