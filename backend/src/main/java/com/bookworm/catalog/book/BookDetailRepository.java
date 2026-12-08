package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.access.BookAccessSql;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BookDetailRepository {

    private static final String CORE_QUERY = """
            SELECT b.id, b.title, b.description, b.language_code,
                   p.id AS publisher_id, p.name AS publisher_name,
                   b.display_rating, b.display_copies_sold, b.tentative_delivery_date,
                   COALESCE(bs.available_quantity > 0, FALSE) AS available
            FROM book b
            JOIN publisher p ON p.id = b.publisher_id
            LEFT JOIN book_stock bs ON bs.book_id = b.id
            WHERE b.id = :bookId
              AND
            """ + BookAccessSql.VISIBLE_BOOK_PREDICATE;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public BookDetailRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    public Optional<BookDetailData> findById(UUID bookId, BookAccessService.ReadContext accessContext) {
        var parameters = accessContext.parameters().addValue("bookId", bookId);
        List<BookCoreRow> rows = namedJdbc.query(
                CORE_QUERY,
                parameters,
                (result, rowNumber) -> new BookCoreRow(
                        result.getObject("id", UUID.class),
                        result.getString("title"),
                        result.getString("description"),
                        result.getString("language_code"),
                        result.getObject("publisher_id", UUID.class),
                        result.getString("publisher_name"),
                        result.getBigDecimal("display_rating"),
                        result.getObject("display_copies_sold", Long.class),
                        result.getObject("tentative_delivery_date", java.time.LocalDate.class),
                        result.getBoolean("available")));
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        BookCoreRow core = rows.getFirst();
        List<BookDetailData.AuthorData> authors = jdbc.query(
                """
                SELECT a.name, a.biography
                FROM book_author ba
                JOIN author a ON a.id = ba.author_id
                WHERE ba.book_id = ?
                ORDER BY ba.display_order
                """,
                (result, rowNumber) -> new BookDetailData.AuthorData(
                        result.getString("name"), result.getString("biography")),
                bookId);
        List<BookDetailData.FormatData> formats = jdbc.query(
                """
                SELECT id, format_code, price_amount, currency_code
                FROM book_format
                WHERE book_id = ?
                ORDER BY format_code, currency_code
                """,
                (result, rowNumber) -> new BookDetailData.FormatData(
                        result.getObject("id", UUID.class),
                        result.getString("format_code"),
                        result.getBigDecimal("price_amount"),
                        result.getString("currency_code").stripTrailing()),
                bookId);
        List<String> genres = jdbc.query(
                """
                SELECT g.name
                FROM book_genre bg
                JOIN genre g ON g.id = bg.genre_id
                WHERE bg.book_id = ?
                ORDER BY g.name
                """,
                (result, rowNumber) -> result.getString("name"),
                bookId);

        return Optional.of(new BookDetailData(
                core.id(),
                core.title(),
                core.description(),
                authors,
                formats,
                genres,
                core.language(),
                core.publisherId(),
                core.publisherName(),
                core.rating(),
                core.copiesSold(),
                core.tentativeDeliveryDate(),
                core.available()));
    }

    private record BookCoreRow(
            UUID id,
            String title,
            String description,
            String language,
            UUID publisherId,
            String publisherName,
            java.math.BigDecimal rating,
            Long copiesSold,
            java.time.LocalDate tentativeDeliveryDate,
            boolean available) {}
}
