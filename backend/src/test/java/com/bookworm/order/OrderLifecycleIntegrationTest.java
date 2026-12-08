package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.order.payment.OrderPaymentConfirmationService.ConfirmationOutcome;
import com.bookworm.order.service.OrderExpiryService;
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
import org.junit.jupiter.api.DisplayName;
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
            "bookworm.orders.expiry.enabled=false"
        })
@AutoConfigureMockMvc
class OrderLifecycleIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID EBOOK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final Instant PLACED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final Duration PAYMENT_WINDOW = Duration.ofMinutes(15);
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Order-Password-12345";

    private final AtomicReference<Instant> currentTime = new AtomicReference<>(PLACED_AT);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderPaymentConfirmationService confirmations;

    @Autowired
    private OrderExpiryService expiries;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void resetClockAndSeededOffers() {
        currentTime.set(PLACED_AT);
        org.mockito.Mockito.when(clock.instant()).thenAnswer(ignored -> currentTime.get());
        clearOrdersFromPreviousTest();
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK_ONE);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK_ONE);
    }

    private void clearOrdersFromPreviousTest() {
        String testMembers = """
                SELECT id FROM member_account WHERE username LIKE 'order%'
                """;
        jdbc.update("DELETE FROM shipment_event WHERE shipment_id IN "
                + "(SELECT id FROM shipment WHERE order_id IN "
                + "(SELECT id FROM customer_order WHERE member_id IN (" + testMembers + ")))");
        jdbc.update("DELETE FROM shipment WHERE order_id IN "
                + "(SELECT id FROM customer_order WHERE member_id IN (" + testMembers + "))");
        jdbc.update("DELETE FROM coupon_redemption WHERE order_id IN "
                + "(SELECT id FROM customer_order WHERE member_id IN (" + testMembers + "))");
        jdbc.update("DELETE FROM order_submission WHERE member_id IN (" + testMembers + ")");
        jdbc.update("DELETE FROM order_status_history WHERE order_id IN "
                + "(SELECT id FROM customer_order WHERE member_id IN (" + testMembers + "))");
        jdbc.update("DELETE FROM order_line WHERE order_id IN "
                + "(SELECT id FROM customer_order WHERE member_id IN (" + testMembers + "))");
        jdbc.update("DELETE FROM customer_order WHERE member_id IN (" + testMembers + ")");
    }

    @Test
    @DisplayName("a trusted confirmation before expiry is recorded exactly once")
    void confirmsBeforeExpiryAndIgnoresDuplicateSuccess() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        assertPendingEffects(placed);
        Instant confirmedAt = PLACED_AT.plus(PAYMENT_WINDOW).minusMillis(1);
        currentTime.set(confirmedAt);

        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.CONFIRMED);
        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.ALREADY_CONFIRMED);

        assertThat(orderStatus(placed.orderId())).isEqualTo("CONFIRMED");
        assertThat(shipmentStatus(placed.orderId())).isEqualTo("READY");
        assertThat(jdbc.queryForObject(
                        "SELECT confirmed_at FROM customer_order WHERE id = ?", Timestamp.class, placed.orderId())
                .toInstant()).isEqualTo(confirmedAt);
        assertThat(statusHistoryCount(placed.orderId())).isEqualTo(2);
        assertThat(stock(BOOK_ONE)).isEqualTo(11);
        assertThat(availablePoints(placed.memberId())).isZero();
        assertThat(redemptionCount(placed.memberId())).isEqualTo(1);
    }

    @Test
    @DisplayName("an order remains pending immediately before cutoff and expires at the exact cutoff once")
    void expiresAtCutoffAndRestoresReservationAndBenefitsOnce() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        assertPendingEffects(placed);

        currentTime.set(PLACED_AT.plus(PAYMENT_WINDOW).minusNanos(1));
        assertThat(expiries.expireDueOrders(20)).isZero();
        assertPendingEffects(placed);

        currentTime.set(PLACED_AT.plus(PAYMENT_WINDOW));
        assertThat(expiries.expireDueOrders(20)).isEqualTo(1);
        assertExpiredEffects(placed);

        assertThat(expiries.expireDueOrders(20)).isZero();
        assertExpiredEffects(placed);
    }

    @Test
    @DisplayName("a late trusted success expires the order rather than confirming or retaining effects")
    void lateConfirmationExpiresOrderAndCommitsRestoration() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        currentTime.set(PLACED_AT.plus(PAYMENT_WINDOW));

        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.EXPIRED);

        assertExpiredEffects(placed);
        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.EXPIRED);
        assertThat(statusHistoryCount(placed.orderId())).isEqualTo(2);
    }

    @Test
    @DisplayName("a confirmation timestamp before placement leaves the pending order untouched")
    void confirmationBeforePlacementIsRejectedWithoutEffects() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        currentTime.set(PLACED_AT.minusMillis(1));

        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.INVALID_TRANSITION);

        assertPendingEffects(placed);
    }

    @Test
    @DisplayName("trusted shipment progress is authorized, idempotent, and synchronized with order status")
    void recordsAuthorizedShipmentProgressOnce() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        assertThat(shipmentStatus(placed.orderId())).isEqualTo("PENDING_PAYMENT");
        currentTime.set(PLACED_AT.plusSeconds(1));
        assertThat(confirmations.confirm(placed.orderId())).isEqualTo(ConfirmationOutcome.CONFIRMED);
        assertThat(shipmentStatus(placed.orderId())).isEqualTo("READY");

        Member customer = registerAndSignIn();
        postShipmentProgress(customer, placed.orderId(), UUID.randomUUID().toString(), "SHIPPED", "dispatch-1")
                .andExpect(status().isForbidden());

        Member registeredAdmin = registerAndSignIn();
        UUID adminId = memberId(registeredAdmin);
        jdbc.update("INSERT INTO member_account_role (member_id, role_code) VALUES (?, 'ADMIN')", adminId);
        Member admin = signIn(registeredAdmin.username());
        String shippedKey = UUID.randomUUID().toString();
        MvcResult shipped = postShipmentProgress(admin, placed.orderId(), shippedKey, "SHIPPED", "dispatch-1")
                .andExpect(status().isOk())
                .andReturn();

        assertThat(orderStatus(placed.orderId())).isEqualTo("SHIPPED");
        assertThat(shipmentStatus(placed.orderId())).isEqualTo("SHIPPED");
        assertThat(shipmentEventCount(placed.orderId())).isEqualTo(1);
        postShipmentProgress(admin, placed.orderId(), shippedKey, "SHIPPED", "dispatch-1")
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .json(shipped.getResponse().getContentAsString()));
        postShipmentProgress(admin, placed.orderId(), shippedKey, "DELIVERED", "dispatch-1")
                .andExpect(status().isUnprocessableEntity());

        postShipmentProgress(admin, placed.orderId(), UUID.randomUUID().toString(), "DELIVERED", "delivery-1")
                .andExpect(status().isOk());
        assertThat(orderStatus(placed.orderId())).isEqualTo("DELIVERED");
        assertThat(shipmentStatus(placed.orderId())).isEqualTo("DELIVERED");
        assertThat(shipmentEventCount(placed.orderId())).isEqualTo(2);
    }

    @Test
    @DisplayName("placement releases an affected expired reservation before reserving the same last copy")
    void placementExpiresDueOrdersForRequestedBooks() throws Exception {
        jdbc.update("UPDATE book_stock SET available_quantity = 1 WHERE book_id = ?", BOOK_ONE);
        Member nextBuyer = registerAndSignIn();
        UUID addressId = createAddress(nextBuyer.session());
        setQuantity(nextBuyer.session(), PAPERBACK_ONE, 1);
        String quote = mockMvc.perform(get("/api/v1/checkout/quote")
                        .session(nextBuyer.session())
                        .param("addressId", addressId.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        PlacedOrder expired = placeOrderWithBenefits();
        assertThat(stock(BOOK_ONE)).isZero();
        currentTime.set(PLACED_AT.plus(PAYMENT_WINDOW));

        String body = """
                {"reviewToken":"%s","addressId":"%s"}
                """.formatted((String) JsonPath.read(quote, "$.reviewToken"), addressId);
        MvcResult placed = mockMvc.perform(post("/api/v1/orders")
                        .session(nextBuyer.session())
                        .with(CsrfCookie.validWithSession(nextBuyer.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        assertThat(orderStatus(expired.orderId())).isEqualTo("EXPIRED");
        assertThat(orderStatus(UUID.fromString(JsonPath.read(placed.getResponse().getContentAsString(), "$.id"))))
                .isEqualTo("PENDING_PAYMENT");
        assertThat(stock(BOOK_ONE)).isZero();
        assertThat(availablePoints(expired.memberId())).isEqualTo(10);
        assertThat(redemptionForOrder(expired.orderId())).isZero();
    }

    @Test
    @DisplayName("confirmation and expiry racing at cutoff produce one terminal state and one restoration")
    void confirmationAndExpiryRaceRestoresEffectsOnce() throws Exception {
        PlacedOrder placed = placeOrderWithBenefits();
        currentTime.set(PLACED_AT.plus(PAYMENT_WINDOW));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ConfirmationOutcome> confirmation = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Confirmation race did not start");
                }
                return confirmations.confirm(placed.orderId());
            });
            Future<Integer> expiry = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Expiry race did not start");
                }
                return expiries.expireDueOrders(20);
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(confirmation.get(10, TimeUnit.SECONDS)).isEqualTo(ConfirmationOutcome.EXPIRED);
            assertThat(expiry.get(10, TimeUnit.SECONDS)).isBetween(0, 1);
        } finally {
            executor.shutdownNow();
        }

        assertExpiredEffects(placed);
        assertThat(statusHistoryCount(placed.orderId())).isEqualTo(2);
    }

    private PlacedOrder placeOrderWithBenefits() throws Exception {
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
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        applyCoupon(member.session(), couponId);
        setPoints(member.session(), 10);

        String quote = mockMvc.perform(get("/api/v1/checkout/quote")
                        .session(member.session())
                        .param("addressId", addressId.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String reviewToken = JsonPath.read(quote, "$.reviewToken");
        String body = """
                {"reviewToken":"%s","addressId":"%s"}
                """.formatted(reviewToken, addressId);
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orderId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
        return new PlacedOrder(memberId, orderId);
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
                                  "recipientName": "Lifecycle Recipient",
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

    private void applyCoupon(MockHttpSession session, UUID couponId) throws Exception {
        String code = jdbc.queryForObject("SELECT code FROM coupon_offer WHERE id = ?", String.class, couponId);
        mockMvc.perform(put("/api/v1/cart/coupon")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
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

    private Member registerAndSignIn() throws Exception {
        String username = "order" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

    private Member signIn(String username) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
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

    private void assertPendingEffects(PlacedOrder order) {
        assertThat(orderStatus(order.orderId())).isEqualTo("PENDING_PAYMENT");
        assertThat(shipmentStatus(order.orderId())).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(BOOK_ONE)).isEqualTo(11);
        assertThat(availablePoints(order.memberId())).isZero();
        assertThat(redemptionCount(order.memberId())).isEqualTo(1);
        assertThat(redemptionForOrder(order.orderId())).isEqualTo(1);
        assertThat(statusHistoryCount(order.orderId())).isEqualTo(1);
    }

    private void assertExpiredEffects(PlacedOrder order) {
        assertThat(orderStatus(order.orderId())).isEqualTo("EXPIRED");
        assertThat(shipmentStatus(order.orderId())).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject(
                        "SELECT confirmed_at FROM customer_order WHERE id = ?", Timestamp.class, order.orderId()))
                .isNull();
        assertThat(stock(BOOK_ONE)).isEqualTo(12);
        assertThat(availablePoints(order.memberId())).isEqualTo(10);
        assertThat(redemptionCount(order.memberId())).isZero();
        assertThat(redemptionForOrder(order.orderId())).isZero();
        assertThat(statusHistoryCount(order.orderId())).isEqualTo(2);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private String shipmentStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM shipment WHERE order_id = ?", String.class, orderId);
    }

    private int shipmentEventCount(UUID orderId) {
        return jdbc.queryForObject(
                """
                SELECT count(*)
                FROM shipment_event event
                JOIN shipment ON shipment.id = event.shipment_id
                WHERE shipment.order_id = ?
                """,
                Integer.class,
                orderId);
    }

    private org.springframework.test.web.servlet.ResultActions postShipmentProgress(
            Member member, UUID orderId, String key, String targetStatus, String reference) throws Exception {
        return mockMvc.perform(post("/api/v1/operations/orders/" + orderId + "/shipment-events")
                .session(member.session())
                .with(CsrfCookie.validWithSession(member.session().getId()))
                .header("Idempotency-Key", "\"" + key + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + targetStatus + "\",\"reference\":\"" + reference + "\"}"));
    }

    private int statusHistoryCount(UUID orderId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM order_status_history WHERE order_id = ?", Integer.class, orderId);
    }

    private int redemptionCount(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM coupon_redemption WHERE member_id = ?", Integer.class, memberId);
    }

    private int redemptionForOrder(UUID orderId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM coupon_redemption WHERE order_id = ?", Integer.class, orderId);
    }

    private int stock(UUID bookId) {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, bookId);
    }

    private long availablePoints(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId);
    }

    private record Member(String username, MockHttpSession session) {}

    private record PlacedOrder(UUID memberId, UUID orderId) {}
}
