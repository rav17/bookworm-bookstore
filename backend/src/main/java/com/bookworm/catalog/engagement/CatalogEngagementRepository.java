package com.bookworm.catalog.engagement;

import com.bookworm.contract.model.WriterSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CatalogEngagementRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogEngagementRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<WriterSummary> findWriters(List<UUID> writerIds) {
        if (writerIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(
                "SELECT id, name FROM author WHERE id IN (:writerIds)",
                java.util.Map.of("writerIds", writerIds),
                (result, rowNumber) ->
                        new WriterSummary(result.getObject("id", UUID.class), result.getString("name")));
    }
}
