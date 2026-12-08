package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessSql;
import com.bookworm.catalog.access.BookAccessService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BookSearchRepository {

    private static final String PAGE_SELECT = """
            SELECT b.id, b.title, p.name AS publisher_name,
                   MIN(bf.price_amount) AS starting_price,
                   COALESCE(bs.available_quantity > 0, FALSE) AS available
            FROM book b
            JOIN publisher p ON p.id = b.publisher_id
            JOIN book_format bf ON bf.book_id = b.id
            LEFT JOIN book_stock bs ON bs.book_id = b.id
            """;

    private static final String PAGE_GROUP_BY = """
             GROUP BY b.id, b.title, p.name, bs.available_quantity
            """;

    private static final String COUNT_SELECT = """
            SELECT count(*)
            FROM book b
            JOIN publisher p ON p.id = b.publisher_id
            """;

    private static final String AUTHORS_QUERY = """
            SELECT ba.book_id, a.name
            FROM book_author ba
            JOIN author a ON a.id = ba.author_id
            WHERE ba.book_id IN (:bookIds)
            ORDER BY ba.book_id, ba.display_order
            """;

    private static final String SUMMARY_BY_IDS_QUERY = """
            SELECT b.id, b.title, p.name AS publisher_name,
                   MIN(bf.price_amount) AS starting_price,
                   COALESCE(bs.available_quantity > 0, FALSE) AS available
            FROM book b
            JOIN publisher p ON p.id = b.publisher_id
            JOIN book_format bf ON bf.book_id = b.id
            LEFT JOIN book_stock bs ON bs.book_id = b.id
            WHERE b.id IN (:bookIds)
              AND
            """ + BookAccessSql.VISIBLE_BOOK_PREDICATE + """
            GROUP BY b.id, b.title, p.name, bs.available_quantity
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public BookSearchRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Page<BookSearchData> findPage(
            BookSearchCriteria criteria, Pageable pageable, BookAccessService.ReadContext accessContext) {
        MapSqlParameterSource parameters = accessContext.parameters()
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        String predicates = predicates(criteria, parameters);
        String orderBy = orderBy(criteria.sort());

        List<BookSearchRow> rows = jdbc.query(
                PAGE_SELECT + predicates + PAGE_GROUP_BY + orderBy + " LIMIT :limit OFFSET :offset",
                parameters,
                (result, rowNumber) ->
                new BookSearchRow(
                        result.getObject("id", UUID.class),
                        result.getString("title"),
                        result.getString("publisher_name"),
                        result.getBigDecimal("starting_price"),
                        result.getBoolean("available")));
        long total = jdbc.queryForObject(COUNT_SELECT + predicates, parameters, Long.class);

        return new PageImpl<>(toData(rows), pageable, total);
    }

    public List<BookSearchData> findSummaries(
            List<UUID> bookIds, BookAccessService.ReadContext accessContext) {
        if (bookIds.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource parameters = accessContext.parameters().addValue("bookIds", bookIds);
        List<BookSearchRow> rows = jdbc.query(
                SUMMARY_BY_IDS_QUERY,
                parameters,
                (result, rowNumber) ->
                        new BookSearchRow(
                                result.getObject("id", UUID.class),
                                result.getString("title"),
                                result.getString("publisher_name"),
                                result.getBigDecimal("starting_price"),
                                result.getBoolean("available")));
        return toData(rows);
    }

    private List<BookSearchData> toData(List<BookSearchRow> rows) {
        Map<UUID, List<String>> authorsByBook = loadAuthors(rows);
        return rows.stream()
                .map(row -> new BookSearchData(
                        row.id(),
                        row.title(),
                        authorsByBook.getOrDefault(row.id(), List.of()),
                        row.publisherName(),
                        row.startingPrice(),
                        row.available()))
                .toList();
    }

    private static String predicates(BookSearchCriteria criteria, MapSqlParameterSource parameters) {
        StringBuilder where = new StringBuilder(" WHERE ").append(BookAccessSql.VISIBLE_BOOK_PREDICATE);
        if (criteria.categoryId() != null) {
            where.append("""
                     AND EXISTS (
                         SELECT 1 FROM book_category bc
                         WHERE bc.book_id = b.id AND bc.category_id = :categoryId
                     )
                    """);
            parameters.addValue("categoryId", criteria.categoryId());
        }
        if (criteria.publisherId() != null) {
            where.append(" AND b.publisher_id = :publisherId");
            parameters.addValue("publisherId", criteria.publisherId());
        }
        if (criteria.language() != null) {
            where.append(" AND lower(b.language_code) = :language");
            parameters.addValue("language", criteria.language().toLowerCase(Locale.ROOT));
        }
        if (criteria.query() != null && !criteria.query().isBlank()) {
            where.append("""
                     AND (
                         lower(b.title) LIKE :query ESCAPE '!'
                         OR lower(p.name) LIKE :query ESCAPE '!'
                         OR EXISTS (
                             SELECT 1
                             FROM book_author ba
                             JOIN author a ON a.id = ba.author_id
                             WHERE ba.book_id = b.id
                               AND lower(a.name) LIKE :query ESCAPE '!'
                         )
                     )
                    """);
            String escaped = criteria.query().trim().toLowerCase(Locale.ROOT)
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_");
            parameters.addValue("query", "%" + escaped + "%");
        }
        if (criteria.format() != null || criteria.minPrice() != null || criteria.maxPrice() != null) {
            where.append("""
                     AND EXISTS (
                         SELECT 1
                         FROM book_format filter_format
                         WHERE filter_format.book_id = b.id
                    """);
            if (criteria.format() != null) {
                where.append(" AND lower(filter_format.format_code) = :format");
                parameters.addValue("format", criteria.format().toLowerCase(Locale.ROOT));
            }
            if (criteria.minPrice() != null) {
                where.append(" AND filter_format.price_amount >= :minPrice");
                parameters.addValue("minPrice", criteria.minPrice());
            }
            if (criteria.maxPrice() != null) {
                where.append(" AND filter_format.price_amount <= :maxPrice");
                parameters.addValue("maxPrice", criteria.maxPrice());
            }
            where.append(" )");
        }
        return where.toString();
    }

    private static String orderBy(BookSearchCriteria.Sort sort) {
        return switch (sort) {
            case TITLE_ASC -> " ORDER BY b.title ASC, b.id ASC";
            case PRICE_ASC -> " ORDER BY starting_price ASC, b.id ASC";
            case PRICE_DESC -> " ORDER BY starting_price DESC, b.id ASC";
        };
    }

    private Map<UUID, List<String>> loadAuthors(List<BookSearchRow> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }

        List<UUID> bookIds = rows.stream().map(BookSearchRow::id).toList();
        Map<UUID, List<String>> authorsByBook = new HashMap<>();
        jdbc.query(AUTHORS_QUERY, Map.of("bookIds", bookIds), result -> {
            UUID bookId = result.getObject("book_id", UUID.class);
            authorsByBook.computeIfAbsent(bookId, ignored -> new ArrayList<>()).add(result.getString("name"));
        });
        return authorsByBook;
    }

    private record BookSearchRow(
            UUID id, String title, String publisherName, java.math.BigDecimal startingPrice, boolean available) {}
}
