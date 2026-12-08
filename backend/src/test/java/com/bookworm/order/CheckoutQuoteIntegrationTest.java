package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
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
class CheckoutQuoteIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Quote-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetOffers() {
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK);
    }

    @Test
    @DisplayName("the same sorted server snapshot has a stable token and quote reads consume no state")
    void repeatedQuoteIsStableAndNonConsuming() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        setQuantity(member.session(), PAPERBACK, 1);
        setQuantity(member.session(), EBOOK, 1);
        UUID couponId = createCoupon();
        applyCoupon(member.session(), couponId);
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 10)",
                memberId);
        setPoints(member.session(), 5);
        State before = state(memberId);

        String firstToken = quote(member.session(), addressId)
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String secondToken = quote(member.session(), addressId)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(token(secondToken)).isEqualTo(token(firstToken));
        assertThat(state(memberId)).isEqualTo(before);

        removeItem(member.session(), EBOOK);
        removeItem(member.session(), PAPERBACK);
        setQuantity(member.session(), EBOOK, 1);
        setQuantity(member.session(), PAPERBACK, 1);
        String reordered = quote(member.session(), addressId)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(token(reordered)).isEqualTo(token(firstToken));
    }

    @Test
    @DisplayName("the review token changes when member, basket, price, benefit, or address terms change")
    void tokenChangesWithServerDerivedTerms() throws Exception {
        Member first = registerAndSignIn();
        UUID firstAddress = createAddress(first.session());
        setQuantity(first.session(), EBOOK, 1);
        String initial = token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());

        setQuantity(first.session(), PAPERBACK, 1);
        String changedBasket =
                token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedBasket).isNotEqualTo(initial);

        jdbc.update("UPDATE book_format SET price_amount = 250 WHERE id = ?", EBOOK);
        String changedPrice =
                token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedPrice).isNotEqualTo(changedBasket);

        UUID couponId = createCoupon();
        applyCoupon(first.session(), couponId);
        String changedCoupon =
                token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedCoupon).isNotEqualTo(changedPrice);

        UUID firstMemberId = memberId(first);
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 10)",
                firstMemberId);
        setPoints(first.session(), 2);
        String changedPoints =
                token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedPoints).isNotEqualTo(changedCoupon);

        jdbc.update("UPDATE member_address SET locality = 'Updated City' WHERE id = ?", firstAddress);
        String changedAddress =
                token(quote(first.session(), firstAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedAddress).isNotEqualTo(changedPoints);
        jdbc.update("UPDATE member_address SET locality = 'Example City' WHERE id = ?", firstAddress);

        Member second = registerAndSignIn();
        UUID secondAddress = createAddress(second.session());
        setQuantity(second.session(), EBOOK, 1);
        setQuantity(second.session(), PAPERBACK, 1);
        applyCoupon(second.session(), couponId);
        UUID secondMemberId = memberId(second);
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 10)",
                secondMemberId);
        setPoints(second.session(), 2);
        String changedMember =
                token(quote(second.session(), secondAddress).andReturn().getResponse().getContentAsString());
        assertThat(changedMember).isNotEqualTo(changedAddress);
    }

    private org.springframework.test.web.servlet.ResultActions quote(MockHttpSession session, UUID addressId)
            throws Exception {
        return mockMvc.perform(get("/api/v1/checkout/quote")
                .session(session)
                .param("addressId", addressId.toString()));
    }

    private void setQuantity(MockHttpSession session, UUID formatId, long quantity) throws Exception {
        mockMvc.perform(put("/api/v1/cart/items/" + formatId)
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
    }

    private void removeItem(MockHttpSession session, UUID formatId) throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/v1/cart/items/" + formatId)
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId())))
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

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Quote Recipient",
                                  "contactPhone": "+1-555-0100",
                                  "addressLine1": "1 Main Street",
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

    private UUID createCoupon() {
        UUID id = UUID.randomUUID();
        String code = id.toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        jdbc.update(
                """
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', 10, CURRENT_TIMESTAMP - INTERVAL '1 day',
                        CURRENT_TIMESTAMP + INTERVAL '1 day')
                """,
                id,
                code);
        return id;
    }

    private Member registerAndSignIn() throws Exception {
        String username = "quote" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

    private State state(UUID memberId) {
        return new State(
                jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK),
                jdbc.queryForObject(
                        "SELECT available_points FROM gift_points_balance WHERE member_id = ?",
                        Long.class,
                        memberId),
                jdbc.queryForObject(
                        "SELECT count(*) FROM coupon_redemption WHERE member_id = ?", Long.class, memberId),
                jdbc.queryForObject(
                        "SELECT count(*) FROM customer_order WHERE member_id = ?", Long.class, memberId),
                jdbc.queryForObject("SELECT version FROM cart WHERE member_id = ?", Long.class, memberId),
                jdbc.queryForObject(
                        "SELECT points_selected FROM cart WHERE member_id = ?", Long.class, memberId),
                jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM cart_line line
                        JOIN cart ON cart.id = line.cart_id
                        WHERE cart.member_id = ?
                        """,
                        Long.class,
                        memberId));
    }

    private static String token(String body) {
        return JsonPath.read(body, "$.reviewToken");
    }

    private record Member(String username, MockHttpSession session) {}

    private record State(
            int stock,
            Long points,
            Long redemptions,
            Long orders,
            Long cartVersion,
            Long pointsSelected,
            Long cartLineCount) {}
}
