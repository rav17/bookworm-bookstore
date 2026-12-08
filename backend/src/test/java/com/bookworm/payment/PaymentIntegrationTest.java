package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.payment.adapter.mock.MockPaymentGateway;
import com.bookworm.payment.gateway.PaymentGatewayResult;
import com.bookworm.payment.model.PaymentAttemptStatus;
import com.bookworm.payment.service.PaymentFinalizationService;
import com.bookworm.payment.service.PaymentReconciliationService;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
@ExtendWith(OutputCaptureExtension.class)
class PaymentIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final String PASSWORD = "Payment-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentFinalizationService finalization;

    @MockitoSpyBean
    private MockPaymentGateway gateway;

    @BeforeEach
    void resetSeededOffer() {
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    @DisplayName("a successful payment uses the recorded order amount and replays without another gateway call")
    void paysAndReplaysOriginalAttempt(CapturedOutput output) throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        String key = "\"" + UUID.randomUUID() + "\"";

        MvcResult success = pay(owner.session(), orderId, key, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.amount").value(223))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.order.items.length()").value(1))
                .andReturn();
        pay(owner.session(), orderId, key, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_declined\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        UUID secondOrderId = placeOrder(owner);
        pay(owner.session(), secondOrderId, key, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\"}")
                .andExpect(status().isUnprocessableEntity());
        pay(owner.session(), orderId, key, "{\"method\":\"DEBIT_CARD\",\"token\":\"tok_declined\"}")
                .andExpect(status().isUnprocessableEntity());
        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\"}")
                .andExpect(status().isConflict());

        assertThat(success.getResponse().getContentAsString()).doesNotContain("tok_success");
        assertThat(output.getAll()).doesNotContain("tok_success", "tok_declined");
        assertThat(orderStatus(orderId)).isEqualTo("CONFIRMED");
        assertThat(submissionCount(orderId)).isEqualTo(1);
        assertThat(attemptCount(orderId)).isEqualTo(1);
        assertThat(submissionCount(secondOrderId)).isZero();
        assertThat(attemptCount(secondOrderId)).isZero();
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = current_schema()
                          AND table_name IN ('payment_submission', 'payment_attempt', 'payment_refund')
                          AND column_name ILIKE '%token%'
                        """,
                        Integer.class))
                .isZero();
        verify(gateway).charge(org.mockito.ArgumentMatchers.argThat(request ->
                request.amount().intValueExact() == 223 && request.token().equals("tok_success")));
    }

    @Test
    @DisplayName("zero-payable orders confirm without payment attempt or gateway call")
    void confirmsZeroPayableWithoutGateway() throws Exception {
        jdbc.update("UPDATE book_format SET price_amount = 0 WHERE id = ?", FORMAT);
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);

        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", "{\"method\":\"UPI\",\"token\":\"tok_success\"}")
                .andExpect(status().isBadRequest());
        assertThat(submissionCount(orderId)).isZero();
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .session(owner.session())
                        .with(CsrfCookie.validWithSession(owner.session().getId()))
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_REQUIRED"))
                .andExpect(jsonPath("$.amount").value(0))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

        assertThat(submissionCount(orderId)).isEqualTo(1);
        assertThat(attemptCount(orderId)).isZero();
        verify(gateway, never()).charge(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("malformed instructions and client-controlled payment fields are rejected before submission")
    void rejectsMalformedInstructionsAndClientControlledFields() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);

        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", null)
                .andExpect(status().isBadRequest());
        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", "{\"token\":\"tok_success\"}")
                .andExpect(status().isBadRequest());
        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", "{\"method\":\"CREDIT_CARD\",\"token\":\"123\"}")
                .andExpect(status().isBadRequest());
        MvcResult rawPan = pay(
                        owner.session(),
                        orderId,
                        "\"" + UUID.randomUUID() + "\"",
                        "{\"method\":\"CREDIT_CARD\",\"token\":\"4111 1111 1111 1111\"}")
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(rawPan.getResponse().getContentAsString()).doesNotContain("4111 1111 1111 1111");
        pay(
                        owner.session(),
                        orderId,
                        "\"" + UUID.randomUUID() + "\"",
                        "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\",\"amount\":0,\"currency\":\"USD\",\"owner\":\"other\",\"status\":\"SUCCEEDED\"}")
                .andExpect(status().isBadRequest());

        assertThat(submissionCount(orderId)).isZero();
        assertThat(attemptCount(orderId)).isZero();
        verify(gateway, never()).charge(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("a gateway processing result remains pending and is returned with HTTP 202")
    void returnsAcceptedForProcessingPayment() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        String key = "\"" + UUID.randomUUID() + "\"";

        pay(owner.session(), orderId, key, "{\"method\":\"UPI\",\"token\":\"tok_processing\"}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.order.status").value("PENDING_PAYMENT"));
        pay(owner.session(), orderId, key, "{\"method\":\"UPI\",\"token\":\"tok_success\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_IN_PROGRESS"));

        assertThat(orderStatus(orderId)).isEqualTo("PENDING_PAYMENT");
        assertThat(submissionCount(orderId)).isEqualTo(1);
        assertThat(attemptCount(orderId)).isEqualTo(1);
    }

    @Test
    @DisplayName("a definitive decline remains replayable and a new key can retry the pending order")
    void retriesDeclineOnlyWithANewKey() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        String declinedKey = "\"" + UUID.randomUUID() + "\"";

        pay(owner.session(), orderId, declinedKey, "{\"method\":\"UPI\",\"token\":\"tok_declined\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.order.status").value("PENDING_PAYMENT"));
        pay(owner.session(), orderId, declinedKey, "{\"method\":\"UPI\",\"token\":\"tok_success\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));
        pay(owner.session(), orderId, "\"" + UUID.randomUUID() + "\"", "{\"method\":\"UPI\",\"token\":\"tok_success\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

        assertThat(orderStatus(orderId)).isEqualTo("CONFIRMED");
        assertThat(submissionCount(orderId)).isEqualTo(2);
        assertThat(attemptCount(orderId)).isEqualTo(2);
        verify(gateway, org.mockito.Mockito.times(2)).charge(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("a late captured payment is durably compensated once without reopening its expired order")
    void compensatesLateCaptureExactlyOnce() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        String key = "\"" + UUID.randomUUID() + "\"";

        pay(owner.session(), orderId, key, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_timeout_after_capture\"}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        jdbc.update(
                """
                UPDATE customer_order
                SET placed_at = TIMESTAMPTZ '2020-01-01 00:00:00+00',
                    expires_at = TIMESTAMPTZ '2020-01-01 00:15:00+00'
                WHERE id = ?
                """,
                orderId);

        assertThat(reconciliation.reconcilePending(10)).isGreaterThanOrEqualTo(1);

        UUID paymentId = jdbc.queryForObject(
                "SELECT id FROM payment_attempt WHERE order_id = ?", UUID.class, orderId);
        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(submissionStatus(orderId)).isEqualTo("COMPENSATION_PENDING");
        assertThat(jdbc.queryForObject(
                        "SELECT status FROM payment_attempt WHERE id = ?", String.class, paymentId))
                .isEqualTo("CAPTURED");
        assertThat(refundCount(paymentId)).isEqualTo(1);
        assertThat(refundStatus(paymentId)).isEqualTo("PROCESSING");
        assertThat(finalization
                        .applyReconciledGatewayOutcome(
                                paymentId,
                                new PaymentGatewayResult(PaymentAttemptStatus.CAPTURED, paymentId.toString()))
                        .getStatus())
                .isEqualTo(com.bookworm.contract.model.PaymentResult.StatusEnum.COMPENSATION_PENDING);
        assertThat(refundCount(paymentId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK))
                .isEqualTo(12);

        assertThat(reconciliation.reconcilePending(10)).isGreaterThanOrEqualTo(1);
        assertThat(submissionStatus(orderId)).isEqualTo("COMPENSATED");
        assertThat(refundStatus(paymentId)).isEqualTo("SUCCEEDED");
        assertThat(refundCount(paymentId)).isEqualTo(1);
        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK))
                .isEqualTo(12);
        reconciliation.reconcilePending(10);
        assertThat(submissionStatus(orderId)).isEqualTo("COMPENSATED");
        assertThat(refundCount(paymentId)).isEqualTo(1);
    }

    @Test
    @DisplayName("authentication, CSRF, and order ownership are checked before payment submission")
    void rejectsUnauthenticatedCsrfAndForeignOrderRequests() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        String key = "\"" + UUID.randomUUID() + "\"";
        String body = "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\"}";

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .with(CsrfCookie.valid())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .session(owner.session())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        Member other = registerAndSignIn();
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .session(other.session())
                        .with(CsrfCookie.validWithSession(other.session().getId()))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());

        assertThat(submissionCount(orderId)).isZero();
        assertThat(attemptCount(orderId)).isZero();
        verify(gateway, never()).charge(org.mockito.ArgumentMatchers.any());
    }

    private org.springframework.test.web.servlet.ResultActions pay(
            MockHttpSession session, UUID orderId, String key, String body) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/orders/" + orderId + "/payments")
                .session(session)
                .with(CsrfCookie.validWithSession(session.getId()))
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            request.content(body);
        }
        return mockMvc.perform(request);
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
                                  "recipientName": "Payment Recipient",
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
        String username = "payment" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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

    private int submissionCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_submission WHERE order_id = ?", Integer.class, orderId);
    }

    private int attemptCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_attempt WHERE order_id = ?", Integer.class, orderId);
    }

    private String submissionStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM payment_submission WHERE order_id = ?", String.class, orderId);
    }

    private int refundCount(UUID paymentId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_refund WHERE payment_id = ?", Integer.class, paymentId);
    }

    private String refundStatus(UUID paymentId) {
        return jdbc.queryForObject("SELECT status FROM payment_refund WHERE payment_id = ?", String.class, paymentId);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private record Member(String username, MockHttpSession session) {}
}
