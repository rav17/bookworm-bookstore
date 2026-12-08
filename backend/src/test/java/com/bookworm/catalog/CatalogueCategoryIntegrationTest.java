package com.bookworm.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
class CatalogueCategoryIntegrationTest extends DatabaseBackedTest {

    private static final String FICTION_ID = "10000000-0000-0000-0000-000000000001";
    private static final String HORROR_ID = "10000000-0000-0000-0000-000000000005";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("the visitor and member receive the same 20 categories in curated order")
    void listsAllCategoriesInDisplayOrderForVisitorsAndMembers() throws Exception {
        MvcResult visitor = mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult member = mockMvc.perform(get("/api/v1/categories").with(user("catalogue-member")))
                .andExpect(status().isOk())
                .andReturn();

        List<?> names = JsonPath.read(visitor.getResponse().getContentAsString(), "$[*].name");
        assertThat(names.stream().map(String.class::cast).toList())
                .containsExactly(
                        "Fiction",
                        "Mystery & Thriller",
                        "Romance",
                        "Science Fiction & Fantasy",
                        "Horror",
                        "Historical Fiction",
                        "Contemporary Fiction",
                        "Literary Fiction",
                        "Poetry",
                        "Drama & Plays",
                        "Children’s Books",
                        "Young Adult",
                        "Comics & Graphic Novels",
                        "Biography & Memoir",
                        "History",
                        "Business & Economics",
                        "Self-Help & Personal Development",
                        "Science & Technology",
                        "Education & Reference",
                        "Religion & Spirituality");
        assertThat(member.getResponse().getContentAsString())
                .isEqualTo(visitor.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("category filtering returns only books linked to the requested category")
    void filtersBooksByCategoryForVisitorsAndMembers() throws Exception {
        String path = "/api/v1/books?categoryId=" + FICTION_ID;
        MvcResult visitor = mockMvc.perform(get(path)).andExpect(status().isOk()).andReturn();
        MvcResult member = mockMvc.perform(get(path).with(user("catalogue-member")))
                .andExpect(status().isOk())
                .andReturn();

        List<String> returnedIds = JsonPath.read(visitor.getResponse().getContentAsString(), "$.items[*].id");
        Set<String> linkedIds = Set.copyOf(jdbc.queryForList(
                "SELECT book_id::text FROM book_category WHERE category_id = ? ORDER BY book_id",
                String.class,
                UUID.fromString(FICTION_ID)));
        assertThat(returnedIds).hasSize(5).doesNotHaveDuplicates();
        assertThat(Set.copyOf(returnedIds)).isEqualTo(linkedIds);
        assertThat(member.getResponse().getContentAsString())
                .isEqualTo(visitor.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("a category with no books returns an explicit empty page")
    void emptyCategoryReturnsNoBooks() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/books").queryParam("categoryId", HORROR_ID))
                .andExpect(status().isOk())
                .andReturn();

        assertThat((List<?>) JsonPath.read(result.getResponse().getContentAsString(), "$.items")).isEmpty();
        assertThat((Integer) JsonPath.read(result.getResponse().getContentAsString(), "$.totalItems"))
                .isZero();
        assertThat((Integer) JsonPath.read(result.getResponse().getContentAsString(), "$.totalPages"))
                .isZero();
    }
}
