package com.bookworm.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
class CatalogueHomeIntegrationTest extends DatabaseBackedTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("all configured home sections keep their curated order and visitor/member content is identical")
    void returnsCuratedHomeSections() throws Exception {
        MvcResult visitor = mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult member = mockMvc.perform(get("/api/v1/home").with(user("catalogue-member")))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(JsonPath.<List<String>>read(visitor.getResponse().getContentAsString(), "$.sections[*].key"))
                .containsExactly("RECOMMENDED", "BESTSELLERS", "NEW_LAUNCHES");
        assertThat(JsonPath.<List<String>>read(visitor.getResponse().getContentAsString(), "$.sections[*].title"))
                .containsExactly("Recommended for You", "Bestsellers this Month", "New Launches");
        assertThat(JsonPath.<List<String>>read(visitor.getResponse().getContentAsString(), "$.sections[0].items[*].id"))
                .containsExactly(
                        "40000000-0000-0000-0000-000000000001",
                        "40000000-0000-0000-0000-000000000005");
        assertThat(JsonPath.<List<String>>read(visitor.getResponse().getContentAsString(), "$.sections[1].items[*].id"))
                .containsExactly(
                        "40000000-0000-0000-0000-000000000007",
                        "40000000-0000-0000-0000-000000000001");
        assertThat(member.getResponse().getContentAsString())
                .isEqualTo(visitor.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("empty curated sections are omitted from home")
    void omitsEmptySections() throws Exception {
        jdbc.update("DELETE FROM home_section_book WHERE section_key = 'RECOMMENDED'");

        mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections.length()").value(2))
                .andExpect(jsonPath("$.sections[0].key").value("BESTSELLERS"));
    }
}
