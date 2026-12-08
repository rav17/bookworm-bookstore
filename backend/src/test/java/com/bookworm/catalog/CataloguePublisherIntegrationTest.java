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
class CataloguePublisherIntegrationTest extends DatabaseBackedTest {

    private static final String PUBLISHER_WITH_BOOKS = "20000000-0000-0000-0000-000000000001";
    private static final String PUBLISHER_WITHOUT_BOOKS = "20000000-0000-0000-0000-000000000004";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("publishers are listed in stable order with identical visitor and member content")
    void listsPublishersForVisitorsAndMembers() throws Exception {
        MvcResult visitor = mockMvc.perform(get("/api/v1/publishers"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult member = mockMvc.perform(get("/api/v1/publishers").with(user("catalogue-member")))
                .andExpect(status().isOk())
                .andReturn();

        List<?> names = JsonPath.read(visitor.getResponse().getContentAsString(), "$[*].name");
        assertThat(names.stream().map(String.class::cast).toList())
                .containsExactly("Cedar House Press", "Lantern Leaf Publishing", "Northstar Books", "Quiet River Editions");
        assertThat(member.getResponse().getContentAsString())
                .isEqualTo(visitor.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("publisher filtering returns associated books and an empty page for a publisher with no books")
    void filtersByPublisherIncludingEmptyResults() throws Exception {
        MvcResult matching = mockMvc.perform(get("/api/v1/books").queryParam("publisherId", PUBLISHER_WITH_BOOKS))
                .andExpect(status().isOk())
                .andReturn();
        List<?> ids = JsonPath.read(matching.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(ids.stream().map(String.class::cast).toList())
                .containsExactly(
                        "40000000-0000-0000-0000-000000000007",
                        "40000000-0000-0000-0000-000000000003",
                        "40000000-0000-0000-0000-000000000001");

        mockMvc.perform(get("/api/v1/books").queryParam("publisherId", PUBLISHER_WITHOUT_BOOKS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalItems").value(0));
    }
}
