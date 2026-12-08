package com.bookworm.catalog.book;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@NamedInterface("cart-offers")
public class CartOfferReadService {

    private static final String QUERY = """
            SELECT b.id AS book_id,
                   bf.id AS book_format_id,
                   bf.format_code,
                   bf.price_amount,
                   bf.currency_code,
                   bf.delivery_class,
                   COALESCE(bs.available_quantity, 0) AS available_quantity
            FROM book_format bf
            JOIN book b ON b.id = bf.book_id
            LEFT JOIN book_stock bs ON bs.book_id = b.id
            WHERE bf.id IN (:formatIds)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public CartOfferReadService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<CartOfferData> findByFormatIds(Collection<UUID> formatIds) {
        if (formatIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(
                QUERY,
                java.util.Map.of("formatIds", List.copyOf(formatIds)),
                (result, rowNumber) -> new CartOfferData(
                        result.getObject("book_id", UUID.class),
                        result.getObject("book_format_id", UUID.class),
                        result.getString("format_code"),
                        result.getBigDecimal("price_amount"),
                        result.getString("currency_code").trim(),
                        result.getInt("available_quantity"),
                        DeliveryClass.valueOf(result.getString("delivery_class")) == DeliveryClass.PHYSICAL));
    }
}
