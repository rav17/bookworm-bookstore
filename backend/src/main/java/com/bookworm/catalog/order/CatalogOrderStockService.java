package com.bookworm.catalog.order;

import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@NamedInterface("order-stock")
public class CatalogOrderStockService {

    private static final long MAX_STOCK = Integer.MAX_VALUE;

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogOrderStockService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Offer> findCurrentOffers(Collection<UUID> formatIds) {
        if (formatIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(
                """
                SELECT b.id AS book_id,
                       b.title,
                       bf.id AS format_id,
                       bf.format_code,
                       bf.price_amount,
                       bf.currency_code,
                       bf.delivery_class,
                       COALESCE(bs.available_quantity, 0) AS available_quantity
                FROM book_format bf
                JOIN book b ON b.id = bf.book_id
                LEFT JOIN book_stock bs ON bs.book_id = b.id
                WHERE bf.id IN (:formatIds)
                ORDER BY b.id, bf.id
                """,
                Map.of("formatIds", List.copyOf(formatIds)),
                (result, row) -> new Offer(
                        result.getObject("book_id", UUID.class),
                        result.getString("title"),
                        result.getObject("format_id", UUID.class),
                        result.getString("format_code"),
                        result.getBigDecimal("price_amount"),
                        result.getString("currency_code").trim(),
                        "PHYSICAL".equals(result.getString("delivery_class")),
                        result.getInt("available_quantity")));
    }

    @Transactional
    public void reserve(Collection<Reservation> reservations) {
        for (Map.Entry<UUID, Long> entry : quantitiesByBook(reservations).entrySet()) {
            int changed = jdbc.update(
                    """
                    UPDATE book_stock
                    SET available_quantity = available_quantity - :quantity
                    WHERE book_id = :bookId AND available_quantity >= :quantity
                    """,
                    Map.of("bookId", entry.getKey(), "quantity", entry.getValue()));
            if (changed != 1) {
                throw new ResourceConflictException();
            }
        }
    }

    @Transactional
    public void release(Collection<Reservation> reservations) {
        for (Map.Entry<UUID, Long> entry : quantitiesByBook(reservations).entrySet()) {
            int changed = jdbc.update(
                    """
                    UPDATE book_stock
                    SET available_quantity = available_quantity + :quantity
                    WHERE book_id = :bookId
                      AND available_quantity <= :maxStock - :quantity
                    """,
                    Map.of("bookId", entry.getKey(), "quantity", entry.getValue(), "maxStock", MAX_STOCK));
            if (changed != 1) {
                throw new IllegalStateException("Could not restore a persisted order reservation");
            }
        }
    }

    private static Map<UUID, Long> quantitiesByBook(Collection<Reservation> reservations) {
        Map<UUID, Long> quantities = new TreeMap<>();
        for (Reservation reservation : reservations) {
            if (reservation.bookId() == null || reservation.quantity() <= 0) {
                throw new RequestValidationException();
            }
            long total;
            try {
                total = Math.addExact(
                        quantities.getOrDefault(reservation.bookId(), 0L), reservation.quantity());
            } catch (ArithmeticException overflow) {
                throw new RequestValidationException();
            }
            if (total > MAX_STOCK) {
                throw new RequestValidationException();
            }
            quantities.put(reservation.bookId(), total);
        }
        return quantities;
    }

    public record Offer(
            UUID bookId,
            String title,
            UUID bookFormatId,
            String formatCode,
            BigDecimal unitPrice,
            String currency,
            boolean physical,
            int availableQuantity) {}

    public record Reservation(UUID bookId, long quantity) {}
}
