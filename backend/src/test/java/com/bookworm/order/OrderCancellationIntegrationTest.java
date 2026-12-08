package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.order.service.OrderCancellationTransactionService;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false",
            "bookworm.payments.refunds.enabled=false",
            "bookworm.payments.reconciliation.enabled=false"
        })
@AutoConfigureMockMvc
class OrderCancellationIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final Instant PLACED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final String PASSWORD = "Cancel-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    private final AtomicReference<Instant> currentTime = new AtomicReference<>(PLACED_AT);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderPaymentConfirmationService confirmations;

    @Autowired
    private OrderCancellationTransactionService cancellationTransactions;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void resetClockAndSeededOffers() {
        currentTime.set(PLACED_AT);
        org.mockito.Mockito.when(clock.instant()).thenAnswer(ignored -> currentTime.get());
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    void cancelsBeforeStrictCutoffAndReplaysWithoutRepeatingEffects() throws Exception {
        PlacedOrder placed = placePhysicalOrderWithBenefits();
        assertThat(stock()).isEqualTo(11);
        assertThat(points(placed.memberId())).isZero();
        currentTime.set(PLACED_AT.plus(Duration.ofMinutes(1)));
        assertThat(confirmations.confirm(placed.orderId()).name()).isEqualTo("CONFIRMED");
        Instant confirmedAt = currentTime.get();

        currentTime.set(confirmedAt.plus(Duration.ofHours(48)).minusNanos(1));
        String key = "\"" + UUID.randomUUID() + "\"";
        MvcResult first = mockMvc.perform(post("/api/v1/orders/" + placed.orderId() + "/cancellation")
                        .session(placed.session())
                        .with(CsrfCookie.validWithSession(placed.session().getId()))
                        .header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundStatus").value("PENDING"))
                .andReturn();

        MvcResult replay = mockMvc.perform(post("/api/v1/orders/" + placed.orderId() + "/cancellation")
                        .session(placed.session())
                        .with(CsrfCookie.validWithSession(placed.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\""))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((String) JsonPath.read(replay.getResponse().getContentAsString(), "$.acceptedAt"))
                .isEqualTo(JsonPath.read(first.getResponse().getContentAsString(), "$.acceptedAt"));

        assertThat(orderStatus(placed.orderId())).isEqualTo("CANCELLED");
        assertThat(statusHistoryCount(placed.orderId())).isEqualTo(3);
        assertThat(stock()).isEqualTo(12);
        assertThat(points(placed.memberId())).isEqualTo(10);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM coupon_redemption WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_cancellation WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_points_adjustment WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
    }

    @Test
    void cutoffAndForeignOwnerCancellationLeaveOrderAndBenefitsUnchanged() throws Exception {
        PlacedOrder placed = placePhysicalOrderWithBenefits();
        currentTime.set(PLACED_AT.plus(Duration.ofMinutes(1)));
        confirmations.confirm(placed.orderId());
        currentTime.set(currentTime.get().plus(Duration.ofHours(48)));

        mockMvc.perform(post("/api/v1/orders/" + placed.orderId() + "/cancellation")
                        .session(placed.session())
                        .with(CsrfCookie.validWithSession(placed.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\""))
                .andExpect(status().isConflict());
        assertThat(orderStatus(placed.orderId())).isEqualTo("CONFIRMED");
        assertThat(stock()).isEqualTo(11);
        assertThat(points(placed.memberId())).isZero();
        assertThat(cancellationCount(placed.orderId())).isZero();

        Member other = registerAndSignIn();
        mockMvc.perform(post("/api/v1/orders/" + placed.orderId() + "/cancellation")
                        .session(other.session())
                        .with(CsrfCookie.validWithSession(other.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\""))
                .andExpect(status().isNotFound());
        assertThat(orderStatus(placed.orderId())).isEqualTo("CONFIRMED");
        assertThat(cancellationCount(placed.orderId())).isZero();
    }

    @Test
    void zeroPayableCancellationRestoresPointsWithoutPaymentWork() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        jdbc.update(
                """
                INSERT INTO gift_points_balance (member_id, available_points)
                VALUES (?, 1000)
                ON CONFLICT (member_id) DO UPDATE SET available_points = EXCLUDED.available_points
                """,
                memberId);
        jdbc.update("UPDATE book_format SET price_amount = 200 WHERE id = ?", EBOOK);
        setQuantity(member.session(), EBOOK, 1);
        String initialQuote = quote(member.session(), null);
        BigDecimal basePayable = new BigDecimal(JsonPath.read(initialQuote, "$.totals.payable").toString());
        long redeem = basePayable.longValueExact();
        setPoints(member.session(), redeem);
        String quote = quote(member.session(), null);
        UUID orderId = placeOrder(member.session(), null, quote);
        assertThat(jdbc.queryForObject(
                        "SELECT points_used FROM customer_order WHERE id = ?", Long.class, orderId))
                .isEqualTo(redeem);
        assertThat(points(memberId)).isEqualTo(1000 - redeem);

        currentTime.set(PLACED_AT.plus(Duration.ofMinutes(1)));
        confirmations.confirm(orderId);
        currentTime.set(currentTime.get().plus(Duration.ofMinutes(1)));
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancellation")
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("NOT_REQUIRED"))
                .andExpect(jsonPath("$.refundAmount").value(0));

        assertThat(points(memberId)).isEqualTo(1000);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE order_id = ?", Integer.class, orderId))
                .isZero();
    }

    @Test
    void concurrentBodylessCancellationWithDifferentKeysCreatesOneRequest() throws Exception {
        PlacedOrder placed = placePhysicalOrderWithBenefits();
        currentTime.set(PLACED_AT.plus(Duration.ofMinutes(1)));
        confirmations.confirm(placed.orderId());
        currentTime.set(currentTime.get().plus(Duration.ofMinutes(1)));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> cancelDirectly(placed, UUID.randomUUID(), ready, start));
            Future<?> second = executor.submit(() -> cancelDirectly(placed, UUID.randomUUID(), ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(orderStatus(placed.orderId())).isEqualTo("CANCELLED");
        assertThat(cancellationCount(placed.orderId())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_points_adjustment WHERE order_id = ?", Integer.class, placed.orderId()))
                .isEqualTo(1);
    }

    private void cancelDirectly(
            PlacedOrder placed, UUID key, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Cancellation race did not start");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Cancellation race was interrupted", interrupted);
        }
        String idempotencyKey = key.toString();
        String fingerprint = "0".repeat(64);
        cancellationTransactions.cancel(placed.memberId(), placed.orderId(), idempotencyKey, fingerprint);
    }

    private PlacedOrder placePhysicalOrderWithBenefits() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        jdbc.update(
                """
                INSERT INTO gift_points_balance (member_id, available_points)
                VALUES (?, 10)
                ON CONFLICT (member_id) DO UPDATE SET available_points = EXCLUDED.available_points
                """,
                memberId);
        UUID couponId = createCoupon();
        setQuantity(member.session(), PAPERBACK, 1);
        applyCoupon(member.session(), couponId);
        setPoints(member.session(), 10);
        UUID orderId = placeOrder(member.session(), addressId, quote(member.session(), addressId));
        return new PlacedOrder(memberId, orderId, member.session());
    }

    private UUID placeOrder(MockHttpSession session, UUID addressId, String quote) throws Exception {
        String addressPart = addressId == null ? "" : ",\"addressId\":\"" + addressId + "\"";
        String body = """
                {"reviewToken":"%s"%s}
                """.formatted((String) JsonPath.read(quote, "$.reviewToken"), addressPart);
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private String quote(MockHttpSession session, UUID addressId) throws Exception {
        var request = get("/api/v1/checkout/quote").session(session);
        if (addressId != null) {
            request.param("addressId", addressId.toString());
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private UUID createCoupon() {
        UUID id = UUID.randomUUID();
        String code = id.toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        jdbc.update(
                """
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', ?, ?, ?)
                """,
                id,
                code,
                new BigDecimal("10"),
                Timestamp.from(PLACED_AT.minusSeconds(1)),
                Timestamp.from(PLACED_AT.plus(Duration.ofDays(1))));
        return id;
    }

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Cancellation Recipient",
                                  "contactPhone": "+1-555-0101",
                                  "addressLine1": "2 Main Street",
                                  "locality": "Example City",
                                  "region": "Example Region",
                                  "postalCode": "A1B 2C3",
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

    private void setPoints(MockHttpSession session, long points) throws Exception {
        mockMvc.perform(put("/api/v1/cart/points")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":" + points + "}"))
                .andExpect(status().isOk());
    }

    private void applyCoupon(MockHttpSession session, UUID couponId) throws Exception {
        String code = jdbc.queryForObject("SELECT code FROM coupon_offer WHERE id = ?", String.class, couponId);
        mockMvc.perform(put("/api/v1/cart/coupon")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
    }

    private Member registerAndSignIn() throws Exception {
        String username = "cancel" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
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

    private long points(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId);
    }

    private int stock() {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK);
    }

    private int cancellationCount(UUID orderId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM order_cancellation WHERE order_id = ?", Integer.class, orderId);
    }

    private int statusHistoryCount(UUID orderId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM order_status_history WHERE order_id = ?", Integer.class, orderId);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private record Member(String username, MockHttpSession session) {}

    private record PlacedOrder(UUID memberId, UUID orderId, MockHttpSession session) {}
}
