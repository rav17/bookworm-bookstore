package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.payment.adapter.mock.MockPaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.service.PaymentFinalizationService;
import com.bookworm.payment.service.PaymentReconciliationService;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false",
            "bookworm.payments.reconciliation.enabled=false"
        })
@AutoConfigureMockMvc
class PaymentReconciliationIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final Instant PLACED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final String PASSWORD = "Payment-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    private final AtomicReference<Instant> currentTime = new AtomicReference<>(PLACED_AT);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentFinalizationService finalization;

    @MockitoBean
    private java.time.Clock clock;

    @MockitoSpyBean
    private MockPaymentGateway gateway;

    @BeforeEach
    void resetClockAndSeededOffer() {
        currentTime.set(PLACED_AT);
        when(clock.instant()).thenAnswer(ignored -> currentTime.get());
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    @DisplayName("an unknown-before-processing outcome reconciles through processing to captured on one attempt")
    void resolvesUnknownBeforeProcessingByStableAttemptId() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);

        pay(owner.session(), orderId, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_unknown_before_processing\"}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.order.status").value("PENDING_PAYMENT"));
        UUID attemptId = attemptId(orderId);
        assertThat(submissionStatus(orderId)).isEqualTo("UNKNOWN");
        assertThat(attemptStatus(attemptId)).isEqualTo("UNKNOWN");

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(submissionStatus(orderId)).isEqualTo("UNKNOWN");
        assertThat(attemptStatus(attemptId)).isEqualTo("UNKNOWN");

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(submissionStatus(orderId)).isEqualTo("SUCCEEDED");
        assertThat(attemptStatus(attemptId)).isEqualTo("CAPTURED");
        assertThat(orderStatus(orderId)).isEqualTo("CONFIRMED");
        assertThat(attemptCount(orderId)).isEqualTo(1);
        verify(gateway, times(1)).charge(any());
        verify(gateway, times(2)).paymentStatus(attemptId);
    }

    @Test
    @DisplayName("a capture discovered at the exact order cutoff is compensated once and leaves inventory released")
    void compensatesCaptureDiscoveredAtExactCutoff() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        currentTime.set(PLACED_AT.plusSeconds(14 * 60L + 59));

        pay(owner.session(), orderId, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_timeout_after_capture\"}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        UUID attemptId = attemptId(orderId);
        currentTime.set(PLACED_AT.plusSeconds(15 * 60L));

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(submissionStatus(orderId)).isEqualTo("COMPENSATION_PENDING");
        assertThat(attemptStatus(attemptId)).isEqualTo("CAPTURED");
        assertThat(refundCount(attemptId)).isEqualTo(1);
        assertThat(refundStatus(attemptId)).isEqualTo("PROCESSING");
        assertThat(stock()).isEqualTo(12);

        PaymentResult duplicate = finalization.applyReconciledGatewayOutcome(
                attemptId, new PaymentGatewayResult(PaymentAttemptStatus.CAPTURED, attemptId.toString()));
        assertThat(duplicate.getStatus()).isEqualTo(PaymentResult.StatusEnum.COMPENSATION_PENDING);
        assertThat(refundCount(attemptId)).isEqualTo(1);
        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(stock()).isEqualTo(12);

        assertThat(reconciliation.reconcilePending(10)).isEqualTo(1);
        assertThat(submissionStatus(orderId)).isEqualTo("COMPENSATED");
        assertThat(refundStatus(attemptId)).isEqualTo("SUCCEEDED");
        assertThat(refundCount(attemptId)).isEqualTo(1);
        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(stock()).isEqualTo(12);
        verify(gateway, times(1)).paymentStatus(attemptId);
    }

    private org.springframework.test.web.servlet.ResultActions pay(
            MockHttpSession session, UUID orderId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                .session(session)
                .with(CsrfCookie.validWithSession(session.getId()))
                .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private UUID placeOrder(Member member) throws Exception {
        UUID addressId = createAddress(member.session());
        mockMvc.perform(put("/api/v1/cart/items/" + FORMAT)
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
                                  "recipientName": "Reconciliation Recipient",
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
        String username = "paymentreconcile" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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

    private UUID attemptId(UUID orderId) {
        return jdbc.queryForObject("SELECT id FROM payment_attempt WHERE order_id = ?", UUID.class, orderId);
    }

    private int attemptCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_attempt WHERE order_id = ?", Integer.class, orderId);
    }

    private String attemptStatus(UUID attemptId) {
        return jdbc.queryForObject("SELECT status FROM payment_attempt WHERE id = ?", String.class, attemptId);
    }

    private String submissionStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM payment_submission WHERE order_id = ?", String.class, orderId);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private int refundCount(UUID attemptId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_refund WHERE payment_id = ?", Integer.class, attemptId);
    }

    private String refundStatus(UUID attemptId) {
        return jdbc.queryForObject("SELECT status FROM payment_refund WHERE payment_id = ?", String.class, attemptId);
    }

    private int stock() {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK);
    }

    private record Member(String username, MockHttpSession session) {}
}
