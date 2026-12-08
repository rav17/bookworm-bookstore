package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.access.BookAccessSql;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RelatedBookRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public RelatedBookRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean existsReadableBook(UUID bookId, BookAccessService.ReadContext accessContext) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1 FROM book b
                    WHERE b.id = :bookId AND
                """ + BookAccessSql.VISIBLE_BOOK_PREDICATE + ")",
                accessContext.parameters().addValue("bookId", bookId),
                Boolean.class));
    }

    public List<UUID> findRelatedBookIds(UUID bookId, BookAccessService.ReadContext accessContext) {
        return jdbc.query(
                """
                SELECT rb.related_book_id
                FROM related_book rb
                JOIN book b ON b.id = rb.related_book_id
                WHERE rb.book_id = :bookId
                  AND rb.relation_type = 'RELATED'
                  AND
                """ + BookAccessSql.VISIBLE_BOOK_PREDICATE + """
                ORDER BY rb.display_order
                """,
                accessContext.parameters().addValue("bookId", bookId),
                (result, rowNumber) -> result.getObject("related_book_id", UUID.class));
    }
}
