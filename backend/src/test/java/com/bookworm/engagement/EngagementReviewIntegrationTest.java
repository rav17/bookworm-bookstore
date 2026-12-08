package com.bookworm.engagement;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
class EngagementReviewIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = bookId(1);
    private static final UUID BOOK_TWO = bookId(2);
    private static final UUID BOOK_THREE = bookId(3);
    private static final UUID BOOK_FOUR = bookId(4);
    private static final UUID BOOK_FIVE = bookId(5);
    private static final UUID BOOK_SIX = bookId(6);
    private static final UUID BOOK_SEVEN = bookId(7);
    private static final UUID BOOK_EIGHT = bookId(8);
    private static final String PASSWORD = "Review-Integration-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetReviewFixtures() {
        jdbc.update("DELETE FROM book_review");
        jdbc.update("DELETE FROM member_book_access_grant");
        jdbc.update("UPDATE book SET access_policy = 'PUBLIC'");
    }

    @Test
    @DisplayName("only qualifying purchases permit one validated current review")
    void purchaseEligibleSubmissionsAreValidatedAndVisibleImmediately() throws Exception {
        Member eligible = registerAndSignIn();
        insertOrder(eligible.id(), BOOK_ONE, "CONFIRMED");
        insertOrder(eligible.id(), BOOK_TWO, "SHIPPED");
        insertOrder(eligible.id(), BOOK_THREE, "DELIVERED");
        OrderFixture returned = insertOrder(eligible.id(), BOOK_FOUR, "DELIVERED");
        insertReturnRequest(eligible.id(), returned.orderId());
        insertOrder(eligible.id(), BOOK_FIVE, "PENDING_PAYMENT");
        insertOrder(eligible.id(), BOOK_SIX, "EXPIRED");
        insertOrder(eligible.id(), BOOK_SEVEN, "CANCELLED");

        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 5, "Excellent", true))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.reviewText").value("Excellent"))
                .andExpect(jsonPath("$.memberId").doesNotExist());
        mockMvc.perform(submit(BOOK_TWO, eligible.session(), 4, null, true))
                .andExpect(status().isCreated());
        mockMvc.perform(submit(BOOK_THREE, eligible.session(), 3, null, true))
                .andExpect(status().isCreated());
        mockMvc.perform(submit(BOOK_FOUR, eligible.session(), 2, "r".repeat(100), true))
                .andExpect(status().isCreated());

        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 4, "Duplicate", true))
                .andExpect(problem(ErrorCode.RESOURCE_CONFLICT));
        mockMvc.perform(submit(BOOK_FIVE, eligible.session(), 5, null, true))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(submit(BOOK_SIX, eligible.session(), 5, null, true))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(submit(BOOK_SEVEN, eligible.session(), 5, null, true))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 5, null, false))
                .andExpect(status().isForbidden());
        mockMvc.perform(submit(BOOK_ONE, null, 5, null, true))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 0, null, true))
                .andExpect(status().isBadRequest());
        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 6, null, true))
                .andExpect(status().isBadRequest());
        mockMvc.perform(submit(BOOK_ONE, eligible.session(), 5, "r".repeat(101), true))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_ONE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating").value(5))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].rating").value(5))
                .andExpect(jsonPath("$.items[0].reviewText").value("Excellent"))
                .andExpect(jsonPath("$.items[0].memberId").doesNotExist())
                .andExpect(jsonPath("$.items[0].username").doesNotExist());
        assertThat(reviewCount(BOOK_ONE)).isEqualTo(1);
        assertThat(reviewCount(BOOK_FOUR)).isEqualTo(1);
    }

    @Test
    @DisplayName("public reviews are anonymous while entitlement-only reviews require an active caller grant")
    void reviewReadVisibilityFollowsBookAccess() throws Exception {
        Member owner = registerAndSignIn();
        Member missingGrant = registerAndSignIn();
        Member expiredGrant = registerAndSignIn();
        Member foreignGrant = registerAndSignIn();
        jdbc.update(
                "UPDATE book SET access_policy = 'ENTITLEMENT_ONLY' WHERE id IN (?, ?, ?)",
                BOOK_SIX,
                BOOK_SEVEN,
                BOOK_EIGHT);
        Instant now = Instant.now();
        insertGrant(owner.id(), BOOK_EIGHT, now.minusSeconds(60), null);
        insertGrant(expiredGrant.id(), BOOK_SEVEN, now.minusSeconds(120), now.minusSeconds(60));
        insertGrant(owner.id(), BOOK_SIX, now.minusSeconds(60), null);

        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_ONE))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_EIGHT).session(owner.session()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_EIGHT).session(missingGrant.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND));
        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_SEVEN).session(expiredGrant.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND));
        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_SIX).session(foreignGrant.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("review pages default to 20, cap at 100, and aggregate all current reviews")
    void reviewPagesAreBoundedAndAggregateAllRows() throws Exception {
        Instant createdAt = Instant.now();
        for (int index = 0; index < 101; index++) {
            UUID memberId = createMember(index);
            int rating = index % 5 + 1;
            jdbc.update(
                    """
                    INSERT INTO book_review (id, member_id, book_id, rating, review_text, created_at)
                    VALUES (?, ?, ?, ?, NULL, ?)
                    """,
                    UUID.nameUUIDFromBytes(("review-row-" + index).getBytes(StandardCharsets.UTF_8)),
                    memberId,
                    BOOK_ONE,
                    rating,
                    Timestamp.from(createdAt.plusNanos(index)));
        }

        MvcResult defaultPage = mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_ONE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(101))
                .andExpect(jsonPath("$.totalPages").value(6))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.averageRating").value(new BigDecimal("2.98")))
                .andReturn();
        assertThat(reviewIds(defaultPage)).hasSize(20);

        MvcResult maximumPage = mockMvc.perform(
                        get("/api/v1/books/{bookId}/reviews", BOOK_ONE).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalItems").value(101))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn();
        assertThat(reviewIds(maximumPage)).hasSize(100);

        MvcResult lastPage = mockMvc.perform(
                        get("/api/v1/books/{bookId}/reviews", BOOK_ONE).param("page", "1").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNext").value(false))
                .andReturn();
        assertThat(reviewIds(lastPage)).hasSize(1);

        mockMvc.perform(get("/api/v1/books/{bookId}/reviews", BOOK_ONE).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submit(
            UUID bookId, MockHttpSession session, int rating, String text, boolean validCsrf) {
        String textJson = text == null ? "" : ",\"reviewText\":\"" + text + "\"";
        var request = post("/api/v1/books/{bookId}/reviews", bookId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":" + rating + textJson + "}");
        if (session != null) {
            request.session(session);
        }
        if (validCsrf) {
            request.with(CsrfCookie.valid());
        }
        return request;
    }

    private OrderFixture insertOrder(UUID memberId, UUID bookId, String status) {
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
        Instant confirmedAt = switch (status) {
            case "CONFIRMED", "SHIPPED", "DELIVERED", "CANCELLED" -> placedAt.plusSeconds(1);
            default -> null;
        };
        jdbc.update(
                """
                INSERT INTO customer_order (
                    id, member_id, status, placed_at, expires_at, confirmed_at, subtotal, tax, delivery,
                    coupon_discount, points_value, payable, currency_code, points_used,
                    delivery_address_id, recipient_name, contact_phone, address_line_1,
                    locality, region, postal_code, country_code
                )
                VALUES (?, ?, ?, ?, ?, ?, 199.00, 0, 0, 0, 0, 199.00, 'INR', 0,
                        ?, 'Test Recipient', '+1-555-0100', '1 Test Street',
                        'Test City', 'Test Region', 'B2C 3D4', 'US')
                """,
                orderId,
                memberId,
                status,
                Timestamp.from(placedAt),
                Timestamp.from(placedAt.plusSeconds(900)),
                confirmedAt == null ? null : Timestamp.from(confirmedAt),
                addressId);
        UUID formatId = jdbc.queryForObject(
                "SELECT id FROM book_format WHERE book_id = ? ORDER BY id LIMIT 1", UUID.class, bookId);
        jdbc.update(
                """
                INSERT INTO order_line (
                    id, order_id, book_id, book_format_id, title, format_code, delivery_class,
                    quantity, unit_price, line_total
                )
                VALUES (?, ?, ?, ?, 'Review Test Purchase', 'PAPERBACK', 'PHYSICAL', 1, 199.00, 199.00)
                """,
                UUID.randomUUID(),
                orderId,
                bookId,
                formatId);
        return new OrderFixture(orderId);
    }

    private void insertReturnRequest(UUID memberId, UUID orderId) {
        jdbc.update(
                """
                INSERT INTO order_return_request (
                    id, order_id, member_id, idempotency_key, request_fingerprint, reason, status,
                    requested_at, return_shipment_instructions, refund_status
                )
                VALUES (?, ?, ?, ?, ?, 'DAMAGED', 'REQUESTED', ?, 'Return instructions', 'NOT_STARTED')
                """,
                UUID.randomUUID(),
                orderId,
                memberId,
                UUID.randomUUID().toString(),
                "a".repeat(64),
                Timestamp.from(Instant.now()));
    }

    private void insertGrant(UUID memberId, UUID bookId, Instant validFrom, Instant expiresAt) {
        jdbc.update(
                """
                INSERT INTO member_book_access_grant (member_id, book_id, valid_from, expires_at)
                VALUES (?, ?, ?, ?)
                """,
                memberId,
                bookId,
                Timestamp.from(validFrom),
                expiresAt == null ? null : Timestamp.from(expiresAt));
    }

    private long reviewCount(UUID bookId) {
        return jdbc.queryForObject("SELECT count(*) FROM book_review WHERE book_id = ?", Long.class, bookId);
    }

    private UUID createMember(int index) {
        UUID memberId = UUID.nameUUIDFromBytes(("review-member-" + index).getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        jdbc.update(
                """
                INSERT INTO member_account (id, username, password_hash, status, created_at, updated_at)
                VALUES (?, ?, 'test-hash', 'ACTIVE', ?, ?)
                """,
                memberId,
                "reviewmember" + index,
                Timestamp.from(now),
                Timestamp.from(now));
        return memberId;
    }

    private Member registerAndSignIn() throws Exception {
        String username = "review" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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

    private static List<String> reviewIds(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].rating");
        return ids.stream().map(Object::toString).toList();
    }

    private static UUID bookId(int number) {
        return UUID.fromString("40000000-0000-0000-0000-%012d".formatted(number));
    }

    private record Member(UUID id, MockHttpSession session) {}

    private record OrderFixture(UUID orderId) {}
}
