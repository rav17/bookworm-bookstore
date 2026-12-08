package com.bookworm.catalog.engagement;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.access.BookAccessSql;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CatalogRecommendationRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogRecommendationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CandidateRank> findCandidateRanks(
            List<UUID> purchasedBookIds, BookAccessService.ReadContext accessContext) {
        if (purchasedBookIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(
                """
                SELECT b.id AS candidate_id,
                       COUNT(DISTINCT rb.book_id) AS matching_purchase_count,
                       MIN(rb.display_order) AS first_display_order
                FROM related_book rb
                JOIN book b ON b.id = rb.related_book_id
                WHERE rb.relation_type = 'RELATED'
                  AND rb.book_id IN (:purchasedBookIds)
                  AND rb.related_book_id NOT IN (:purchasedBookIds)
                  AND
                """ + BookAccessSql.VISIBLE_BOOK_PREDICATE + """
                GROUP BY b.id
                ORDER BY matching_purchase_count DESC, first_display_order ASC, b.id ASC
                """,
                accessContext.parameters().addValue("purchasedBookIds", purchasedBookIds),
                (result, rowNumber) -> new CandidateRank(
                        result.getObject("candidate_id", UUID.class),
                        result.getLong("matching_purchase_count"),
                        result.getInt("first_display_order")));
    }

    public record CandidateRank(UUID bookId, long matchingPurchaseCount, int firstDisplayOrder) {}
}
