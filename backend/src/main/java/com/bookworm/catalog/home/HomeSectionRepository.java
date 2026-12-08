package com.bookworm.catalog.home;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class HomeSectionRepository {

    private final JdbcTemplate jdbc;

    public HomeSectionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<HomeSectionData> findPopulatedSections() {
        Map<String, SectionBuilder> sections = new LinkedHashMap<>();
        jdbc.query(
                """
                SELECT hs.section_key, hs.title, hsb.book_id
                FROM home_section hs
                JOIN home_section_book hsb ON hsb.section_key = hs.section_key
                ORDER BY hs.display_order, hsb.display_order
                """,
                result -> {
                    String key = result.getString("section_key");
                    SectionBuilder section = sections.get(key);
                    if (section == null) {
                        section = new SectionBuilder(key, result.getString("title"));
                        sections.put(key, section);
                    }
                    section.bookIds().add(result.getObject("book_id", UUID.class));
                });
        return sections.values().stream()
                .map(section -> new HomeSectionData(section.key(), section.title(), List.copyOf(section.bookIds())))
                .toList();
    }

    private record SectionBuilder(String key, String title, List<UUID> bookIds) {

        private SectionBuilder(String key, String title) {
            this(key, title, new ArrayList<>());
        }
    }
}
