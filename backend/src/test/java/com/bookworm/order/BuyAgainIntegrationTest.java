package com.bookworm.order;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false"
        })
@AutoConfigureMockMvc
class BuyAgainIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID BOOK_TWO = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final UUID EBOOK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID EBOOK_TWO = UUID.fromString("60000000-0000-0000-0000-000000000003");
    private static final UUID MISSING_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000099");
    private static final Instant PLACED_AT = Instant.parse("2026-02-01T10:00:00Z");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Buy-Again-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetSeededOffers() {
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK_TWO);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id IN (?, ?)", BOOK_ONE, BOOK_TWO);
    }

    @Test
    @DisplayName("a confirmed order merges at today's prices and a matching key does not add twice")
    void mergesConfirmedOrderAtCurrentTermsAndReplaysOnce() throws Exception {
        Member owner = registerAndSignIn();
        UUID memberId = memberId(owner);
        UUID addressId = createAddress(owner.session());
        UUID couponId = createCoupon();
        jdbc.update("INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 0)", memberId);
        UUID orderId = insertOrder(
                memberId,
                "CONFIRMED",
                addressId,
                couponId,
                5,
                List.of(
                        new PurchaseLine(BOOK_ONE, EBOOK_ONE, "EBOOK", "DIGITAL", 2, new BigDecimal("199.00")),
                        new PurchaseLine(
                                BOOK_ONE, PAPERBACK_ONE, "PAPERBACK", "PHYSICAL", 1, new BigDecimal("499.00"))));
        jdbc.update("UPDATE book_format SET price_amount = 299 WHERE id = ?", EBOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 699 WHERE id = ?", PAPERBACK_ONE);
        setQuantity(owner.session(), EBOOK_ONE, 1);
        int stockBefore = stock(BOOK_ONE);
        String key = "\"" + UUID.randomUUID() + "\"";

        buyAgain(owner.session(), orderId, key)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.itemCount").value(4))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(1596))
                .andExpect(jsonPath("$.pointsSelected").value(0))
                .andExpect(jsonPath("$.couponCode").doesNotExist());

        assertThat(cartQuantity(memberId, EBOOK_ONE)).isEqualTo(3);
        assertThat(cartQuantity(memberId, PAPERBACK_ONE)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT quantity FROM order_line WHERE order_id = ? AND book_format_id = ?",
                        Long.class,
                        orderId,
                        EBOOK_ONE))
                .isEqualTo(2);
        assertThat(stock(BOOK_ONE)).isEqualTo(stockBefore);
        assertThat(orderCount(memberId)).isEqualTo(1);
        assertThat(availablePoints(memberId)).isZero();
        assertThat(redemptionCount(memberId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT coupon_id FROM cart WHERE member_id = ?", UUID.class, memberId))
                .isNull();
        assertThat(jdbc.queryForObject("SELECT points_selected FROM cart WHERE member_id = ?", Long.class, memberId))
                .isZero();

        buyAgain(owner.session(), orderId, key)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.itemCount").value(4));
        assertThat(cartQuantity(memberId, EBOOK_ONE)).isEqualTo(3);
        assertThat(cartQuantity(memberId, PAPERBACK_ONE)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_buy_again_submission WHERE member_id = ?", Long.class, memberId))
                .isEqualTo(1);

        UUID anotherOrder = insertOrder(
                memberId,
                "CONFIRMED",
                addressId,
                null,
                0,
                List.of(new PurchaseLine(BOOK_ONE, EBOOK_ONE, "EBOOK", "DIGITAL", 1, new BigDecimal("199.00"))));
        buyAgain(owner.session(), anotherOrder, key)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(problem(ErrorCode.IDEMPOTENCY_KEY_REUSED));
    }

    @Test
    @DisplayName("Buy Again is owner-only and requires a confirmed source order")
    void enforcesOwnerAndConfirmedStatus() throws Exception {
        Member owner = registerAndSignIn();
        UUID ownerId = memberId(owner);
        UUID addressId = createAddress(owner.session());
        UUID confirmedOrder = insertOrder(
                ownerId,
                "CONFIRMED",
                addressId,
                null,
                0,
                List.of(new PurchaseLine(BOOK_ONE, EBOOK_ONE, "EBOOK", "DIGITAL", 1, new BigDecimal("199.00"))));
        UUID pendingOrder = insertOrder(
                ownerId,
                "PENDING_PAYMENT",
                addressId,
                null,
                0,
                List.of(new PurchaseLine(BOOK_ONE, EBOOK_ONE, "EBOOK", "DIGITAL", 1, new BigDecimal("199.00"))));
        Member other = registerAndSignIn();

        buyAgain(owner.session(), confirmedOrder, UUID.randomUUID().toString())
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        buyAgain(other.session(), confirmedOrder, "\"" + UUID.randomUUID() + "\"")
                .andExpect(problem(ErrorCode.NOT_FOUND));
        buyAgain(owner.session(), UUID.randomUUID(), "\"" + UUID.randomUUID() + "\"")
                .andExpect(problem(ErrorCode.NOT_FOUND));
        buyAgain(owner.session(), pendingOrder, "\"" + UUID.randomUUID() + "\"")
                .andExpect(status().isConflict())
                .andExpect(problem(ErrorCode.RESOURCE_CONFLICT));
        assertThat(cartLineCount(ownerId)).isZero();
    }

    @Test
    @DisplayName("any unavailable format reports every affected ID and leaves the basket unchanged")
    void rejectsUnavailableFormatsWithoutPartialChanges() throws Exception {
        Member owner = registerAndSignIn();
        UUID memberId = memberId(owner);
        UUID addressId = createAddress(owner.session());
        UUID orderId = insertOrder(
                memberId,
                "CONFIRMED",
                addressId,
                null,
                0,
                List.of(
                        new PurchaseLine(BOOK_ONE, EBOOK_ONE, "EBOOK", "DIGITAL", 1, new BigDecimal("199.00")),
                        new PurchaseLine(
                                BOOK_ONE, PAPERBACK_ONE, "PAPERBACK", "PHYSICAL", 1, new BigDecimal("499.00")),
                        new PurchaseLine(BOOK_TWO, MISSING_FORMAT, "REMOVED", "DIGITAL", 1, new BigDecimal("199.00"))));
        setQuantity(owner.session(), EBOOK_ONE, 1);
        jdbc.update("UPDATE book_stock SET available_quantity = 1 WHERE book_id = ?", BOOK_ONE);
        int stockOneBefore = stock(BOOK_ONE);
        int stockTwoBefore = stock(BOOK_TWO);

        MvcResult failure = buyAgain(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"")
                .andExpect(status().isConflict())
                .andExpect(problem(ErrorCode.BUY_AGAIN_UNAVAILABLE))
                .andExpect(jsonPath("$.errors.length()").value(3))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist())
                .andReturn();

        assertThat(JsonPath.<List<String>>read(failure.getResponse().getContentAsString(), "$.errors[*].field"))
                .containsExactlyInAnyOrder(
                        "bookFormatId/" + EBOOK_ONE,
                        "bookFormatId/" + PAPERBACK_ONE,
                        "bookFormatId/" + MISSING_FORMAT);
        assertThat(cartLineCount(memberId)).isEqualTo(1);
        assertThat(cartQuantity(memberId, EBOOK_ONE)).isEqualTo(1);
        assertThat(cartQuantity(memberId, PAPERBACK_ONE)).isZero();
        assertThat(stock(BOOK_ONE)).isEqualTo(stockOneBefore);
        assertThat(stock(BOOK_TWO)).isEqualTo(stockTwoBefore);
        assertThat(orderCount(memberId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_buy_again_submission WHERE member_id = ?", Long.class, memberId))
                .isZero();
    }

    private ResultActions buyAgain(MockHttpSession session, UUID orderId, String key) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/" + orderId + "/buy-again")
                .session(session)
                .with(CsrfCookie.validWithSession(session.getId()))
                .header("Idempotency-Key", key));
    }

    private UUID insertOrder(
            UUID memberId,
            String status,
            UUID addressId,
            UUID couponId,
            long pointsUsed,
            List<PurchaseLine> lines) {
        UUID orderId = UUID.randomUUID();
        Instant confirmedAt = status.equals("CONFIRMED") ? PLACED_AT.plusSeconds(60) : null;
        BigDecimal subtotal = lines.stream()
                .map(line -> line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = couponId == null ? BigDecimal.ZERO : new BigDecimal("50.00");
        BigDecimal points = BigDecimal.valueOf(pointsUsed);
        BigDecimal payable = subtotal.subtract(discount).subtract(points);
        jdbc.update(
                """
                INSERT INTO customer_order (
                    id, member_id, status, placed_at, expires_at, confirmed_at, subtotal, tax, delivery,
                    coupon_discount, points_value, payable, currency_code, coupon_id, points_used,
                    delivery_address_id, recipient_name, contact_phone, address_line_1,
                    locality, region, postal_code, country_code
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, ?, 'INR', ?, ?, ?,
                        'Buy Again Recipient', '+1-555-0300', '1 Buy Again Road',
                        'Current City', 'Current Region', 'B2C 3D4', 'US')
                """,
                orderId,
                memberId,
                status,
                Timestamp.from(PLACED_AT),
                Timestamp.from(PLACED_AT.plusSeconds(900)),
                confirmedAt == null ? null : Timestamp.from(confirmedAt),
                subtotal,
                discount,
                points,
                payable,
                couponId,
                pointsUsed,
                addressId);
        for (PurchaseLine line : lines) {
            jdbc.update(
                    """
                    INSERT INTO order_line (
                        id, order_id, book_id, book_format_id, title, format_code, delivery_class,
                        quantity, unit_price, line_total
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    UUID.randomUUID(),
                    orderId,
                    line.bookId(),
                    line.formatId(),
                    "Original " + line.formatCode(),
                    line.formatCode(),
                    line.deliveryClass(),
                    line.quantity(),
                    line.unitPrice(),
                    line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }
        jdbc.update(
                "INSERT INTO order_status_history (id, order_id, status, changed_at) VALUES (?, ?, 'PENDING_PAYMENT', ?)",
                UUID.randomUUID(),
                orderId,
                Timestamp.from(PLACED_AT));
        if (confirmedAt != null) {
            jdbc.update("UPDATE customer_order SET status = 'CONFIRMED' WHERE id = ?", orderId);
            jdbc.update(
                    "INSERT INTO order_status_history (id, order_id, status, changed_at) VALUES (?, ?, 'CONFIRMED', ?)",
                    UUID.randomUUID(),
                    orderId,
                    Timestamp.from(confirmedAt));
        }
        if (couponId != null) {
            jdbc.update(
                    "INSERT INTO coupon_redemption (coupon_id, member_id, order_id) VALUES (?, ?, ?)",
                    couponId,
                    memberId,
                    orderId);
        }
        return orderId;
    }

    private UUID createCoupon() {
        UUID id = UUID.randomUUID();
        String code = id.toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        jdbc.update(
                """
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', 50, CURRENT_TIMESTAMP - INTERVAL '1 day',
                        CURRENT_TIMESTAMP + INTERVAL '1 day')
                """,
                id,
                code);
        return id;
    }

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Buy Again Recipient",
                                  "contactPhone": "+1-555-0300",
                                  "addressLine1": "1 Buy Again Road",
                                  "locality": "Current City",
                                  "region": "Current Region",
                                  "postalCode": "B2C 3D4",
                                  "countryCode": "US"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private void setQuantity(MockHttpSession session, UUID formatId, long quantity) throws Exception {
        mockMvc.perform(put("/api/v1/cart/items/" + formatId)
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
    }

    private Member registerAndSignIn() throws Exception {
        String username = "buyagain" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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
        return new Member(username, (MockHttpSession) login.getRequest().getSession(false));
    }

    private UUID memberId(Member member) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, member.username());
    }

    private int stock(UUID bookId) {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, bookId);
    }

    private long cartQuantity(UUID memberId, UUID formatId) {
        List<Long> quantities = jdbc.queryForList(
                """
                SELECT line.quantity
                FROM cart_line line JOIN cart ON cart.id = line.cart_id
                WHERE cart.member_id = ? AND line.book_format_id = ?
                """,
                Long.class,
                memberId,
                formatId);
        return quantities.isEmpty() ? 0 : quantities.getFirst();
    }

    private long cartLineCount(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM cart_line line JOIN cart ON cart.id = line.cart_id WHERE cart.member_id = ?",
                Long.class,
                memberId);
    }

    private long orderCount(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM customer_order WHERE member_id = ?", Long.class, memberId);
    }

    private long availablePoints(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId);
    }

    private long redemptionCount(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM coupon_redemption WHERE member_id = ?", Long.class, memberId);
    }

    private record Member(String username, MockHttpSession session) {}

    private record PurchaseLine(
            UUID bookId, UUID formatId, String formatCode, String deliveryClass, long quantity, BigDecimal unitPrice) {}
}
