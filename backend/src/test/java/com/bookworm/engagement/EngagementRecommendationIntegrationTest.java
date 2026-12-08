package com.bookworm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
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
class EngagementRecommendationIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = bookId(1);
    private static final UUID BOOK_TWO = bookId(2);
    private static final UUID BOOK_THREE = bookId(3);
    private static final UUID BOOK_FOUR = bookId(4);
    private static final UUID BOOK_FIVE = bookId(5);
    private static final UUID BOOK_SIX = bookId(6);
    private static final UUID BOOK_SEVEN = bookId(7);
    private static final UUID BOOK_EIGHT = bookId(8);
    private static final UUID PUBLISHER_ONE = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final String PASSWORD = "Recommendation-Integration-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetRecommendationFixtures() {
        jdbc.update("DELETE FROM related_book");
        jdbc.update("UPDATE book SET access_policy = 'PUBLIC'");
    }

    @Test
    @DisplayName("recommendations use only each member's history and apply deterministic ranking and exclusions")
    void recommendationsAreMemberScopedRankedAndFiltered() throws Exception {
        Member first = registerAndSignIn();
        Member second = registerAndSignIn();
        insertOrder(first.id(), BOOK_ONE);
        insertOrder(first.id(), BOOK_TWO);
        insertOrder(second.id(), BOOK_FIVE);

        addRelated(BOOK_ONE, BOOK_TWO, 0);
        addRelated(BOOK_ONE, BOOK_THREE, 1);
        addRelated(BOOK_ONE, BOOK_FOUR, 1);
        addRelated(BOOK_ONE, BOOK_EIGHT, 0);
        addRelated(BOOK_TWO, BOOK_THREE, 2);
        addRelated(BOOK_TWO, BOOK_FOUR, 3);
        addRelated(BOOK_TWO, BOOK_SIX, 5);
        addRelated(BOOK_FIVE, BOOK_SEVEN, 0);
        jdbc.update("UPDATE book SET access_policy = 'ENTITLEMENT_ONLY' WHERE id = ?", BOOK_EIGHT);

        assertThat(recommendationIds(first.session(), null))
                .containsExactly(BOOK_THREE.toString(), BOOK_FOUR.toString(), BOOK_SIX.toString());
        assertThat(recommendationIds(second.session(), null)).containsExactly(BOOK_SEVEN.toString());
    }

    @Test
    @DisplayName("no history or no eligible candidates falls back without changing curated home")
    void fallsBackForEmptyHistoryAndNoMatches() throws Exception {
        Member noHistory = registerAndSignIn();
        Member noMatches = registerAndSignIn();
        insertOrder(noMatches.id(), BOOK_EIGHT);
        addRelated(BOOK_EIGHT, BOOK_THREE, 0);
        jdbc.update("UPDATE book SET access_policy = 'ENTITLEMENT_ONLY' WHERE id = ?", BOOK_THREE);

        String homeBefore = mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<String> expectedFallback = List.of(BOOK_ONE.toString(), BOOK_FIVE.toString());

        assertThat(recommendationIds(noHistory.session(), null)).containsExactlyElementsOf(expectedFallback);
        assertThat(recommendationIds(noMatches.session(), null)).containsExactlyElementsOf(expectedFallback);

        String homeAfter = mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(homeAfter).isEqualTo(homeBefore);
    }

    @Test
    @DisplayName("default and explicit recommendation limits are bounded at 100")
    void appliesDefaultAndMaximumLimits() throws Exception {
        Member member = registerAndSignIn();
        insertOrder(member.id(), BOOK_ONE);
        List<UUID> candidates = createCandidates(101);

        assertThat(recommendationIds(member.session(), null)).hasSize(20);
        assertThat(recommendationIds(member.session(), 1)).containsExactly(candidates.getFirst().toString());
        assertThat(recommendationIds(member.session(), 100)).hasSize(100);
        assertThat(recommendationIds(member.session(), 100))
                .doesNotContain(candidates.get(100).toString());

        mockMvc.perform(get("/api/v1/members/me/recommendations")
                        .session(member.session())
                        .param("limit", "101"))
                .andExpect(status().isBadRequest());
    }

    private List<UUID> createCandidates(int count) {
        List<UUID> candidates = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            UUID id = UUID.nameUUIDFromBytes(("recommendation-candidate-" + index).getBytes(StandardCharsets.UTF_8));
            UUID formatId =
                    UUID.nameUUIDFromBytes(("recommendation-format-" + index).getBytes(StandardCharsets.UTF_8));
            jdbc.update(
                    """
                    INSERT INTO book (
                        id, title, description, language_code, publisher_id,
                        display_rating, display_copies_sold, tentative_delivery_date, access_policy
                    )
                    VALUES (?, ?, 'Recommendation candidate fixture', 'en', ?, NULL, NULL, NULL, 'PUBLIC')
                    """,
                    id,
                    "Recommendation Candidate " + index,
                    PUBLISHER_ONE);
            jdbc.update(
                    """
                    INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code)
                    VALUES (?, ?, 'EBOOK', ?, 'INR')
                    """,
                    formatId,
                    id,
                    new BigDecimal("199.00"));
            addRelated(BOOK_ONE, id, index);
            candidates.add(id);
        }
        return List.copyOf(candidates);
    }

    private void addRelated(UUID sourceBookId, UUID candidateBookId, int displayOrder) {
        jdbc.update(
                """
                INSERT INTO related_book (book_id, related_book_id, relation_type, display_order)
                VALUES (?, ?, 'RELATED', ?)
                """,
                sourceBookId,
                candidateBookId,
                displayOrder);
    }

    private List<String> recommendationIds(MockHttpSession session, Integer limit) throws Exception {
        var request = get("/api/v1/members/me/recommendations").session(session);
        if (limit != null) {
            request.param("limit", limit.toString());
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(String.class::cast).toList();
    }

    private Member registerAndSignIn() throws Exception {
        String username = "rec" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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

    private void insertOrder(UUID memberId, UUID bookId) {
        UUID addressId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant placedAt = Instant.now();
        jdbc.update(
                """
                INSERT INTO member_address (
                    id, member_id, recipient_name, contact_phone, address_line_1, locality,
                    region, postal_code, country_code, is_default, created_at, updated_at
                )
                VALUES (?, ?, 'Test Recipient', '+1-555-0100', '1 Test Street', 'Test City',
                        'Test Region', 'B2C 3D4', 'US', FALSE, ?, ?)
                """,
                addressId,
                memberId,
                Timestamp.from(placedAt),
                Timestamp.from(placedAt));
        jdbc.update(
                """
                INSERT INTO customer_order (
                    id, member_id, status, placed_at, expires_at, confirmed_at, subtotal, tax, delivery,
                    coupon_discount, points_value, payable, currency_code, points_used,
                    delivery_address_id, recipient_name, contact_phone, address_line_1,
                    locality, region, postal_code, country_code
                )
                VALUES (?, ?, 'DELIVERED', ?, ?, ?, 199.00, 0, 0, 0, 0, 199.00, 'INR', 0,
                        ?, 'Test Recipient', '+1-555-0100', '1 Test Street',
                        'Test City', 'Test Region', 'B2C 3D4', 'US')
                """,
                orderId,
                memberId,
                Timestamp.from(placedAt),
                Timestamp.from(placedAt.plusSeconds(900)),
                Timestamp.from(placedAt.plusSeconds(1)),
                addressId);
        UUID formatId = jdbc.queryForObject(
                "SELECT id FROM book_format WHERE book_id = ? ORDER BY id LIMIT 1", UUID.class, bookId);
        jdbc.update(
                """
                INSERT INTO order_line (
                    id, order_id, book_id, book_format_id, title, format_code, delivery_class,
                    quantity, unit_price, line_total
                )
                VALUES (?, ?, ?, ?, 'Recommendation Test Purchase', 'EBOOK', 'DIGITAL', 1, 199.00, 199.00)
                """,
                UUID.randomUUID(),
                orderId,
                bookId,
                formatId);
    }

    private static UUID bookId(int number) {
        return UUID.fromString("40000000-0000-0000-0000-%012d".formatted(number));
    }

    private record Member(UUID id, MockHttpSession session) {}
}
