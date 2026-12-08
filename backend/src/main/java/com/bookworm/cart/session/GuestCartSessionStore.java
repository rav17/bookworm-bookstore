package com.bookworm.cart.session;

import jakarta.servlet.http.HttpSession;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class GuestCartSessionStore {

    private static final String ATTRIBUTE_NAME = GuestBasket.class.getName();

    public Optional<GuestBasket> get(HttpSession session) {
        synchronized (session) {
            Object value = session.getAttribute(ATTRIBUTE_NAME);
            if (value == null) {
                return Optional.empty();
            }
            if (!(value instanceof GuestBasket basket)) {
                throw new IllegalStateException("Guest basket session state has an unexpected type");
            }
            return Optional.of(basket);
        }
    }

    public GuestBasket setQuantity(HttpSession session, UUID bookFormatId, long quantity) {
        synchronized (session) {
            GuestBasket current = get(session).orElseGet(() -> new GuestBasket(UUID.randomUUID(), Map.of()));
            GuestBasket updated = current.withQuantity(bookFormatId, quantity);
            session.setAttribute(ATTRIBUTE_NAME, updated);
            return updated;
        }
    }

    public Optional<GuestBasket> remove(HttpSession session, UUID bookFormatId) {
        synchronized (session) {
            Optional<GuestBasket> current = get(session);
            if (current.isEmpty()) {
                return Optional.empty();
            }
            GuestBasket updated = current.orElseThrow().without(bookFormatId);
            if (updated.quantities().isEmpty()) {
                session.removeAttribute(ATTRIBUTE_NAME);
                return Optional.empty();
            }
            session.setAttribute(ATTRIBUTE_NAME, updated);
            return Optional.of(updated);
        }
    }

    public void save(HttpSession session, GuestBasket basket) {
        synchronized (session) {
            session.setAttribute(ATTRIBUTE_NAME, basket);
        }
    }

    public void clear(HttpSession session, UUID expectedBasketId) {
        synchronized (session) {
            Optional<GuestBasket> current = get(session);
            if (current.isPresent() && current.orElseThrow().id().equals(expectedBasketId)) {
                session.removeAttribute(ATTRIBUTE_NAME);
            }
        }
    }
}
