package com.bookworm.engagement;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
class EngagementWishlistIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = bookId(1);
    private static final UUID BOOK_TWO = bookId(2);
    private static final UUID BOOK_THREE = bookId(3);
    private static final UUID PUBLISHER_ONE = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final String PASSWORD = "Wishlist-Integration-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetWishlistFixtures() {
        jdbc.update("DELETE FROM wishlist_entry");
        jdbc.update("DELETE FROM member_book_access_grant");
        jdbc.update("UPDATE book SET access_policy = 'PUBLIC'");
    }

    @Test
    @DisplayName("wishlist writes are idempotent and isolated, and unavailable entries do not hide other books")
    void wishlistIsMemberScopedAndHandlesUnavailableBooks() throws Exception {
        Member owner = registerAndSignIn();
        Member other = registerAndSignIn();
        Instant now = Instant.now();
        jdbc.update("UPDATE book SET access_policy = 'ENTITLEMENT_ONLY' WHERE id = ?", BOOK_THREE);
        jdbc.update(
                """
                INSERT INTO member_book_access_grant (member_id, book_id, valid_from, expires_at)
                VALUES (?, ?, ?, NULL)
                """,
                owner.id(),
                BOOK_THREE,
                Timestamp.from(now.minusSeconds(60)));
        jdbc.update("UPDATE book_stock SET available_quantity = 0 WHERE book_id = ?", BOOK_TWO);

        addBook(owner.session(), BOOK_ONE);
        addBook(owner.session(), BOOK_ONE);
        addBook(owner.session(), BOOK_TWO);
        addBook(owner.session(), BOOK_THREE);
        jdbc.update("DELETE FROM member_book_access_grant WHERE member_id = ? AND book_id = ?", owner.id(), BOOK_THREE);

        mockMvc.perform(delete("/api/v1/members/me/wishlist/{bookId}", BOOK_ONE)
                        .session(other.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        MvcResult ownerList = mockMvc.perform(
                        get("/api/v1/members/me/wishlist").session(owner.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(3))
                .andReturn();
        assertThat(bookIds(ownerList)).containsExactly(BOOK_ONE.toString(), BOOK_TWO.toString());
        assertThat(JsonPath.<Boolean>read(ownerList.getResponse().getContentAsString(), "$.items[1].available"))
                .isFalse();
        mockMvc.perform(get("/api/v1/members/me/wishlist").session(other.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(delete("/api/v1/members/me/wishlist/{bookId}", BOOK_ONE)
                        .session(owner.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/members/me/wishlist/{bookId}", BOOK_ONE)
                        .session(owner.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        assertThat(wishlistCount(owner.id())).isEqualTo(2);
        mockMvc.perform(addRequest(BOOK_ONE, owner.session(), false))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("wishlist pages default to 20, cap at 100, and keep a stable saved-time/UUID order")
    void wishlistPagingIsBoundedAndStable() throws Exception {
        Member owner = registerAndSignIn();
        List<UUID> books = createBooks(22);
        for (UUID book : books) {
            addBook(owner.session(), book);
        }

        MvcResult defaultPage = mockMvc.perform(get("/api/v1/members/me/wishlist").session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(22))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn();
        assertThat(bookIds(defaultPage)).hasSize(20);

        MvcResult maximumPage = mockMvc.perform(
                        get("/api/v1/members/me/wishlist").session(owner.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andReturn();
        assertThat(bookIds(maximumPage))
                .containsExactlyElementsOf(savedBookIds(owner.id()).stream().map(UUID::toString).toList());

        mockMvc.perform(
                        get("/api/v1/members/me/wishlist").session(owner.session()).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    private List<UUID> createBooks(int count) {
        List<UUID> books = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            UUID id = UUID.nameUUIDFromBytes(("wishlist-book-" + index).getBytes(StandardCharsets.UTF_8));
            UUID formatId = UUID.nameUUIDFromBytes(("wishlist-format-" + index).getBytes(StandardCharsets.UTF_8));
            jdbc.update(
                    """
                    INSERT INTO book (
                        id, title, description, language_code, publisher_id,
                        display_rating, display_copies_sold, tentative_delivery_date, access_policy
                    )
                    VALUES (?, ?, 'Wishlist integration fixture', 'en', ?, NULL, NULL, NULL, 'PUBLIC')
                    """,
                    id,
                    "Wishlist Book " + index,
                    PUBLISHER_ONE);
            jdbc.update(
                    """
                    INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code)
                    VALUES (?, ?, 'EBOOK', 199.00, 'INR')
                    """,
                    formatId,
                    id);
            books.add(id);
        }
        return List.copyOf(books);
    }

    private void addBook(MockHttpSession session, UUID bookId) throws Exception {
        mockMvc.perform(addRequest(bookId, session, true)).andExpect(status().isNoContent());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder addRequest(
            UUID bookId, MockHttpSession session, boolean validCsrf) {
        var request = put("/api/v1/members/me/wishlist/{bookId}", bookId).session(session);
        if (validCsrf) {
            request.with(CsrfCookie.valid());
        }
        return request;
    }

    private List<UUID> savedBookIds(UUID memberId) {
        return jdbc.query(
                "SELECT book_id FROM wishlist_entry WHERE member_id = ? ORDER BY created_at, book_id",
                (result, rowNumber) -> result.getObject("book_id", UUID.class),
                memberId);
    }

    private long wishlistCount(UUID memberId) {
        return jdbc.queryForObject("SELECT count(*) FROM wishlist_entry WHERE member_id = ?", Long.class, memberId);
    }

    private Member registerAndSignIn() throws Exception {
        String username = "wish" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("198.51.100." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        UUID memberId = jdbc.queryForObject(
                "SELECT id FROM member_account WHERE username = ?", UUID.class, username);
        return new Member(memberId, (MockHttpSession) login.getRequest().getSession(false));
    }

    private static List<String> bookIds(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(String.class::cast).toList();
    }

    private static UUID bookId(int number) {
        return UUID.fromString("40000000-0000-0000-0000-%012d".formatted(number));
    }

    private record Member(UUID id, MockHttpSession session) {}
}
