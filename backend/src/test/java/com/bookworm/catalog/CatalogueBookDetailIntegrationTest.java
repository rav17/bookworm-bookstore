package com.bookworm.catalog;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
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
class CatalogueBookDetailIntegrationTest extends DatabaseBackedTest {

    private static final String BOOK_1 = "40000000-0000-0000-0000-000000000001";
    private static final String BOOK_2 = "40000000-0000-0000-0000-000000000002";
    private static final String BOOK_4 = "40000000-0000-0000-0000-000000000004";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("book detail has required fields, catalogue estimates, and no exact stock quantity")
    void returnsCuratedBookDetails() throws Exception {
        MvcResult visitor = mockMvc.perform(get("/api/v1/books/{bookId}", BOOK_1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("The Lantern Archive"))
                .andExpect(jsonPath("$.description").isNotEmpty())
                .andExpect(jsonPath("$.authors[0].name").value("Mira Sen"))
                .andExpect(jsonPath("$.authors[0].biography").isNotEmpty())
                .andExpect(jsonPath("$.formats.length()").value(2))
                .andExpect(jsonPath("$.formats[0].id").value("60000000-0000-0000-0000-000000000001"))
                .andExpect(jsonPath("$.formats[0].format").value("EBOOK"))
                .andExpect(jsonPath("$.formats[1].id").value("60000000-0000-0000-0000-000000000002"))
                .andExpect(jsonPath("$.formats[1].format").value("PAPERBACK"))
                .andExpect(jsonPath("$.genres.length()").value(1))
                .andExpect(jsonPath("$.language").value("en"))
                .andExpect(jsonPath("$.publisher.name").value("Cedar House Press"))
                .andExpect(jsonPath("$.rating").value(4.6))
                .andExpect(jsonPath("$.copiesSold").value(920))
                .andExpect(jsonPath("$.tentativeDeliveryDate").value("2026-12-10"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.availableQuantity").doesNotExist())
                .andReturn();
        record DetailFormat(String id, String code) {}
        for (DetailFormat format : List.of(
                new DetailFormat("60000000-0000-0000-0000-000000000001", "EBOOK"),
                new DetailFormat("60000000-0000-0000-0000-000000000002", "PAPERBACK"))) {
            mockMvc.perform(put("/api/v1/cart/items/{bookFormatId}", format.id())
                            .session(new MockHttpSession())
                            .with(CsrfCookie.valid())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"quantity\":1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].bookId").value(BOOK_1))
                    .andExpect(jsonPath("$.items[0].bookFormatId").value(format.id()))
                    .andExpect(jsonPath("$.items[0].formatCode").value(format.code()))
                    .andExpect(jsonPath("$.items[0].quantity").value(1));
        }
        MvcResult member = mockMvc.perform(get("/api/v1/books/{bookId}", BOOK_1).with(user("catalogue-member")))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(member.getResponse().getContentAsString())
                .isEqualTo(visitor.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("unconfigured optional details are omitted and zero stock is reported only as unavailable")
    void omitsAbsentOptionalValuesAndHidesStockQuantity() throws Exception {
        mockMvc.perform(get("/api/v1/books/{bookId}", BOOK_2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authors[0].biography").doesNotExist())
                .andExpect(jsonPath("$.rating").doesNotExist())
                .andExpect(jsonPath("$.copiesSold").value(410))
                .andExpect(jsonPath("$.tentativeDeliveryDate").doesNotExist())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.availableQuantity").doesNotExist());
    }

    @Test
    @DisplayName("malformed and unknown identifiers use the shared client-error responses")
    void handlesMalformedAndUnknownIdentifiers() throws Exception {
        mockMvc.perform(get("/api/v1/books/not-a-uuid"))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));
        mockMvc.perform(get("/api/v1/books/{bookId}", "90000000-0000-0000-0000-000000000001"))
                .andExpect(problem(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("related titles preserve curated order, omit the source, and return empty for no relationships")
    void returnsRelatedTitlesInCuratedOrder() throws Exception {
        mockMvc.perform(get("/api/v1/books/{bookId}/related", BOOK_1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains(
                        BOOK_2, "40000000-0000-0000-0000-000000000003")));

        mockMvc.perform(get("/api/v1/books/{bookId}/related", BOOK_4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/v1/books/{bookId}/related", "90000000-0000-0000-0000-000000000001"))
                .andExpect(problem(ErrorCode.NOT_FOUND));
    }
}
