package com.bookworm.cart;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

@SpringBootTest(classes = BookWormApplication.class, properties = {
    "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
    "BOOKWORM_DB_USER=bookworm_app", "BOOKWORM_DB_PASSWORD=test-password"
})
@AutoConfigureMockMvc
class CartPointsIntegrationTest extends DatabaseBackedTest {

    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final AtomicInteger PEERS = new AtomicInteger();
    private static final OpenApiInteractionValidator CONTRACT = OpenApiInteractionValidator.createForSpecificationUrl(
            Path.of("..", "api", "openapi.yaml").toAbsolutePath().normalize().toUri().toString()).build();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void pointsPreviewCanBeSelectedAndClearedWithoutDebitOrRedemption() throws Exception {
        MemberSession memberAccount = member();
        MockHttpSession member = memberAccount.session();
        UUID memberId = memberId(memberAccount);
        jdbc.update("INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 10)", memberId);
        jdbc.update("UPDATE book_format SET price_amount = 149 WHERE id = ?", EBOOK);
        jdbc.update("UPDATE book_format SET price_amount = 359 WHERE id = ?", PAPERBACK);
        setItem(member, EBOOK);
        setItem(member, PAPERBACK);
        var coupon = coupon("100");
        mvc.perform(put("/api/v1/cart/coupon").session(member).with(CsrfCookie.validWithSession(member.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + coupon + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.payable.amount").value(470));

        setPoints(member, "10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.pointsEligible").value(true))
                .andExpect(jsonPath("$.availablePoints").value(10))
                .andExpect(jsonPath("$.totals.pointsValue.amount").value(10))
                .andExpect(jsonPath("$.totals.payable.amount").value(460))
                .andExpect(openApi().isValid(CONTRACT));
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(jsonPath("$.totals.payable.amount").value(460))
                .andExpect(jsonPath("$.availablePoints").value(10));

        assertThat(jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM coupon_redemption", Long.class)).isZero();

        mvc.perform(delete("/api/v1/cart/points").session(member).with(CsrfCookie.validWithSession(member.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(0))
                .andExpect(jsonPath("$.pointsEligible").doesNotExist())
                .andExpect(jsonPath("$.totals.payable.amount").value(470));
    }

    @Test
    void selectionAbovePostCouponPayableIsRejectedEvenWithSufficientBalance() throws Exception {
        MemberSession memberAccount = member();
        MockHttpSession member = memberAccount.session();
        UUID memberId = memberId(memberAccount);
        jdbc.update("INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 500)", memberId);
        jdbc.update("UPDATE book_format SET price_amount = 149 WHERE id = ?", EBOOK);
        jdbc.update("UPDATE book_format SET price_amount = 359 WHERE id = ?", PAPERBACK);
        setItem(member, EBOOK);
        setItem(member, PAPERBACK);
        UUID coupon = coupon("100");
        mvc.perform(put("/api/v1/cart/coupon").session(member).with(CsrfCookie.validWithSession(member.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + coupon + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.payable.amount").value(470));
        setPoints(member, "10").andExpect(status().isOk());

        setPoints(member, "471").andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.availablePoints").value(500))
                .andExpect(jsonPath("$.totals.payable.amount").value(460));
    }

    @Test
    void invalidSelectionDoesNotReplacePreviousAndStaleSelectionIsFlaggedAfterPriceChanges() throws Exception {
        MemberSession memberAccount = member();
        MockHttpSession member = memberAccount.session();
        UUID memberId = memberId(memberAccount);
        jdbc.update("INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 20)", memberId);
        jdbc.update("UPDATE book_format SET price_amount = 149 WHERE id = ?", EBOOK);
        setItem(member, EBOOK);
        setPoints(member, "10").andExpect(status().isOk());

        setPoints(member, "21").andExpect(problem(ErrorCode.VALIDATION_FAILED));
        setPoints(member, "150").andExpect(problem(ErrorCode.VALIDATION_FAILED));
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.totals.pointsValue.amount").value(10));

        jdbc.update("UPDATE book_format SET price_amount = 5 WHERE id = ?", EBOOK);
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.pointsEligible").value(false))
                .andExpect(jsonPath("$.totals.pointsValue.amount").value(0))
                .andExpect(jsonPath("$.totals.payable.amount").value(6))
                .andExpect(openApi().isValid(CONTRACT));

        mvc.perform(delete("/api/v1/cart/items/" + EBOOK).session(member).with(CsrfCookie.valid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.pointsEligible").value(false))
                .andExpect(jsonPath("$.totals.payable.amount").value(0));
        assertThat(jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId))
                .isEqualTo(20);
    }

    @Test
    void absentBalanceIsZeroAndGuestsCannotReadOrSetPoints() throws Exception {
        MemberSession memberAccount = member();
        MockHttpSession member = memberAccount.session();
        setItem(member, EBOOK);
        mvc.perform(get("/api/v1/cart").session(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availablePoints").value(0));
        setPoints(member, "1").andExpect(problem(ErrorCode.VALIDATION_FAILED));
        setPoints(new MockHttpSession(), "1").andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(delete("/api/v1/cart/points").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    void pointSelectionsRequireCsrf() throws Exception {
        MockHttpSession member = member().session();
        setItem(member, EBOOK);
        mvc.perform(put("/api/v1/cart/points").session(member).with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":1}"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mvc.perform(delete("/api/v1/cart/points").session(member).with(CsrfCookie.cookieOnly()))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mvc.perform(put("/api/v1/cart/points").session(member).with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":1.5}"))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));
    }

    private org.springframework.test.web.servlet.ResultActions setPoints(MockHttpSession member, String points) throws Exception {
        return mvc.perform(put("/api/v1/cart/points").session(member).with(CsrfCookie.validWithSession(member.getId()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"points\":" + points + "}"));
    }

    private void setItem(MockHttpSession member, UUID format) throws Exception {
        mvc.perform(put("/api/v1/cart/items/" + format).session(member).with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
    }

    private UUID coupon(String amount) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', ?, CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '1 day')
                """, id, id.toString().toUpperCase(java.util.Locale.ROOT), new java.math.BigDecimal(amount));
        return id;
    }

    private MemberSession member() throws Exception {
        String username = "points" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = "{\"username\":\"" + username + "\",\"password\":\"Points-Password-12345\"}";
        mvc.perform(post("/api/v1/members").with(CsrfCookie.valid()).with(request -> {
                    request.setRemoteAddr("203.0.113." + PEERS.incrementAndGet());
                    return request;
                }).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        var login = mvc.perform(post("/api/v1/auth/session").with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return new MemberSession(username, (MockHttpSession) login.getRequest().getSession(false));
    }

    private UUID memberId(MemberSession member) {
        return jdbc.queryForObject("SELECT id FROM member_account WHERE username = ?", UUID.class, member.username());
    }

    private record MemberSession(String username, MockHttpSession session) {}
}
