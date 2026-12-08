package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.PaymentRequest;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.payment.adapter.mock.MockPaymentGateway;
import com.bookworm.payment.service.PaymentApplicationService;
import com.bookworm.platform.error.PaymentInProgressException;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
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
class PaymentConcurrencyIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final String PASSWORD = "Payment-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    private volatile GatewayHold gatewayHold;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PaymentApplicationService payments;

    @MockitoSpyBean
    private MockPaymentGateway gateway;

    @BeforeEach
    void prepareSeededOfferAndGatewayHold() {
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);

        doAnswer(invocation -> {
                    GatewayHold hold = gatewayHold;
                    if (hold != null) {
                        hold.pause();
                    }
                    return invocation.callRealMethod();
                })
                .when(gateway)
                .charge(any());
    }

    @Test
    @DisplayName("a same-key in-flight request replays neither a second submission nor a second charge")
    void sameKeyConcurrentRequestReturnsPaymentInProgress() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        UUID memberId = memberId(owner.username());
        String key = quotedKey();
        GatewayHold hold = new GatewayHold();
        gatewayHold = hold;

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<CallResult> originalFuture = executor.submit(paymentCall(memberId, orderId, key));
            assertThat(hold.entered.await(10, TimeUnit.SECONDS)).isTrue();
            CallResult concurrent = paymentCall(memberId, orderId, key).call();
            assertThat(concurrent.failure()).isInstanceOf(PaymentInProgressException.class);
            hold.release.countDown();
            CallResult original = originalFuture.get(10, TimeUnit.SECONDS);

            assertThat(original.failure()).isNull();
            assertThat(original.result().getStatus()).isEqualTo(PaymentResult.StatusEnum.SUCCEEDED);
            assertThat(submissionCount(orderId)).isEqualTo(1);
            assertThat(attemptCount(orderId)).isEqualTo(1);
            assertThat(orderStatus(orderId)).isEqualTo("CONFIRMED");
            verify(gateway, times(1)).charge(ArgumentMatchers.any());
        } finally {
            hold.release.countDown();
            gatewayHold = null;
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("concurrent distinct-key payment attempts cannot capture an order twice")
    void distinctKeyConcurrentAttemptReturnsPaymentInProgress() throws Exception {
        Member owner = registerAndSignIn();
        UUID orderId = placeOrder(owner);
        UUID memberId = memberId(owner.username());
        GatewayHold hold = new GatewayHold();
        gatewayHold = hold;

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<CallResult> originalFuture = executor.submit(paymentCall(memberId, orderId, quotedKey()));
            assertThat(hold.entered.await(10, TimeUnit.SECONDS)).isTrue();
            CallResult concurrent = paymentCall(memberId, orderId, quotedKey()).call();
            assertThat(concurrent.failure()).isInstanceOf(PaymentInProgressException.class);
            hold.release.countDown();
            CallResult original = originalFuture.get(10, TimeUnit.SECONDS);

            assertThat(original.failure()).isNull();
            assertThat(original.result().getStatus()).isEqualTo(PaymentResult.StatusEnum.SUCCEEDED);
            assertThat(submissionCount(orderId)).isEqualTo(1);
            assertThat(attemptCount(orderId)).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM payment_attempt WHERE order_id = ? AND status = 'CAPTURED'",
                            Integer.class,
                            orderId))
                    .isEqualTo(1);
            assertThat(orderStatus(orderId)).isEqualTo("CONFIRMED");
            verify(gateway, times(1)).charge(ArgumentMatchers.any());
        } finally {
            hold.release.countDown();
            gatewayHold = null;
            executor.shutdownNow();
        }
    }

    private Callable<CallResult> paymentCall(UUID memberId, UUID orderId, String key) {
        return () -> {
            try {
                PaymentResult result = payments.pay(
                        memberId,
                        orderId,
                        key,
                        new PaymentRequest()
                                .method(PaymentRequest.MethodEnum.CREDIT_CARD)
                                .token("tok_success"));
                return new CallResult(result, null);
            } catch (RuntimeException failure) {
                return new CallResult(null, failure);
            }
        };
    }

    private String quotedKey() {
        return "\"" + UUID.randomUUID() + "\"";
    }

    private int submissionCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_submission WHERE order_id = ?", Integer.class, orderId);
    }

    private int attemptCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_attempt WHERE order_id = ?", Integer.class, orderId);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private UUID memberId(String username) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, username);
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
                        .header("Idempotency-Key", quotedKey())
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
                                  "recipientName": "Concurrency Recipient",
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
        String username = "paymentrace" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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

    private record Member(String username, MockHttpSession session) {}

    private record CallResult(PaymentResult result, RuntimeException failure) {}

    private static final class GatewayHold {

        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        void pause() {
            entered.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The test did not release the payment gateway call");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("The payment gateway wait was interrupted", interrupted);
            }
        }
    }
}
