package com.bookworm.order;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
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
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false"
        })
@AutoConfigureMockMvc
class OrderHistorySecurityTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final Instant PLACED_AT = Instant.parse("2026-02-01T10:00:00Z");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();
    private static final String PASSWORD = "Order-History-Password-12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetCurrentCatalogueValues() {
        jdbc.update("UPDATE book SET title = 'History Book Original' WHERE id = ?", BOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 499 WHERE id = ?", PAPERBACK_ONE);
    }

    @Test
    @DisplayName("a new member sees an empty history and the page size is bounded")
    void emptyHistoryAndPageSizeBounds() throws Exception {
        Member member = registerAndSignIn();

        mockMvc.perform(get("/api/v1/orders").session(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/orders").session(member.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
        mockMvc.perform(get("/api/v1/orders").session(member.session()).param("size", "101"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    @DisplayName("history is newest first and detail retains the original catalogue and address snapshots")
    void historyOrderAndSnapshotsRemainImmutable() throws Exception {
        Member owner = registerAndSignIn();
        UUID addressId = createAddress(owner.session());
        UUID olderId = insertOrder(owner.id(), addressId, PLACED_AT, "Original Older Title", new BigDecimal("499"));
        UUID newerId = insertOrder(
                owner.id(),
                addressId,
                PLACED_AT.plusSeconds(1),
                "Original Newer Title",
                new BigDecimal("499"));

        jdbc.update("UPDATE book SET title = 'Changed Catalogue Title' WHERE id = ?", BOOK_ONE);
        jdbc.update("UPDATE book_format SET price_amount = 899 WHERE id = ?", PAPERBACK_ONE);
        jdbc.update(
                "UPDATE member_address SET recipient_name = 'Changed Recipient', address_line_1 = '99 Changed Road' "
                        + "WHERE id = ?",
                addressId);

        mockMvc.perform(get("/api/v1/orders").session(owner.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(newerId.toString()))
                .andExpect(jsonPath("$.items[1].id").value(olderId.toString()))
                .andExpect(jsonPath("$.items[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.items[0].totals.payable").value(514));

        mockMvc.perform(get("/api/v1/orders/" + newerId).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(newerId.toString()))
                .andExpect(jsonPath("$.placedAt").value("2026-02-01T10:00:01Z"))
                .andExpect(jsonPath("$.items[0].title").value("Original Newer Title"))
                .andExpect(jsonPath("$.items[0].format").value("PAPERBACK"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(499))
                .andExpect(jsonPath("$.deliveryAddress.recipientName").value("Snapshot Recipient"))
                .andExpect(jsonPath("$.deliveryAddress.addressLine1").value("10 Snapshot Street"))
                .andExpect(jsonPath("$.statusHistory.length()").value(1));
    }

    @Test
    @DisplayName("guests and other members cannot inspect a private order")
    void inaccessibleOrdersAreIndistinguishableFromMissingOrders() throws Exception {
        Member owner = registerAndSignIn();
        UUID addressId = createAddress(owner.session());
        UUID orderId = insertOrder(owner.id(), addressId, PLACED_AT, "Private Order Title", new BigDecimal("499"));
        Member other = registerAndSignIn();

        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(get("/api/v1/orders/" + orderId).session(other.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND));
        mockMvc.perform(get("/api/v1/orders/" + orderId))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    private UUID insertOrder(
            UUID memberId, UUID addressId, Instant placedAt, String title, BigDecimal unitPrice) {
        UUID orderId = UUID.randomUUID();
        UUID lineId = UUID.randomUUID();
        BigDecimal subtotal = unitPrice;
        BigDecimal tax = new BigDecimal("10.00");
        BigDecimal delivery = new BigDecimal("5.00");
        BigDecimal payable = subtotal.add(tax).add(delivery);
        jdbc.update(
                """
                INSERT INTO customer_order (
                    id, member_id, status, placed_at, expires_at, subtotal, tax, delivery,
                    coupon_discount, points_value, payable, currency_code, points_used,
                    delivery_address_id, recipient_name, contact_phone, address_line_1,
                    locality, region, postal_code, country_code
                )
                VALUES (?, ?, 'PENDING_PAYMENT', ?, ?, ?, ?, ?, 0, 0, ?, 'INR', 0,
                        ?, 'Snapshot Recipient', '+1-555-0200', '10 Snapshot Street',
                        'Snapshot City', 'Snapshot Region', 'B2C 3D4', 'US')
                """,
                orderId,
                memberId,
                Timestamp.from(placedAt),
                Timestamp.from(placedAt.plusSeconds(900)),
                subtotal,
                tax,
                delivery,
                payable,
                addressId);
        jdbc.update(
                """
                INSERT INTO order_line (
                    id, order_id, book_id, book_format_id, title, format_code, delivery_class,
                    quantity, unit_price, line_total
                )
                VALUES (?, ?, ?, ?, ?, 'PAPERBACK', 'PHYSICAL', 1, ?, ?)
                """,
                lineId,
                orderId,
                BOOK_ONE,
                PAPERBACK_ONE,
                title,
                unitPrice,
                unitPrice);
        jdbc.update(
                """
                INSERT INTO order_status_history (id, order_id, status, changed_at)
                VALUES (?, ?, 'PENDING_PAYMENT', ?)
                """,
                UUID.randomUUID(),
                orderId,
                Timestamp.from(placedAt));
        return orderId;
    }

    private UUID createAddress(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(session)
                        .with(CsrfCookie.validWithSession(session.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientName": "Snapshot Recipient",
                                  "contactPhone": "+1-555-0200",
                                  "addressLine1": "10 Snapshot Street",
                                  "locality": "Snapshot City",
                                  "region": "Snapshot Region",
                                  "postalCode": "B2C 3D4",
                                  "countryCode": "US"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private Member registerAndSignIn() throws Exception {
        String username = "history" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("198.51.100." + PEER_ADDRESSES.incrementAndGet());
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
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        UUID memberId = jdbc.queryForObject(
                "SELECT id FROM member_account WHERE username = ?", UUID.class, username);
        return new Member(memberId, session);
    }

    private record Member(UUID id, MockHttpSession session) {}
}
