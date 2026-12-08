package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.payment.adapter.mock.MockPaymentGateway;
import com.bookworm.payment.api.PaymentOrderRefundService;
import com.bookworm.payment.api.PaymentRefundResult;
import com.bookworm.payment.api.PaymentRefundService;
import com.bookworm.payment.gateway.PaymentRefundGatewayRequest;
import com.bookworm.payment.service.PaymentReconciliationService;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false",
            "bookworm.payments.refunds.enabled=false",
            "bookworm.payments.reconciliation.enabled=false",
            "bookworm.shipping.return-instructions=Use the configured local return desk."
        })
@AutoConfigureMockMvc
class PaymentRefundIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PHYSICAL_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final String PASSWORD = "Payment-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PaymentRefundService refunds;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentOrderRefundService orderRefunds;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @MockitoBean
    private Clock clock;

    @MockitoSpyBean
    private MockPaymentGateway gateway;

    private volatile GatewayHold gatewayHold;

    @BeforeEach
    void resetClockAndSeededOffer() {
        when(clock.instant()).thenReturn(NOW);
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PHYSICAL_FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
        doAnswer(invocation -> {
                    GatewayHold hold = gatewayHold;
                    if (hold != null) {
                        hold.pause();
                    }
                    return invocation.callRealMethod();
                })
                .when(gateway)
                .refund(any(PaymentRefundGatewayRequest.class));
    }

    @Test
    @DisplayName("partial refunds are replay-safe and cannot exceed captured funds")
    void permitsBoundedPartialRefundsAndRejectsOverRefunds() throws Exception {
        PaymentFixture payment = capturedPayment("tok_success");
        UUID firstKey = UUID.randomUUID();

        PaymentRefundResult first = refunds.refund(payment.attemptId(), firstKey, new BigDecimal("100.00"));
        PaymentRefundResult replay = refunds.refund(payment.attemptId(), firstKey, new BigDecimal("100.00"));
        PaymentRefundResult remainder =
                refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("123.00"));

        assertThat(first.status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
        assertThat(replay.refundId()).isEqualTo(first.refundId());
        assertThat(replay.status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
        assertThat(remainder.status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
        assertThat(refundCount(payment.attemptId())).isEqualTo(2);
        assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("223.00");
        assertThatThrownBy(() ->
                        refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("0.01")))
                .isInstanceOf(ResourceConflictException.class);
        assertThatThrownBy(() -> refunds.refund(payment.attemptId(), firstKey, new BigDecimal("99.00")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        verify(gateway, times(2)).refund(any(PaymentRefundGatewayRequest.class));
    }

    @Test
    @DisplayName("a trusted workflow can refund a captured payment in full")
    void acceptsFullRefundOfCapturedPayment() throws Exception {
        PaymentFixture payment = capturedPayment("tok_success");

        PaymentRefundResult result =
                refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("223.00"));

        assertThat(result.status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
        assertThat(result.amount()).isEqualByComparingTo("223.00");
        assertThat(refundCount(payment.attemptId())).isEqualTo(1);
        assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("223.00");
    }

    @Test
    @DisplayName("only captured payment funds are eligible for a refund")
    void rejectsRefundAgainstUncapturedPayment() throws Exception {
        PaymentFixture payment = payment("tok_processing");

        assertThatThrownBy(() ->
                        refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("10.00")))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(refundCount(payment.attemptId())).isZero();
        assertThat(paymentResultStatus(payment.orderId())).isEqualTo("PROCESSING");
    }

    @Test
    @DisplayName("a failed refund releases its reservation and requires a new key to retry")
    void definitiveFailureCanRetryWithANewKey() throws Exception {
        PaymentFixture payment = capturedPayment("tok_refund_failed");
        UUID failedKey = UUID.randomUUID();

        PaymentRefundResult failed = refunds.refund(payment.attemptId(), failedKey, new BigDecimal("50.00"));
        PaymentRefundResult sameKey = refunds.refund(payment.attemptId(), failedKey, new BigDecimal("50.00"));
        PaymentRefundResult retry = refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("50.00"));

        assertThat(failed.status()).isEqualTo(PaymentRefundResult.Status.FAILED);
        assertThat(sameKey.refundId()).isEqualTo(failed.refundId());
        assertThat(retry.status()).isEqualTo(PaymentRefundResult.Status.FAILED);
        assertThat(retry.refundId()).isNotEqualTo(failed.refundId());
        assertThat(refundCount(payment.attemptId())).isEqualTo(2);
        assertThat(reservedTotal(payment.attemptId())).isZero();
        verify(gateway, times(2)).refund(any(PaymentRefundGatewayRequest.class));
    }

    @Test
    @DisplayName("unknown refunds remain reserved until stable-reference reconciliation resolves them")
    void reconcilesUnknownRefundWithoutCreatingAnotherRequest() throws Exception {
        PaymentFixture payment = capturedPayment("tok_refund_unknown");
        UUID idempotencyKey = UUID.randomUUID();

        PaymentRefundResult pending =
                refunds.refund(payment.attemptId(), idempotencyKey, new BigDecimal("75.00"));
        assertThat(pending.status()).isEqualTo(PaymentRefundResult.Status.UNKNOWN);
        assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("75.00");

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(refundStatus(payment.attemptId())).isEqualTo("UNKNOWN");
        assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("75.00");
        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        PaymentRefundResult replay =
                refunds.refund(payment.attemptId(), idempotencyKey, new BigDecimal("75.00"));

        assertThat(replay.refundId()).isEqualTo(pending.refundId());
        assertThat(replay.status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
        assertThat(refundCount(payment.attemptId())).isEqualTo(1);
        verify(gateway, times(1)).refund(any(PaymentRefundGatewayRequest.class));
        verify(gateway, times(2)).refundStatus(pending.refundId());
    }

    @Test
    @DisplayName("order refund work reuses its stable Payment key through unknown reconciliation")
    void processesOrderRefundWorkThroughReconciliation() throws Exception {
        PaymentFixture payment = capturedPayment("tok_refund_unknown");
        UUID cancellationId = UUID.randomUUID();
        UUID workId = UUID.randomUUID();
        UUID memberId = jdbc.queryForObject(
                "SELECT member_id FROM customer_order WHERE id = ?", UUID.class, payment.orderId());
        BigDecimal amount = jdbc.queryForObject(
                "SELECT amount FROM payment_attempt WHERE id = ?", BigDecimal.class, payment.attemptId());
        String key = UUID.randomUUID().toString();

        jdbc.update(
                """
                INSERT INTO order_cancellation (
                    id, order_id, member_id, idempotency_key, request_fingerprint,
                    accepted_at, refund_status, refund_amount, currency_code
                )
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, 'INR')
                """,
                cancellationId,
                payment.orderId(),
                memberId,
                key,
                "0".repeat(64),
                java.sql.Timestamp.from(NOW),
                amount);
        jdbc.update(
                """
                INSERT INTO order_refund_work (
                    id, order_id, source_type, source_id, amount, currency_code,
                    status, attempt_count, created_at, updated_at
                )
                VALUES (?, ?, 'CANCELLATION', ?, ?, 'INR', 'PENDING', 0, ?, ?)
                """,
                workId,
                payment.orderId(),
                cancellationId,
                amount,
                java.sql.Timestamp.from(NOW),
                java.sql.Timestamp.from(NOW));

        assertThat(orderRefunds.processPending(10)).isEqualTo(1);
        assertThat(refundStatus(payment.attemptId())).isEqualTo("UNKNOWN");
        assertThat(jdbc.queryForObject(
                        "SELECT refund_status FROM order_cancellation WHERE id = ?", String.class, cancellationId))
                .isEqualTo("UNKNOWN");
        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(orderRefunds.processPending(10)).isEqualTo(1);

        assertThat(jdbc.queryForObject(
                        "SELECT status FROM order_refund_work WHERE id = ?", String.class, workId))
                .isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject(
                        "SELECT refund_status FROM order_cancellation WHERE id = ?", String.class, cancellationId))
                .isEqualTo("SUCCEEDED");
        assertThat(refundCount(payment.attemptId())).isEqualTo(1);
    }

    @Test
    @DisplayName("return refund work records unknown and reconciled outcomes on the shopper return")
    void processesReturnRefundWorkThroughReconciliation() throws Exception {
        PaymentFixture payment = capturedPayment("tok_refund_unknown", PHYSICAL_FORMAT);
        Member admin = registerAndSignIn();
        jdbc.update(
                "INSERT INTO member_account_role (member_id, role_code) VALUES (?, 'ADMIN')",
                memberId(admin.username()));
        admin = signIn(admin.username());
        recordShipmentProgress(admin, payment.orderId(), "SHIPPED");
        recordShipmentProgress(admin, payment.orderId(), "DELIVERED");

        MvcResult requested = mockMvc.perform(post("/api/v1/orders/" + payment.orderId() + "/returns")
                        .session(payment.owner().session())
                        .with(CsrfCookie.validWithSession(payment.owner().session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"DAMAGED","lines":[{"bookFormatId":"%s","quantity":1}]}
                                """.formatted(PHYSICAL_FORMAT)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID returnId = UUID.fromString(JsonPath.read(requested.getResponse().getContentAsString(), "$.id"));
        recordReturnProgress(admin, returnId, "IN_TRANSIT");
        recordReturnProgress(admin, returnId, "RECEIVED");
        mockMvc.perform(post("/api/v1/operations/returns/" + returnId + "/decision")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUND_PENDING"));

        assertThat(orderRefunds.processPending(10)).isEqualTo(1);
        assertThat(refundStatus(payment.attemptId())).isEqualTo("UNKNOWN");
        assertThat(jdbc.queryForObject(
                        "SELECT refund_status FROM order_return_request WHERE id = ?", String.class, returnId))
                .isEqualTo("UNKNOWN");
        mockMvc.perform(get("/api/v1/orders/" + payment.orderId() + "/returns")
                        .session(payment.owner().session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("REFUND_PENDING"))
                .andExpect(jsonPath("$.items[0].refundStatus").value("UNKNOWN"));

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(orderRefunds.processPending(10)).isEqualTo(1);

        assertThat(jdbc.queryForObject(
                        "SELECT status FROM order_refund_work WHERE source_id = ?", String.class, returnId))
                .isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject(
                        "SELECT refund_status FROM order_return_request WHERE id = ?", String.class, returnId))
                .isEqualTo("SUCCEEDED");
        mockMvc.perform(get("/api/v1/orders/" + payment.orderId() + "/returns")
                        .session(payment.owner().session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("REFUNDED"))
                .andExpect(jsonPath("$.items[0].refundStatus").value("SUCCEEDED"));
        assertThat(refundCount(payment.attemptId())).isEqualTo(1);
        verify(gateway, times(1)).refund(any(PaymentRefundGatewayRequest.class));
        verify(gateway, times(2)).refundStatus(any(UUID.class));
    }

    @Test
    @DisplayName("concurrent partial refund reservations include unresolved amounts")
    void concurrentPartialReservationsCannotExceedCapture() throws Exception {
        PaymentFixture payment = capturedPayment("tok_success");
        GatewayHold hold = new GatewayHold();
        gatewayHold = hold;
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<PaymentRefundResult> first = executor.submit(
                    () -> refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("150.00")));
            assertThat(hold.entered.await(10, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() ->
                            refunds.refund(payment.attemptId(), UUID.randomUUID(), new BigDecimal("100.00")))
                    .isInstanceOf(ResourceConflictException.class);
            assertThat(refundCount(payment.attemptId())).isEqualTo(1);
            assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("150.00");

            hold.release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).status()).isEqualTo(PaymentRefundResult.Status.SUCCEEDED);
            assertThat(reservedTotal(payment.attemptId())).isEqualByComparingTo("150.00");
        } finally {
            hold.release.countDown();
            gatewayHold = null;
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("refunds are not exposed as shopper-facing HTTP routes")
    void doesNotRegisterPublicRefundRoute() {
        assertThat(handlerMapping.getHandlerMethods().keySet().stream()
                        .flatMap(mapping -> mapping.getPatternValues().stream())
                        .map(path -> path.toLowerCase(Locale.ROOT)))
                .noneMatch(path -> path.contains("refund"));
    }

    private PaymentFixture capturedPayment(String token) throws Exception {
        PaymentFixture payment = payment(token);
        assertThat(paymentResultStatus(payment.orderId())).isEqualTo("SUCCEEDED");
        return payment;
    }

    private PaymentFixture capturedPayment(String token, UUID formatId) throws Exception {
        PaymentFixture payment = payment(token, formatId);
        assertThat(paymentResultStatus(payment.orderId())).isEqualTo("SUCCEEDED");
        return payment;
    }

    private PaymentFixture payment(String token) throws Exception {
        return payment(token, FORMAT);
    }

    private PaymentFixture payment(String token, UUID formatId) throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner, formatId);
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .session(owner.session())
                        .with(CsrfCookie.validWithSession(owner.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CREDIT_CARD\",\"token\":\"" + token + "\"}"))
                .andExpect(status().is(token.equals("tok_processing") ? 202 : 200));
        UUID attemptId = jdbc.queryForObject(
                "SELECT id FROM payment_attempt WHERE order_id = ?", UUID.class, orderId);
        return new PaymentFixture(orderId, attemptId, owner);
    }

    private UUID placeOrder(Member member) throws Exception {
        return placeOrder(member, FORMAT);
    }

    private UUID placeOrder(Member member, UUID formatId) throws Exception {
        UUID addressId = createAddress(member.session());
        mockMvc.perform(put("/api/v1/cart/items/" + formatId)
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        String quote = mockMvc.perform(get("/api/v1/checkout/quote")
                        .session(member.session())
                        .param("addressId", addressId.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String requestBody = """
                {"reviewToken":"%s","addressId":"%s"}
                """.formatted((String) JsonPath.read(quote, "$.reviewToken"), addressId);
        MvcResult placed = mockMvc.perform(post("/api/v1/orders")
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(placed.getResponse().getContentAsString(), "$.id"));
    }

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Refund Recipient",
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
        String username = "paymentrefund" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
        return signIn(username);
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

    private int refundCount(UUID paymentId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_refund WHERE payment_id = ?", Integer.class, paymentId);
    }

    private BigDecimal reservedTotal(UUID paymentId) {
        return jdbc.queryForObject(
                """
                SELECT coalesce(sum(amount), 0)
                FROM payment_refund
                WHERE payment_id = ? AND status IN ('PROCESSING', 'UNKNOWN', 'SUCCEEDED')
                """,
                BigDecimal.class,
                paymentId);
    }

    private String refundStatus(UUID paymentId) {
        return jdbc.queryForObject("SELECT status FROM payment_refund WHERE payment_id = ?", String.class, paymentId);
    }

    private String paymentResultStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM payment_submission WHERE order_id = ?", String.class, orderId);
    }

    private UUID memberId(String username) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, username);
    }

    private void recordShipmentProgress(Member admin, UUID orderId, String status) throws Exception {
        mockMvc.perform(post("/api/v1/operations/orders/" + orderId + "/shipment-events")
                        .session(admin.session())
                        .with(CsrfCookie.validWithSession(admin.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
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
                .andExpect(status().isOk());
    }

    private record Member(String username, MockHttpSession session) {}

    private record PaymentFixture(UUID orderId, UUID attemptId, Member owner) {}

    private static final class GatewayHold {

        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        void pause() {
            entered.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The test did not release the refund gateway call");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("The refund gateway wait was interrupted", interrupted);
            }
        }
    }
}
