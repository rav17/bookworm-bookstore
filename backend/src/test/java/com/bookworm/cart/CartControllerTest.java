package com.bookworm.cart;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.model.CartSelection;
import com.bookworm.cart.model.CartSnapshot;
import com.bookworm.cart.service.CartPricingService;
import com.bookworm.cart.service.CartQuote;
import com.bookworm.cart.service.CartService;
import com.bookworm.cart.web.CartController;
import com.bookworm.cart.web.CartResponseMapper;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.platform.error.TooManyRequestsException;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** The real cart controller and mapper over a stubbed service, so request binding is verified without a database. */
@WebSliceSettings
@WebMvcTest(CartController.class)
@Import({SecurityConfig.class, CorrelationIdConfig.class, CartResponseMapper.class})
class CartControllerTest {

    private static final Path CONTRACT = Path.of("..", "api", "openapi.yaml");
    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final String ITEM_PATH = "/api/v1/cart/items/" + PAPERBACK;

    private static OpenApiInteractionValidator validator;

    private final CartPricingService pricing = new CartPricingService(new CartPricingProperties(
            new BigDecimal("0.122"), new BigDecimal("40.00"), new BigDecimal("499.00"), 5, 900));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CartService carts;

    @BeforeAll
    static void loadContract() {
        validator = OpenApiInteractionValidator.createForSpecificationUrl(
                        CONTRACT.toAbsolutePath().normalize().toUri().toString())
                .build();
    }

