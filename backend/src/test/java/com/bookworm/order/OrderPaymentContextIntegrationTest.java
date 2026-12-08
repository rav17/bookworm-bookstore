package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.order.payment.OrderPaymentContext;
import com.bookworm.order.payment.OrderPaymentContext.Status;
import com.bookworm.order.payment.OrderPaymentContextService;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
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
class OrderPaymentContextIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final Instant PLACED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final String PASSWORD = "Order-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    private final AtomicReference<Instant> currentTime = new AtomicReference<>(PLACED_AT);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderPaymentContextService paymentContexts;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void resetClockAndInventory() {
        currentTime.set(PLACED_AT);
        org.mockito.Mockito.when(clock.instant()).thenAnswer(ignored -> currentTime.get());
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", FORMAT);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    @DisplayName("only the order owner can read an immutable payment context")
    void returnsOwnerCheckedImmutablePaymentContext() throws Exception {
        OrderFixture owner = placeOrder();
        Member otherMember = registerAndSignIn();

        OrderPaymentContext context = paymentContexts.getForPayment(owner.memberId(), owner.orderId());
        assertThat(context.orderId()).isEqualTo(owner.orderId());
        assertThat(context.memberId()).isEqualTo(owner.memberId());
        assertThat(context.status()).isEqualTo(Status.PENDING_PAYMENT);
        assertThat(context.payable()).isEqualByComparingTo(new BigDecimal("223.00"));
        assertThat(context.currency()).isEqualTo("INR");
        assertThat(context.items()).containsExactly(new OrderPaymentContext.Item(
                FORMAT, "The Lantern Archive", "EBOOK", "DIGITAL", 1,
                new BigDecimal("199.00"), new BigDecimal("199.00")));
        assertThatThrownBy(() -> context.items().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> paymentContexts.getForPayment(memberId(otherMember), owner.orderId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> paymentContexts.getForPayment(owner.memberId(), UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("the payment-context boundary expires an order at the exact cutoff and applies effects once")
    void expiresAtCutoffAndRestoresReservedStockOnce() throws Exception {
        OrderFixture fixture = placeOrder();
        currentTime.set(PLACED_AT.plus(Duration.ofMinutes(15)));

        OrderPaymentContext first = paymentContexts.getForPayment(fixture.memberId(), fixture.orderId());
        OrderPaymentContext replay = paymentContexts.getForPayment(fixture.memberId(), fixture.orderId());

        assertThat(first.status()).isEqualTo(Status.EXPIRED);
        assertThat(replay.status()).isEqualTo(Status.EXPIRED);
        assertThat(orderStatus(fixture.orderId())).isEqualTo("EXPIRED");
        assertThat(stock()).isEqualTo(12);
        assertThat(statusHistoryCount(fixture.orderId())).isEqualTo(2);
    }

    private OrderFixture placeOrder() throws Exception {
        Member member = registerAndSignIn();
        UUID addressId = createAddress(member.session());
        mockMvc.perform(put("/api/v1/cart/items/" + FORMAT)
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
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
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orderId = UUID.fromString(JsonPath.read(placed.getResponse().getContentAsString(), "$.id"));
        return new OrderFixture(memberId(member), orderId);
    }

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Payment Context Recipient",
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
        String username = "paymentctx" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return new Member(username, (MockHttpSession) login.getRequest().getSession(false));
    }

    private UUID memberId(Member member) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, member.username());
    }

    private int stock() {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK);
    }

    private int statusHistoryCount(UUID orderId) {
        return jdbc.queryForObject("SELECT count(*) FROM order_status_history WHERE order_id = ?", Integer.class, orderId);
    }

    private String orderStatus(UUID orderId) {
        return jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
    }

    private record Member(String username, MockHttpSession session) {}

    private record OrderFixture(UUID memberId, UUID orderId) {}
}
