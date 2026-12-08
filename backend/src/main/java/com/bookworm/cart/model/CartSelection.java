package com.bookworm.cart.model;

import java.util.Objects;
import java.util.UUID;

public record CartSelection(UUID bookFormatId, long quantity) {

    public CartSelection {
        Objects.requireNonNull(bookFormatId);
        if (quantity <= 0) {
            throw new IllegalArgumentException("Cart quantity must be positive");
        }
    }
}