    @Test
    @DisplayName("a guest read returns a contract-valid zero cart without creating a session")
    void guestReadReturnsZeroCartWithoutSession() throws Exception {
        when(carts.getCart(isNull())).thenReturn(quote(List.of(), Map.of()));

        MvcResult result = mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.totals.payable.amount").value(0))
                .andExpect(openApi().isValid(validator))
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    @DisplayName("PUT passes the desired final quantity and returns server-priced lines and totals")
    void putSetsDesiredQuantityAndReturnsServerTotals() throws Exception {
        CartOfferData offer = new CartOfferData(BOOK, PAPERBACK, "PAPERBACK", new BigDecimal("254.00"), "INR", 12, true);
        when(carts.setQuantity(any(HttpSession.class), eq(PAPERBACK), eq(2L)))
                .thenReturn(quote(List.of(new CartSelection(PAPERBACK, 2)), Map.of(PAPERBACK, offer)));

        mockMvc.perform(put(ITEM_PATH)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].lineTotal.amount").value(508.00))
                .andExpect(jsonPath("$.totals.tax.amount").value(62.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(570.00))
                .andExpect(openApi().isValid(validator));

        verify(carts).setQuantity(any(HttpSession.class), eq(PAPERBACK), eq(2L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"quantity\":1.5}", "{\"quantity\":9223372036854775808}"})
    @DisplayName("a non-whole or out-of-range quantity is malformed and never reaches the cart")
    void rejectsNonWholeQuantities(String body) throws Exception {
        mockMvc.perform(put(ITEM_PATH)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        verify(carts, never()).setQuantity(any(), any(), anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"quantity\":0}", "{}"})
    @DisplayName("a missing or nonpositive quantity fails validation and never reaches the cart")
    void rejectsMissingOrNonpositiveQuantities(String body) throws Exception {
        mockMvc.perform(put(ITEM_PATH)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));

        verify(carts, never()).setQuantity(any(), any(), anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"quantity\":1,\"unitPrice\":{\"amount\":1.00,\"currency\":\"INR\"}}",
        "{\"quantity\":1,\"totals\":{\"payable\":{\"amount\":0,\"currency\":\"INR\"}}}",
        "{\"quantity\":1,\"memberId\":\"70000000-0000-0000-0000-000000000001\"}",
        "{\"quantity\":1,\"availableQuantity\":999}"
    })
    @DisplayName("client-supplied price, total, owner, or stock fields are rejected before the cart changes")
    void rejectsClientAuthoritativeFields(String body) throws Exception {
        mockMvc.perform(put(ITEM_PATH)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        verify(carts, never()).setQuantity(any(), any(), anyLong());
    }

    @Test
    void couponRoutesMapEligibilityAndClearTheSelection() throws Exception {
        CartSnapshot snapshot = new CartSnapshot(List.of(), "SAVE", 0, null);
        when(carts.setCoupon("SAVE")).thenReturn(new CartQuote(
                snapshot, pricing.calculate(List.of(), Map.of(), BigDecimal.ZERO, 0), true));
        when(carts.getCart(any())).thenReturn(new CartQuote(
                snapshot, pricing.calculate(List.of(), Map.of(), BigDecimal.ZERO, 0), false));
        when(carts.clearCoupon()).thenReturn(quote(List.of(), Map.of()));
        mockMvc.perform(put("/api/v1/cart/coupon").with(user("member")).with(CsrfCookie.validWithSession("test-session"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"SAVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponEligible").value(true))
                .andExpect(openApi().isValid(validator));
        mockMvc.perform(get("/api/v1/cart").with(user("member")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponCode").value("SAVE"))
                .andExpect(jsonPath("$.couponEligible").value(false))
                .andExpect(jsonPath("$.totals.couponDiscount.amount").value(0))
                .andExpect(openApi().isValid(validator));
        mockMvc.perform(delete("/api/v1/cart/coupon").with(user("member")).with(CsrfCookie.validWithSession("test-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couponEligible").doesNotExist())
                .andExpect(openApi().isValid(validator));
    }

    @Test
    void couponLimitReturnsSafeProblemWithRetryAfter() throws Exception {
        when(carts.setCoupon("GUESS")).thenThrow(new TooManyRequestsException(900));
        mockMvc.perform(put("/api/v1/cart/coupon").with(user("member")).with(CsrfCookie.validWithSession("test-session"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"GUESS\"}"))
                .andExpect(problem(ErrorCode.TOO_MANY_REQUESTS))
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(openApi().isValid(validator));
    }

    @Test
    void couponMutationsRequireAuthenticationAndCsrfBeforeCallingTheService() throws Exception {
        mockMvc.perform(put("/api/v1/cart/coupon").with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"SAVE\"}"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(delete("/api/v1/cart/coupon").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(put("/api/v1/cart/coupon").with(user("member")).with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"SAVE\"}"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(delete("/api/v1/cart/coupon").with(user("member")).with(CsrfCookie.cookieOnly()))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));

        verify(carts, never()).setCoupon(any());
        verify(carts, never()).clearCoupon();
    }

    @Test
    void pointsRoutesMapMemberBalanceAndEligibilityAndClearTheSelection() throws Exception {
        CartSnapshot selected = new CartSnapshot(List.of(), null, 10, 10L);
        when(carts.setPoints(10L)).thenReturn(new CartQuote(
                selected, pricing.calculate(List.of(), Map.of(), BigDecimal.ZERO, 0), null, true));
        when(carts.clearPoints()).thenReturn(quote(List.of(), Map.of()));

        mockMvc.perform(put("/api/v1/cart/points").with(user("member"))
                        .with(CsrfCookie.validWithSession("test-session"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(10))
                .andExpect(jsonPath("$.availablePoints").value(10))
                .andExpect(jsonPath("$.pointsEligible").value(true))
                .andExpect(openApi().isValid(validator));
        mockMvc.perform(delete("/api/v1/cart/points").with(user("member"))
                        .with(CsrfCookie.validWithSession("test-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsSelected").value(0))
                .andExpect(jsonPath("$.pointsEligible").doesNotExist())
                .andExpect(openApi().isValid(validator));

        verify(carts).setPoints(10L);
        verify(carts).clearPoints();
    }

    @Test
    void pointsMutationsRequireAuthenticationAndCsrfAndRejectFractions() throws Exception {
        mockMvc.perform(put("/api/v1/cart/points").with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":1}"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(delete("/api/v1/cart/points").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(put("/api/v1/cart/points").with(user("member")).with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":1}"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(delete("/api/v1/cart/points").with(user("member")).with(CsrfCookie.cookieOnly()))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(put("/api/v1/cart/points").with(user("member")).with(CsrfCookie.validWithSession("test-session"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"points\":1.5}"))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        verify(carts, never()).setPoints(any());
        verify(carts, never()).clearPoints();
    }

    private CartQuote quote(List<CartSelection> items, Map<UUID, CartOfferData> offers) {
        CartSnapshot snapshot = new CartSnapshot(items, null, 0, null);
        return new CartQuote(snapshot, pricing.calculate(items, offers, BigDecimal.ZERO, 0), null);
    }
}
