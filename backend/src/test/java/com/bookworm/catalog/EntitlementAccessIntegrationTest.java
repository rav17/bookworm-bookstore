package com.bookworm.catalog;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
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
class EntitlementAccessIntegrationTest extends DatabaseBackedTest {

    private static final UUID RESTRICTED_BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID PUBLIC_SOURCE_BOOK = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Entitlement-Access-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BookAccessService bookAccess;

    @BeforeEach
    void makeOneBookEntitlementOnly() {
        jdbc.update("UPDATE book SET access_policy = 'ENTITLEMENT_ONLY' WHERE id = ?", RESTRICTED_BOOK);
    }

    @Test
    @DisplayName("anonymous catalogue reads hide restricted books without disturbing curated results")
    void anonymousSearchDetailRelatedAndHomeFilterRestrictedBooks() throws Exception {
        assertThat(bookAccess.canRead(PUBLIC_SOURCE_BOOK, bookAccess.readContext(null))).isTrue();
        assertThat(bookAccess.canRead(RESTRICTED_BOOK, bookAccess.readContext(null))).isFalse();

        MvcResult search = mockMvc.perform(get("/api/v1/books").param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(bookIds(search)).doesNotContain(RESTRICTED_BOOK.toString());

        mockMvc.perform(get("/api/v1/books/{bookId}", RESTRICTED_BOOK))
                .andExpect(problem(ErrorCode.NOT_FOUND));
        mockMvc.perform(get("/api/v1/books/{bookId}", PUBLIC_SOURCE_BOOK))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/books/{bookId}/related", RESTRICTED_BOOK))
                .andExpect(problem(ErrorCode.NOT_FOUND));

        MvcResult related = mockMvc.perform(get("/api/v1/books/{bookId}/related", PUBLIC_SOURCE_BOOK))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(bookIdsFromArray(related)).doesNotContain(RESTRICTED_BOOK.toString());

        MvcResult home = mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andReturn();
        List<?> homeBookIds = JsonPath.read(home.getResponse().getContentAsString(), "$.sections[*].items[*].id");
        assertThat(homeBookIds.stream().map(String.class::cast).toList())
                .doesNotContain(RESTRICTED_BOOK.toString());
    }

    @Test
    @DisplayName("only the member with an active explicit grant can read an entitlement-only book")
    void activeExpiredAndForeignGrantsAreScopedPerMember() throws Exception {
        Member owner = registerAndSignIn();
        Member other = registerAndSignIn();
        Instant now = Instant.now();
        insertGrant(owner.id(), now.minusSeconds(60), null);
        insertGrant(other.id(), now.minusSeconds(120), now.minusSeconds(60));

        assertThat(bookAccess.canRead(RESTRICTED_BOOK, owner.id())).isTrue();
        assertThat(bookAccess.canRead(RESTRICTED_BOOK, other.id())).isFalse();
        assertThat(bookAccess.canRead(RESTRICTED_BOOK, bookAccess.readContext(null))).isFalse();

        MvcResult ownerSearch = mockMvc.perform(get("/api/v1/books")
                        .session(owner.session())
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(bookIds(ownerSearch)).contains(RESTRICTED_BOOK.toString());

        MvcResult otherSearch = mockMvc.perform(get("/api/v1/books")
                        .session(other.session())
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(bookIds(otherSearch)).doesNotContain(RESTRICTED_BOOK.toString());

        mockMvc.perform(get("/api/v1/books/{bookId}", RESTRICTED_BOOK).session(owner.session()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/books/{bookId}", RESTRICTED_BOOK).session(other.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND));
    }

    private void insertGrant(UUID memberId, Instant validFrom, Instant expiresAt) {
        jdbc.update(
                """
                INSERT INTO member_book_access_grant (member_id, book_id, valid_from, expires_at)
                VALUES (?, ?, ?, ?)
                """,
                memberId,
                RESTRICTED_BOOK,
                Timestamp.from(validFrom),
                expiresAt == null ? null : Timestamp.from(expiresAt));
    }

    private Member registerAndSignIn() throws Exception {
        String username = "access" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        UUID memberId = jdbc.queryForObject(
                "SELECT id FROM member_account WHERE username = ?", UUID.class, username);
        return new Member(memberId, session);
    }

    private static List<String> bookIds(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(String.class::cast).toList();
    }

    private static List<String> bookIdsFromArray(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$[*].id");
        return ids.stream().map(String.class::cast).toList();
    }

    private record Member(UUID id, MockHttpSession session) {}
}
