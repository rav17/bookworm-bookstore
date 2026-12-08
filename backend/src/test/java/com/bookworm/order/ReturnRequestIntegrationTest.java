package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.order.payment.OrderPaymentConfirmationService;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
            "bookworm.shipping.return-instructions=Use the configured local return desk."
        })
@AutoConfigureMockMvc
class ReturnRequestIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID EBOOK_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Return-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderPaymentConfirmationService confirmations;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void resetClockAndStock() {
        org.mockito.Mockito.when(clock.instant()).thenReturn(NOW);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    void acceptsPartialReturnAfterReceiptAndCreatesRefundAndPointsWorkOnce() throws Exception {
        Member shopper = registerAndSignIn();
        UUID memberId = memberId(shopper.username());
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 20)",
                memberId);
        setQuantity(shopper.session(), 2);
        setPoints(shopper.session(), 10);
        UUID couponId = createCoupon();
        applyCoupon(shopper.session(), couponId);
        UUID addressId = createAddress(shopper.session());
        String quote = quote(shopper.session(), addressId);
        MvcResult placed = place(shopper.session(), orderBody(quote, addressId))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orderId = UUID.fromString(JsonPath.read(placed.getResponse().getContentAsString(), "$.id"));

        assertThat(jdbc.queryForObject(
                        "SELECT status FROM shipment WHERE order_id = ?", String.class, orderId))
                .isEqualTo("PENDING_PAYMENT");
        org.mockito.Mockito.when(clock.instant()).thenReturn(NOW.plusSeconds(1));
        assertThat(confirmations.confirm(orderId).name()).isEqualTo("CONFIRMED");

        Member admin = registerAndSignIn();
        jdbc.update("INSERT INTO member_account_role (member_id, role_code) VALUES (?, 'ADMIN')", memberId(admin.username()));
        admin = signIn(admin.username());
        recordShipmentProgress(admin, orderId, "SHIPPED", UUID.randomUUID().toString());
        recordShipmentProgress(admin, orderId, "DELIVERED", UUID.randomUUID().toString());

        String requestBody = """
                {"reason":"DAMAGED","lines":[{"bookFormatId":"%s","quantity":1}]}
                """.formatted(FORMAT);
        org.mockito.Mockito.when(clock.instant()).thenReturn(NOW.plusSeconds(1 + 7 * 24 * 60 * 60));
        postReturn(shopper, orderId, UUID.randomUUID().toString(),
                        """
                        {"reason":"OTHER","lines":[{"bookFormatId":"%s","quantity":1}]}
                        """.formatted(FORMAT))
                .andExpect(status().isBadRequest());
        postReturn(shopper, orderId, UUID.randomUUID().toString(),
                        """
                        {"reason":"DAMAGED","lines":[{"bookFormatId":"%s","quantity":0}]}
                        """.formatted(FORMAT))
                .andExpect(status().isBadRequest());
        String requestKey = UUID.randomUUID().toString();
        MvcResult requested = postReturn(shopper, orderId, requestKey, requestBody)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.returnShipmentStatus").value("INSTRUCTIONS_ISSUED"))
                .andExpect(jsonPath("$.refundStatus").value("NOT_STARTED"))
                .andExpect(jsonPath("$.returnShipmentInstructions").value("Use the configured local return desk."))
                .andReturn();
        UUID returnId = UUID.fromString(JsonPath.read(requested.getResponse().getContentAsString(), "$.id"));

        MvcResult replay = postReturn(shopper, orderId, UUID.randomUUID().toString(), requestBody)
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(UUID.fromString(JsonPath.read(replay.getResponse().getContentAsString(), "$.id")))
                .isEqualTo(returnId);
        postReturn(shopper, orderId, UUID.randomUUID().toString(),
                        """
                        {"reason":"DEFECTIVE","lines":[{"bookFormatId":"%s","quantity":2}]}
                        """.formatted(FORMAT))
                .andExpect(status().isConflict());
        org.mockito.Mockito.when(clock.instant()).thenReturn(NOW.plusSeconds(1 + 8 * 24 * 60 * 60));
        postReturn(shopper, orderId, UUID.randomUUID().toString(),
                        """
                        {"reason":"INCORRECT","lines":[{"bookFormatId":"%s","quantity":1}]}
                        """.formatted(FORMAT))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_return_request WHERE order_id = ?", Integer.class, orderId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        returnId))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId))
                .isEqualTo(10L);

        String unauthorizedKey = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/operations/returns/" + returnId + "/shipment-events")
                        .session(shopper.session())
                        .with(CsrfCookie.validWithSession(shopper.session().getId()))
                        .header("Idempotency-Key", "\"" + unauthorizedKey + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_TRANSIT\"}"))
                .andExpect(status().isForbidden());

        recordReturnProgress(admin, returnId, "IN_TRANSIT");
        recordReturnProgress(admin, returnId, "RECEIVED");
        String decisionKey = UUID.randomUUID().toString();
        String decisionBody = "{\"decision\":\"ACCEPTED\"}";
        mockMvc.perform(post("/api/v1/operations/returns/" + returnId + "/decision")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + decisionKey + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUND_PENDING"))
                .andExpect(jsonPath("$.returnShipmentStatus").value("CLOSED"))
                .andExpect(jsonPath("$.cashRefundAmount").value(550.00))
                .andExpect(jsonPath("$.pointsRecredited").value(5));

        mockMvc.perform(post("/api/v1/operations/returns/" + returnId + "/decision")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + decisionKey + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_return_decision_event WHERE return_request_id = ?",
                        Integer.class,
                        returnId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        returnId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId))
                .isEqualTo(15L);

        mockMvc.perform(get("/api/v1/orders/" + orderId + "/returns").session(shopper.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(returnId.toString()));

        Member otherShopper = registerAndSignIn();
        mockMvc.perform(get("/api/v1/orders/" + orderId + "/returns").session(otherShopper.session()))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentMatchingReturnRequestsWithDifferentKeysCreateOneRequestAndShipment() throws Exception {
        ReturnFixture fixture = prepareOrder(true, false, 0);
        String body = returnBody(FORMAT, 1);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = executor.submit(() -> postReturnAfterBarrier(
                    fixture.shopper(), fixture.orderId(), UUID.randomUUID().toString(), body, ready, start));
            Future<MvcResult> second = executor.submit(() -> postReturnAfterBarrier(
                    fixture.shopper(), fixture.orderId(), UUID.randomUUID().toString(), body, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            MvcResult firstResult = first.get(30, TimeUnit.SECONDS);
            MvcResult secondResult = second.get(30, TimeUnit.SECONDS);

            assertThat(firstResult.getResponse().getStatus()).isEqualTo(201);
            assertThat(secondResult.getResponse().getStatus()).isEqualTo(201);
            UUID firstId = UUID.fromString(JsonPath.read(firstResult.getResponse().getContentAsString(), "$.id"));
            UUID secondId = UUID.fromString(JsonPath.read(secondResult.getResponse().getContentAsString(), "$.id"));
            assertThat(firstId).isEqualTo(secondId);
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM order_return_request WHERE order_id = ?",
                            Integer.class,
                            fixture.orderId()))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject(
                            """
                            SELECT count(*) FROM return_shipment rs
                            JOIN order_return_request rr ON rr.id = rs.return_request_id
                            WHERE rr.order_id = ?
                            """,
                            Integer.class,
                            fixture.orderId()))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM order_refund_work WHERE order_id = ? AND source_type = 'RETURN'",
                            Integer.class,
                            fixture.orderId()))
                    .isZero();
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM cart_points_adjustment WHERE order_id = ? AND source_type = 'RETURN'",
                            Integer.class,
                            fixture.orderId()))
                    .isZero();
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsUndeliveredOrdersAndDigitalLinesWithoutReturnSideEffects() throws Exception {
        ReturnFixture undelivered = prepareOrder(false, false, 0);
        postReturn(undelivered.shopper(), undelivered.orderId(), UUID.randomUUID().toString(), returnBody(FORMAT, 1))
                .andExpect(status().isConflict());
        assertNoReturnEffects(undelivered);

        ReturnFixture deliveredMixedOrder = prepareOrder(true, true, 0);
        postReturn(
                        deliveredMixedOrder.shopper(),
                        deliveredMixedOrder.orderId(),
                        UUID.randomUUID().toString(),
                        returnBody(EBOOK_FORMAT, 1))
                .andExpect(status().isConflict());
        assertNoReturnEffects(deliveredMixedOrder);
    }

    @Test
    void rejectionAndZeroCashAcceptanceHaveOnlyTheirExpectedSideEffects() throws Exception {
        ReturnFixture rejected = prepareOrder(true, false, 10);
        long pointsBeforeRejection = points(rejected.memberId());
        MvcResult rejectedRequest = postReturn(
                        rejected.shopper(), rejected.orderId(), UUID.randomUUID().toString(), returnBody(FORMAT, 1))
                .andExpect(status().isCreated())
                .andReturn();
        UUID rejectedId = UUID.fromString(JsonPath.read(rejectedRequest.getResponse().getContentAsString(), "$.id"));
        recordReturnProgress(rejected.admin(), rejectedId, "IN_TRANSIT");
        recordReturnProgress(rejected.admin(), rejectedId, "RECEIVED");
        String rejectionKey = UUID.randomUUID().toString();
        String rejectionBody = "{\"decision\":\"REJECTED\"}";
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/v1/operations/returns/" + rejectedId + "/decision")
                            .session(rejected.admin().session())
                            .with(CsrfCookie.validWithSession(rejected.admin().session().getId()))
                            .header("Idempotency-Key", "\"" + rejectionKey + "\"")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(rejectionBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REJECTED"))
                    .andExpect(jsonPath("$.returnShipmentStatus").value("CLOSED"));
        }
        assertThat(points(rejected.memberId())).isEqualTo(pointsBeforeRejection);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        rejectedId))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_points_adjustment WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        rejectedId))
                .isZero();

        ReturnFixture zeroCash = prepareOrder(true, false, 560);
        MvcResult zeroCashRequest = postReturn(
                        zeroCash.shopper(), zeroCash.orderId(), UUID.randomUUID().toString(), returnBody(FORMAT, 1))
                .andExpect(status().isCreated())
                .andReturn();
        UUID zeroCashId = UUID.fromString(JsonPath.read(zeroCashRequest.getResponse().getContentAsString(), "$.id"));
        recordReturnProgress(zeroCash.admin(), zeroCashId, "IN_TRANSIT");
        recordReturnProgress(zeroCash.admin(), zeroCashId, "RECEIVED");
        String acceptanceKey = UUID.randomUUID().toString();
        String acceptanceBody = "{\"decision\":\"ACCEPTED\"}";
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/v1/operations/returns/" + zeroCashId + "/decision")
                            .session(zeroCash.admin().session())
                            .with(CsrfCookie.validWithSession(zeroCash.admin().session().getId()))
                            .header("Idempotency-Key", "\"" + acceptanceKey + "\"")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(acceptanceBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("ACCEPTED"))
                    .andExpect(jsonPath("$.returnShipmentStatus").value("CLOSED"))
                    .andExpect(jsonPath("$.cashRefundAmount").value(0.0))
                    .andExpect(jsonPath("$.pointsRecredited").value(560))
                    .andExpect(jsonPath("$.refundStatus").value("NOT_REQUIRED"));
        }
        assertThat(points(zeroCash.memberId())).isEqualTo(560L);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        zeroCashId))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_points_adjustment WHERE source_type = 'RETURN' AND source_id = ?",
                        Integer.class,
                        zeroCashId))
                .isEqualTo(1);
    }

    private ReturnFixture prepareOrder(boolean deliver, boolean includeDigital, long pointsToUse) throws Exception {
        Member shopper = registerAndSignIn();
        UUID memberId = memberId(shopper.username());
        if (pointsToUse > 0) {
            jdbc.update(
                    "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, ?)",
                    memberId,
                    pointsToUse);
        }
        setQuantity(shopper.session(), FORMAT, 1);
        if (includeDigital) {
            setQuantity(shopper.session(), EBOOK_FORMAT, 1);
        }
        if (pointsToUse > 0) {
            setPoints(shopper.session(), Math.toIntExact(pointsToUse));
        }
        UUID addressId = createAddress(shopper.session());
        String quote = quote(shopper.session(), addressId);
        MvcResult placed = place(shopper.session(), orderBody(quote, addressId))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orderId = UUID.fromString(JsonPath.read(placed.getResponse().getContentAsString(), "$.id"));
        org.mockito.Mockito.when(clock.instant()).thenReturn(NOW.plusSeconds(1));
        assertThat(confirmations.confirm(orderId).name()).isEqualTo("CONFIRMED");

        Member admin = null;
        if (deliver) {
            Member unprivilegedAdmin = registerAndSignIn();
            jdbc.update(
                    "INSERT INTO member_account_role (member_id, role_code) VALUES (?, 'ADMIN')",
                    memberId(unprivilegedAdmin.username()));
            admin = signIn(unprivilegedAdmin.username());
            recordShipmentProgress(admin, orderId, "SHIPPED", UUID.randomUUID().toString());
            recordShipmentProgress(admin, orderId, "DELIVERED", UUID.randomUUID().toString());
        }
        return new ReturnFixture(shopper, admin, memberId, orderId);
    }

    private MvcResult postReturnAfterBarrier(
            Member member,
            UUID orderId,
            String key,
            String body,
            CountDownLatch ready,
            CountDownLatch start)
            throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent return submissions did not start");
        }
        return postReturn(member, orderId, key, body).andReturn();
    }

    private void assertNoReturnEffects(ReturnFixture fixture) {
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_return_request WHERE order_id = ?",
                        Integer.class,
                        fixture.orderId()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*) FROM return_shipment rs
                        JOIN order_return_request rr ON rr.id = rs.return_request_id
                        WHERE rr.order_id = ?
                        """,
                        Integer.class,
                        fixture.orderId()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM order_refund_work WHERE order_id = ? AND source_type = 'RETURN'",
                        Integer.class,
                        fixture.orderId()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart_points_adjustment WHERE order_id = ? AND source_type = 'RETURN'",
                        Integer.class,
                        fixture.orderId()))
                .isZero();
    }

    private long points(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId);
    }

    private static String returnBody(UUID formatId, int quantity) {
        return """
                {"reason":"DAMAGED","lines":[{"bookFormatId":"%s","quantity":%d}]}
                """.formatted(formatId, quantity);
    }

    private void recordShipmentProgress(Member admin, UUID orderId, String status, String key) throws Exception {
        mockMvc.perform(post("/api/v1/operations/orders/" + orderId + "/shipment-events")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + key + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk());
    }

    private void recordReturnProgress(Member admin, UUID returnId, String statusValue) throws Exception {
        mockMvc.perform(post("/api/v1/operations/returns/" + returnId + "/shipment-events")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + statusValue + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(
                        "RECEIVED".equals(statusValue) ? "RECEIVED" : "IN_TRANSIT"));
    }

    private org.springframework.test.web.servlet.ResultActions postReturn(
            Member member, UUID orderId, String key, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/" + orderId + "/returns")
                .session(member.session())
                .with(CsrfCookie.validWithSession(member.session().getId()))
                .header("Idempotency-Key", "\"" + key + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String quote(MockHttpSession session, UUID addressId) throws Exception {
        return mockMvc.perform(get("/api/v1/checkout/quote")
                        .session(session)
                        .param("addressId", addressId.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private org.springframework.test.web.servlet.ResultActions place(MockHttpSession session, String body)
            throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                .session(session)
                .with(CsrfCookie.validWithSession(session.getId()))
                .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void setQuantity(MockHttpSession session, int quantity) throws Exception {
        setQuantity(session, FORMAT, quantity);
    }

    private void setQuantity(MockHttpSession session, UUID formatId, int quantity) throws Exception {
        mockMvc.perform(put("/api/v1/cart/items/" + formatId)
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
    }

    private void setPoints(MockHttpSession session, int points) throws Exception {
        mockMvc.perform(put("/api/v1/cart/points")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":" + points + "}"))
                .andExpect(status().isOk());
    }

    private UUID createCoupon() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', 10, ?, ?)
                """,
                id,
                id.toString().replace("-", "").toUpperCase(java.util.Locale.ROOT),
                java.sql.Timestamp.from(NOW.minusSeconds(3600)),
                java.sql.Timestamp.from(NOW.plusSeconds(3600)));
        return id;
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

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Return Recipient",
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

    private Member registerAndSignIn() throws Exception {
        String username = "return" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = credentials(username);
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        return signIn(username);
    }

    private Member signIn(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username)))
                .andExpect(status().isOk())
                .andReturn();
        return new Member(username, (MockHttpSession) login.getRequest().getSession(false));
    }

    private UUID memberId(String username) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, username);
    }

    private static String credentials(String username) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
    }

    private static String orderBody(String quote, UUID addressId) {
        return "{\"reviewToken\":\"" + JsonPath.read(quote, "$.reviewToken") + "\",\"addressId\":\"" + addressId
                + "\"}";
    }

    private record ReturnFixture(Member shopper, Member admin, UUID memberId, UUID orderId) {}

    private record Member(String username, MockHttpSession session) {}
}
