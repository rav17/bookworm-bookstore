package com.bookworm.cart;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(classes = BookWormApplication.class, properties = {
    "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
    "BOOKWORM_DB_USER=bookworm_app", "BOOKWORM_DB_PASSWORD=test-password"
})
@AutoConfigureMockMvc
class CartCouponIntegrationTest extends DatabaseBackedTest {

    private static final String EBOOK = "60000000-0000-0000-0000-000000000001";
    private static final String PAPERBACK = "60000000-0000-0000-0000-000000000002";
    private static final AtomicInteger PEERS = new AtomicInteger();
    private static final OpenApiInteractionValidator CONTRACT = OpenApiInteractionValidator.createForSpecificationUrl(
            Path.of("..", "api", "openapi.yaml").toAbsolutePath().normalize().toUri().toString()).build();
    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void previewsReplacesAndClearsWithoutRedemptionAndReconcilesTo470() throws Exception {
        MockHttpSession member = member();
        jdbc.update("UPDATE book_format SET price_amount = 149 WHERE id = ?", UUID.fromString(EBOOK));
        jdbc.update("UPDATE book_format SET price_amount = 359 WHERE id = ?", UUID.fromString(PAPERBACK));
        setItem(member, EBOOK);
        setItem(member, PAPERBACK);
        String fixed = coupon("FIXED", "100", null);
        String percent = coupon("PERCENT", null, "10");
        apply(member, " " + fixed.toLowerCase(java.util.Locale.ROOT) + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponEligible").value(true))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(508))
                .andExpect(jsonPath("$.totals.tax.amount").value(62))
                .andExpect(jsonPath("$.totals.delivery.amount").value(0))
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(100))
                .andExpect(jsonPath("$.totals.payable.amount").value(470))
                .andExpect(openApi().isValid(CONTRACT));
        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/api/v1/cart").session(member))
                    .andExpect(jsonPath("$.totals.payable.amount").value(470))
                    .andExpect(openApi().isValid(CONTRACT));
        }
        apply(member, percent).andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(50.80));
        mvc.perform(delete("/api/v1/cart/coupon").session(member).with(CsrfCookie.validWithSession(member.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponCode").doesNotExist())
                .andExpect(jsonPath("$.couponEligible").doesNotExist())
                .andExpect(jsonPath("$.totals.payable.amount").value(570))
                .andExpect(openApi().isValid(CONTRACT));
        mvc.perform(delete("/api/v1/cart/items/" + PAPERBACK).session(member).with(CsrfCookie.valid()))
                .andExpect(status().isOk());
        jdbc.update("UPDATE book_format SET price_amount = 149.95 WHERE id = ?", UUID.fromString(EBOOK));
        apply(member, percent).andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(15.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(152.95))
                .andExpect(openApi().isValid(CONTRACT));
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM coupon_redemption
                WHERE coupon_id IN (SELECT id FROM coupon_offer WHERE code IN (?, ?))
                """, Long.class, fixed, percent)).isZero();
    }

    @Test
    void invalidReplacementsPreserveSelectionAndFailureLimitIsMemberScoped() throws Exception {
        MockHttpSession member = member();
        setItem(member, EBOOK);
        String valid = coupon("FIXED", "10", null);
        apply(member, valid).andExpect(status().isOk());
        String expired = coupon("FIXED", "1", null);
        jdbc.update("UPDATE coupon_offer SET starts_at = CURRENT_TIMESTAMP - INTERVAL '2 days', ends_at = CURRENT_TIMESTAMP - INTERVAL '1 day' WHERE code = ?", expired);
        String redeemed = coupon("FIXED", "1", null);
        jdbc.update("""
                INSERT INTO coupon_redemption (coupon_id, member_id)
                SELECT o.id, c.member_id FROM coupon_offer o CROSS JOIN cart c WHERE o.code = ? AND c.coupon_id =
                    (SELECT id FROM coupon_offer WHERE code = ?)
                """, redeemed, valid);
        for (String invalid : new String[] {"UNKNOWN", expired, redeemed, "UNKNOWN", "UNKNOWN"}) {
            apply(member, invalid).andExpect(problem(ErrorCode.VALIDATION_FAILED));
        }
        apply(member, valid).andExpect(problem(ErrorCode.TOO_MANY_REQUESTS))
                .andExpect(header().exists("Retry-After"))
                .andExpect(openApi().isValid(CONTRACT));
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(jsonPath("$.couponCode").value(valid))
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(10));
        apply(member(), valid).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/cart/coupon").session(member).with(CsrfCookie.valid()))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM coupon_redemption WHERE coupon_id = (SELECT id FROM coupon_offer WHERE code = ?)",
                Long.class, valid)).isZero();
    }

    @Test
    void staleSelectionIsExplicitAndDoesNotBlockItemRemoval() throws Exception {
        MockHttpSession member = member();
        setItem(member, EBOOK);
        String code = coupon("FIXED", "10", null);
        apply(member, code).andExpect(status().isOk());
        jdbc.update("UPDATE coupon_offer SET enabled = false WHERE code = ?", code);
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponCode").value(code))
                .andExpect(jsonPath("$.couponEligible").value(false))
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(0))
                .andExpect(openApi().isValid(CONTRACT));
        mvc.perform(delete("/api/v1/cart/items/" + EBOOK).session(member).with(CsrfCookie.valid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.payable.amount").value(0));
    }

    @Test
    void guestAndMissingCsrfRequestsCannotSelectOrClearCoupons() throws Exception {
        apply(new MockHttpSession(), "GUESS").andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(delete("/api/v1/cart/coupon").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        MockHttpSession member = member();
        mvc.perform(put("/api/v1/cart/coupon").session(member).with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"GUESS\"}"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mvc.perform(delete("/api/v1/cart/coupon").session(member).with(CsrfCookie.cookieOnly()))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    private ResultActions apply(MockHttpSession member, String code) throws Exception {
        return mvc.perform(put("/api/v1/cart/coupon").session(member).with(CsrfCookie.validWithSession(member.getId()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));
    }

    private void setItem(MockHttpSession member, String format) throws Exception {
        mvc.perform(put("/api/v1/cart/items/" + format).session(member).with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
    }

    private String coupon(String kind, String fixed, String percent) {
        String code = UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT);
        jdbc.update("""
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, percentage, starts_at, ends_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '1 day')
                """, UUID.randomUUID(), code, kind,
                fixed == null ? null : new java.math.BigDecimal(fixed),
                percent == null ? null : new java.math.BigDecimal(percent));
        return code;
    }

    private MockHttpSession member() throws Exception {
        String username = "coupon" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = "{\"username\":\"" + username + "\",\"password\":\"Coupon-Password-12345\"}";
        mvc.perform(post("/api/v1/members").with(CsrfCookie.valid()).with(request -> {
                    request.setRemoteAddr("203.0.113." + PEERS.incrementAndGet());
                    return request;
                }).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        var login = mvc.perform(post("/api/v1/auth/session").with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }
}
