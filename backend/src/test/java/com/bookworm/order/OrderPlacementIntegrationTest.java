package com.bookworm.order;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.shipping.estimate-days-by-pin-prefix.110=3",
            "bookworm.shipping.estimate-days-by-pin-prefix.560=5"
        })
@AutoConfigureMockMvc
class OrderPlacementIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID BOOK_TWO = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final UUID EBOOK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID EBOOK_TWO = UUID.fromString("60000000-0000-0000-0000-000000000003");
    private static final UUID HARDCOVER_TWO = UUID.fromString("60000000-0000-0000-0000-000000000004");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Order-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetSeededOffers() {
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 199 WHERE id = ?", EBOOK_TWO);
        jdbc.update("UPDATE book_format SET price_amount = 699 WHERE id = ?", HARDCOVER_TWO);
        jdbc.update("UPDATE book_stock SET available_quantity = 12 WHERE book_id = ?", BOOK_ONE);
        jdbc.update("UPDATE book_stock SET available_quantity = 0 WHERE book_id = ?", BOOK_TWO);
    }

    @Test
    @DisplayName("a member places the exact reviewed INR 460 order and consumes effects once")
    void placesReviewedOrderAtomically() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        jdbc.update("UPDATE book_format SET price_amount = 149 WHERE id = ?", EBOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 359 WHERE id = ?", PAPERBACK_ONE);
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 10)",
                memberId);
        setQuantity(member.session(), EBOOK_ONE, 1);
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        UUID couponId = createCoupon("100");
        applyCoupon(member.session(), couponId);
        setPoints(member.session(), 10);

        String quote = quote(member.session(), addressId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totals.subtotal").value(508))
                .andExpect(jsonPath("$.totals.tax").value(62))
                .andExpect(jsonPath("$.totals.delivery").value(0))
                .andExpect(jsonPath("$.totals.couponDiscount").value(100))
                .andExpect(jsonPath("$.totals.pointsValue").value(10))
                .andExpect(jsonPath("$.totals.payable").value(460))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(stock(BOOK_ONE)).isEqualTo(12);
        assertThat(availablePoints(memberId)).isEqualTo(10);
        assertThat(redemptions(memberId)).isZero();
        assertThat(orderCount(memberId)).isZero();

        MvcResult placed = place(member.session(), body(token(quote), addressId), UUID.randomUUID().toString())
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.totals.subtotal").value(508))
                .andExpect(jsonPath("$.totals.tax").value(62))
                .andExpect(jsonPath("$.totals.couponDiscount").value(100))
                .andExpect(jsonPath("$.totals.pointsValue").value(10))
                .andExpect(jsonPath("$.totals.payable").value(460))
                .andExpect(jsonPath("$.deliveryAddress.recipientName").value("Order Recipient"))
                .andExpect(jsonPath("$.statusHistory.length()").value(1))
                .andReturn();
        UUID orderId = orderId(placed);

        assertThat(stock(BOOK_ONE)).isEqualTo(10);
        assertThat(availablePoints(memberId)).isZero();
        assertThat(redemptions(memberId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT order_id FROM coupon_redemption WHERE coupon_id = ? AND member_id = ?",
                        UUID.class,
                        couponId,
                        memberId))
                .isEqualTo(orderId);
        assertThat(orderCount(memberId)).isEqualTo(1);
        assertThat(cartLineCount(memberId)).isZero();
        assertThat(jdbc.queryForObject("SELECT coupon_id FROM cart WHERE member_id = ?", UUID.class, memberId))
                .isNull();
        assertThat(jdbc.queryForObject("SELECT points_selected FROM cart WHERE member_id = ?", Long.class, memberId))
                .isZero();
    }

    @Test
    @DisplayName("a physical quote binds the approximate estimate to the order snapshot without changing delivery tariff")
    void quoteEstimateIsFingerprintedAndSnapshottedOnPlacement() throws Exception {
        Member member = registerAndSignIn();
        UUID addressId = createAddress(member.session(), "110001", "IN");
        setQuantity(member.session(), PAPERBACK_ONE, 1);

        String firstQuote = quote(member.session(), addressId)
                .andExpect(jsonPath("$.deliveryEstimate.approximate").value(true))
                .andExpect(jsonPath("$.totals.delivery").value(40))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String firstToken = token(firstQuote);

        jdbc.update("UPDATE member_address SET postal_code = '560001' WHERE id = ?", addressId);
        String reviewedQuote = quote(member.session(), addressId)
                .andExpect(jsonPath("$.deliveryEstimate.approximate").value(true))
                .andExpect(jsonPath("$.totals.delivery").value(40))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(token(reviewedQuote)).isNotEqualTo(firstToken);
        String acceptedEstimate = JsonPath.read(reviewedQuote, "$.deliveryEstimate.estimatedDeliveryDate");

        MvcResult placed = place(
                        member.session(),
                        body(token(reviewedQuote), addressId),
                        UUID.randomUUID().toString())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estimatedDeliveryDate").value(acceptedEstimate))
                .andReturn();
        UUID orderId = orderId(placed);

        assertThat(jdbc.queryForObject(
                        "SELECT estimated_delivery_date::text FROM customer_order WHERE id = ?", String.class, orderId))
                .isEqualTo(acceptedEstimate);
        assertThat(jdbc.queryForObject(
                        "SELECT status FROM shipment WHERE order_id = ?", String.class, orderId))
                .isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.queryForObject(
                        "SELECT zone_prefix FROM shipment WHERE order_id = ?", String.class, orderId))
                .isEqualTo("560");

        setQuantity(member.session(), EBOOK_ONE, 1);
        String digitalQuote = quote(member.session(), addressId)
                .andExpect(jsonPath("$.deliveryEstimate").doesNotExist())
                .andExpect(jsonPath("$.totals.delivery").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID digitalOrderId = orderId(place(
                        member.session(),
                        body(token(digitalQuote), addressId),
                        UUID.randomUUID().toString())
                .andExpect(status().isCreated())
                .andReturn());
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM shipment WHERE order_id = ?", Integer.class, digitalOrderId))
                .isZero();
    }

    @Test
    @DisplayName("a matching retry after clearing the cart returns the original order without erasing later edits")
    void replayReturnsOriginalAndKeepsLaterBasketEdits() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        String quote = quote(member.session(), addressId).andReturn().getResponse().getContentAsString();
        String token = token(quote);
        String key = UUID.randomUUID().toString();
        UUID originalId = orderId(place(member.session(), body(token, addressId), key)
                .andExpect(status().isCreated())
                .andReturn());
        assertThat(cartLineCount(memberId)).isZero();

        setQuantity(member.session(), PAPERBACK_ONE, 1);
        UUID replayId = orderId(place(member.session(), body(token, addressId), key)
                .andExpect(status().isCreated())
                .andReturn());

        assertThat(replayId).isEqualTo(originalId);
        assertThat(orderCount(memberId)).isEqualTo(1);
        assertThat(stock(BOOK_ONE)).isEqualTo(11);
        assertThat(cartLineCount(memberId)).isEqualTo(1);
        assertThat(cartQuantity(memberId, PAPERBACK_ONE)).isEqualTo(1);
    }

    @Test
    @DisplayName("missing or malformed keys and changed instructions are rejected without another order")
    void validatesKeyAndRejectsChangedInstructions() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        String firstQuote = quote(member.session(), addressId).andReturn().getResponse().getContentAsString();
        String firstBody = body(token(firstQuote), addressId);

        mockMvc.perform(post("/api/v1/orders")
                        .with(CsrfCookie.valid())
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(post("/api/v1/orders")
                        .session(member.session())
                        .header("Idempotency-Key", "\"" + UUID.randomUUID() + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
        mockMvc.perform(post("/api/v1/orders")
                        .session(member.session())
                        .with(CsrfCookie.validWithSession(member.session().getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));
        place(member.session(), firstBody, "not-a-quoted-uuid").andExpect(problem(ErrorCode.VALIDATION_FAILED));

        String key = UUID.randomUUID().toString();
        place(member.session(), firstBody, key).andExpect(status().isCreated());
        setQuantity(member.session(), EBOOK_ONE, 1);
        String secondQuote = quote(member.session(), addressId).andReturn().getResponse().getContentAsString();
        place(member.session(), body(token(secondQuote), addressId), key)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(problem(ErrorCode.IDEMPOTENCY_KEY_REUSED));

        assertThat(orderCount(memberId)).isEqualTo(1);
        assertThat(stock(BOOK_ONE)).isEqualTo(11);
    }

    @Test
    @DisplayName("guests, missing physical addresses, foreign addresses, and stale reviews cannot place")
    void enforcesMemberAddressAndFreshReview() throws Exception {
        mockMvc.perform(get("/api/v1/checkout/quote"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));

        Member owner = registerAndSignIn();
        setQuantity(owner.session(), EBOOK_ONE, 1);
        quote(owner.session(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryAddress").doesNotExist());
        UUID foreignAddress = createAddress(owner.session());
        Member shopper = registerAndSignIn();
        UUID shopperId = memberId(shopper);
        setQuantity(shopper.session(), PAPERBACK_ONE, 1);
        quote(shopper.session(), null).andExpect(problem(ErrorCode.VALIDATION_FAILED));
        quote(shopper.session(), foreignAddress).andExpect(problem(ErrorCode.NOT_FOUND));

        UUID ownAddress = createAddress(shopper.session());
        String quote = quote(shopper.session(), ownAddress).andReturn().getResponse().getContentAsString();
        jdbc.update("UPDATE book_format SET price_amount = 550 WHERE id = ?", PAPERBACK_ONE);
        place(shopper.session(), body(token(quote), ownAddress), UUID.randomUUID().toString())
                .andExpect(status().isConflict());
        assertThat(orderCount(shopperId)).isZero();
        assertThat(stock(BOOK_ONE)).isEqualTo(12);
        assertThat(cartQuantity(shopperId, PAPERBACK_ONE)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrent matching submissions create one order and return the same result")
    void concurrentSameKeySubmissionsCreateOneOrder() throws Exception {
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        String quote = quote(member.session(), addressId).andReturn().getResponse().getContentAsString();
        String requestBody = body(token(quote), addressId);
        String key = UUID.randomUUID().toString();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = executor.submit(() -> placeAfterBarrier(
                    member.session(), requestBody, key, ready, start));
            Future<MvcResult> second = executor.submit(() -> placeAfterBarrier(
                    member.session(), requestBody, key, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            MvcResult firstResult = first.get(30, TimeUnit.SECONDS);
            MvcResult secondResult = second.get(30, TimeUnit.SECONDS);

            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(201, 201);
            assertThat(orderId(firstResult)).isEqualTo(orderId(secondResult));
            assertThat(orderCount(memberId)).isEqualTo(1);
            assertThat(stock(BOOK_ONE)).isEqualTo(11);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("buyers racing across formats for the last shared copy leave the losing basket and benefits intact")
    void competingBuyersForLastSharedCopyAreAtomic() throws Exception {
        jdbc.update("UPDATE book_stock SET available_quantity = 1 WHERE book_id = ?", BOOK_ONE);
        UUID couponId = createCoupon("10");
        Member first = registerAndSignIn();
        Member second = registerAndSignIn();
        UUID firstId = memberId(first);
        UUID secondId = memberId(second);
        UUID firstAddress = createAddress(first.session());
        UUID secondAddress = createAddress(second.session());
        seedBenefits(firstId);
        seedBenefits(secondId);
        setQuantity(first.session(), PAPERBACK_ONE, 1);
        setQuantity(second.session(), EBOOK_ONE, 1);
        applyCoupon(first.session(), couponId);
        applyCoupon(second.session(), couponId);
        setPoints(first.session(), 1);
        setPoints(second.session(), 1);
        String firstBody = body(token(quote(first.session(), firstAddress).andReturn().getResponse()
                .getContentAsString()), firstAddress);
        String secondBody = body(token(quote(second.session(), secondAddress).andReturn().getResponse()
                .getContentAsString()), secondAddress);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> firstResult = executor.submit(() -> placeAfterBarrier(
                    first.session(), firstBody, UUID.randomUUID().toString(), ready, start));
            Future<MvcResult> secondResult = executor.submit(() -> placeAfterBarrier(
                    second.session(), secondBody, UUID.randomUUID().toString(), ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            int firstStatus = firstResult.get(30, TimeUnit.SECONDS).getResponse().getStatus();
            int secondStatus = secondResult.get(30, TimeUnit.SECONDS).getResponse().getStatus();

            assertThat(List.of(firstStatus, secondStatus)).containsExactlyInAnyOrder(201, 409);
            assertThat(stock(BOOK_ONE)).isZero();
            assertThat(orderCount(firstId) + orderCount(secondId)).isEqualTo(1);
            UUID loser = firstStatus == 409 ? firstId : secondId;
            assertThat(cartLineCount(loser)).isEqualTo(1);
            assertThat(availablePoints(loser)).isEqualTo(5);
            assertThat(cartPoints(loser)).isEqualTo(1);
            assertThat(cartCoupon(loser)).isEqualTo(couponId);
            assertThat(redemptions(loser)).isZero();
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("a later stock failure rolls back earlier reservations, benefits, order, and cart changes")
    void laterStockFailureRollsBackEarlierWrites() throws Exception {
        jdbc.update("UPDATE book_stock SET available_quantity = 1 WHERE book_id IN (?, ?)", BOOK_ONE, BOOK_TWO);
        Member member = registerAndSignIn();
        UUID memberId = memberId(member);
        UUID addressId = createAddress(member.session());
        seedBenefits(memberId);
        setQuantity(member.session(), PAPERBACK_ONE, 1);
        setQuantity(member.session(), HARDCOVER_TWO, 1);
        UUID couponId = createCoupon("10");
        applyCoupon(member.session(), couponId);
        setPoints(member.session(), 1);
        String quote = quote(member.session(), addressId).andReturn().getResponse().getContentAsString();
        installLaterReservationFailure();

        try {
            place(member.session(), body(token(quote), addressId), UUID.randomUUID().toString())
                    .andExpect(status().isConflict());
        } finally {
            removeLaterReservationFailure();
        }

        assertThat(stock(BOOK_ONE)).isEqualTo(1);
        assertThat(stock(BOOK_TWO)).isEqualTo(1);
        assertThat(orderCount(memberId)).isZero();
        assertThat(cartLineCount(memberId)).isEqualTo(2);
        assertThat(cartPoints(memberId)).isEqualTo(1);
        assertThat(availablePoints(memberId)).isEqualTo(5);
        assertThat(cartCoupon(memberId)).isEqualTo(couponId);
        assertThat(redemptions(memberId)).isZero();
    }

    private ResultActions quote(MockHttpSession session, UUID addressId) throws Exception {
        var request = get("/api/v1/checkout/quote").session(session);
        if (addressId != null) {
            request.param("addressId", addressId.toString());
        }
        return mockMvc.perform(request);
    }

    private ResultActions place(MockHttpSession session, String body, String key) throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                .session(session)
                .with(CsrfCookie.validWithSession(session.getId()))
                .header("Idempotency-Key", "\"" + key + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private MvcResult placeAfterBarrier(
            MockHttpSession session,
            String body,
            String key,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent order submissions did not start");
        }
        return place(session, body, key).andReturn();
    }

    private void setQuantity(MockHttpSession session, UUID formatId, long quantity) throws Exception {
        mockMvc.perform(put("/api/v1/cart/items/" + formatId)
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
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
        return createAddress(session, "A1B 2C3", "US");
    }

    private UUID createAddress(MockHttpSession session, String postalCode, String countryCode) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Order Recipient",
                                  "contactPhone": "+1-555-0100",
                                  "addressLine1": "1 Main Street",
                                  "locality": "Example City",
                                  "region": "Example Region",
                                  "postalCode": "%s",
                                  "countryCode": "%s"
                                }
                                """.formatted(postalCode, countryCode)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private UUID createCoupon(String amount) {
        UUID id = UUID.randomUUID();
        String code = id.toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        jdbc.update(
                """
                INSERT INTO coupon_offer (id, code, kind, fixed_amount, starts_at, ends_at)
                VALUES (?, ?, 'FIXED', ?, CURRENT_TIMESTAMP - INTERVAL '1 day',
                        CURRENT_TIMESTAMP + INTERVAL '1 day')
                """,
                id,
                code,
                new BigDecimal(amount));
        return id;
    }

    private void seedBenefits(UUID memberId) {
        jdbc.update(
                "INSERT INTO gift_points_balance (member_id, available_points) VALUES (?, 5)",
                memberId);
    }

    private Member registerAndSignIn() throws Exception {
        String username = "order" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

    private UUID orderId(MvcResult result) throws Exception {
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private static String body(String reviewToken, UUID addressId) {
        return """
                {"reviewToken":"%s","addressId":"%s"}
                """.formatted(reviewToken, addressId);
    }

    private static String token(String body) {
        return JsonPath.read(body, "$.reviewToken");
    }

    private int stock(UUID bookId) {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, bookId);
    }

    private long availablePoints(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT available_points FROM gift_points_balance WHERE member_id = ?", Long.class, memberId);
    }

    private long redemptions(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM coupon_redemption WHERE member_id = ?", Long.class, memberId);
    }

    private long orderCount(UUID memberId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM customer_order WHERE member_id = ?", Long.class, memberId);
    }

    private long cartLineCount(UUID memberId) {
        return jdbc.queryForObject(
                """
                SELECT count(*)
                FROM cart_line line JOIN cart ON cart.id = line.cart_id
                WHERE cart.member_id = ?
                """,
                Long.class,
                memberId);
    }

    private long cartQuantity(UUID memberId, UUID formatId) {
        return jdbc.queryForObject(
                """
                SELECT quantity
                FROM cart_line line JOIN cart ON cart.id = line.cart_id
                WHERE cart.member_id = ? AND line.book_format_id = ?
                """,
                Long.class,
                memberId,
                formatId);
    }

    private long cartPoints(UUID memberId) {
        return jdbc.queryForObject("SELECT points_selected FROM cart WHERE member_id = ?", Long.class, memberId);
    }

    private UUID cartCoupon(UUID memberId) {
        return jdbc.queryForObject("SELECT coupon_id FROM cart WHERE member_id = ?", UUID.class, memberId);
    }

    private void installLaterReservationFailure() {
        jdbc.execute("""
                CREATE FUNCTION force_order_stock_failure() RETURNS trigger
                LANGUAGE plpgsql AS $$
                BEGIN
                    UPDATE book_stock
                    SET available_quantity = 0
                    WHERE book_id = '40000000-0000-0000-0000-000000000002';
                    RETURN NEW;
                END
                $$
                """);
        jdbc.execute("""
                CREATE TRIGGER force_order_stock_failure
                BEFORE INSERT ON customer_order
                FOR EACH ROW EXECUTE FUNCTION force_order_stock_failure()
                """);
    }

    private void removeLaterReservationFailure() {
        jdbc.execute("DROP TRIGGER IF EXISTS force_order_stock_failure ON customer_order");
        jdbc.execute("DROP FUNCTION IF EXISTS force_order_stock_failure()");
    }

    private record Member(String username, MockHttpSession session) {}
}
