package com.bookworm.cart.session;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record GuestBasket(UUID id, Map<UUID, Long> quantities) implements Serializable {

    public GuestBasket {
        Objects.requireNonNull(id);
        quantities = Map.copyOf(quantities);
        if (quantities.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getValue() == null
                || entry.getValue() <= 0)) {
            throw new IllegalArgumentException("Guest basket quantities must be positive");
        }
    }

    public GuestBasket withQuantity(UUID bookFormatId, long quantity) {
        Map<UUID, Long> updated = new HashMap<>(quantities);
        updated.put(bookFormatId, quantity);
        return new GuestBasket(id, updated);
    }

    public GuestBasket without(UUID bookFormatId) {
        Map<UUID, Long> updated = new HashMap<>(quantities);
        updated.remove(bookFormatId);
        return new GuestBasket(id, updated);
    }
}
