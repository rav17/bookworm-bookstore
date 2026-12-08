package com.bookworm.catalog;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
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
class CatalogueSearchIntegrationTest extends DatabaseBackedTest {

    private static final String BOOK_1 = "40000000-0000-0000-0000-000000000001";
    private static final String BOOK_2 = "40000000-0000-0000-0000-000000000002";
    private static final String BOOK_3 = "40000000-0000-0000-0000-000000000003";
    private static final String BOOK_4 = "40000000-0000-0000-0000-000000000004";
    private static final String BOOK_5 = "40000000-0000-0000-0000-000000000005";
    private static final String BOOK_6 = "40000000-0000-0000-0000-000000000006";
    private static final String BOOK_7 = "40000000-0000-0000-0000-000000000007";
    private static final String BOOK_8 = "40000000-0000-0000-0000-000000000008";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("case-insensitive search matches title, author, and publisher and combines language")
    void searchesAcrossCatalogueTextAndLanguage() throws Exception {
        assertThat(bookIds(search("q", "ARCHIVE"))).containsExactly(BOOK_1);
        assertThat(bookIds(search("q", "mIrA sEn"))).containsExactlyInAnyOrder(BOOK_1, BOOK_7);
        assertThat(bookIds(search("q", "CEDAR HOUSE PRESS")))
                .containsExactlyInAnyOrder(BOOK_1, BOOK_3, BOOK_7);
        assertThat(bookIds(search("language", "en"))).hasSize(8);
        assertThat(bookIds(search("language", "xx"))).isEmpty();
    }

    @Test
    @DisplayName("price bounds are inclusive and format and price predicates match the same format row")
    void filtersByInclusivePriceBoundsAndSameFormatRow() throws Exception {
        MvcResult exactPrice = search("minPrice", "199", "maxPrice", "199");
        assertThat(bookIds(exactPrice)).containsExactlyInAnyOrder(BOOK_1, BOOK_2, BOOK_7);

        assertThat(bookIds(search("format", "EBOOK", "minPrice", "400"))).isEmpty();
        assertThat(bookIds(search("format", "PAPERBACK", "minPrice", "400")))
                .containsExactlyInAnyOrder(BOOK_1, BOOK_7);
    }

    @Test
    @DisplayName("LIKE wildcards are literal and price sort directions use stable UUID tiebreakers")
    void escapesWildcardsAndSortsDeterministically() throws Exception {
        assertThat(bookIds(search("q", "%"))).isEmpty();
        assertThat(bookIds(search("q", "_"))).isEmpty();

        assertThat(bookIds(search("sort", "price,asc")))
                .containsExactly(BOOK_4, BOOK_1, BOOK_2, BOOK_7, BOOK_3, BOOK_5, BOOK_8, BOOK_6);
        assertThat(bookIds(search("sort", "price,desc")))
                .containsExactly(BOOK_6, BOOK_3, BOOK_5, BOOK_8, BOOK_1, BOOK_2, BOOK_7, BOOK_4);
    }

    @Test
    @DisplayName("zero-based pages are stable, bounded, and contain no duplicate books")
    void paginatesWithoutDuplicatesOrOmissions() throws Exception {
        List<String> first = bookIds(search("page", "0", "size", "3"));
        List<String> second = bookIds(search("page", "1", "size", "3"));
        List<String> third = bookIds(search("page", "2", "size", "3"));

        assertThat(first).hasSize(3);
        assertThat(second).hasSize(3);
        assertThat(third).hasSize(2);
        assertThat(first).doesNotContainAnyElementsOf(second);
        assertThat(first).doesNotContainAnyElementsOf(third);
        assertThat(second).doesNotContainAnyElementsOf(third);
        assertThat(Set.copyOf(first)).containsExactlyInAnyOrder(BOOK_8, BOOK_6, BOOK_7);
        assertThat(Set.copyOf(first).size() + second.size() + third.size()).isEqualTo(8);
        mockMvc.perform(get("/api/v1/books").queryParam("page", "2").queryParam("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("empty searches return an empty page and invalid criteria use the shared 400 problem")
    void returnsEmptyPagesAndRejectsInvalidCriteria() throws Exception {
        mockMvc.perform(get("/api/v1/books").queryParam("q", "no matching title"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        mockMvc.perform(get("/api/v1/books").queryParam("q", "x".repeat(101)))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("page", "-1"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("size", "0"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("size", "101"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("sort", "title,desc"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("minPrice", "-1"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mockMvc.perform(get("/api/v1/books").queryParam("minPrice", "500").queryParam("maxPrice", "100"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
    }

    private MvcResult search(String... queryParameters) throws Exception {
        var request = get("/api/v1/books");
        for (int index = 0; index < queryParameters.length; index += 2) {
            request.queryParam(queryParameters[index], queryParameters[index + 1]);
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn();
    }

    private static List<String> bookIds(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(String.class::cast).toList();
    }
}
