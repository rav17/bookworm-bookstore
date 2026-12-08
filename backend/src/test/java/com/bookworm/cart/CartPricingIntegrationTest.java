package com.bookworm.cart;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Server-side pricing over the real Catalog tables: every read re-prices from current format price and stock. */
@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
class CartPricingIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final BigDecimal SEEDED_EBOOK_PRICE = new BigDecimal("199.00");
    private static final BigDecimal SEEDED_PAPERBACK_PRICE = new BigDecimal("499.00");
    private static final int SEEDED_STOCK = 12;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private MockHttpSession guest;

    @BeforeEach
    void restoreSeededCatalogue() {
        setPrice(EBOOK, SEEDED_EBOOK_PRICE);
        setPrice(PAPERBACK, SEEDED_PAPERBACK_PRICE);
        setStock(SEEDED_STOCK);
        guest = new MockHttpSession();
    }

    @Test
    @DisplayName("an empty cart has zero subtotal, tax, delivery, and payable")
    void emptyCartIsZero() throws Exception {
        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(0))
                .andExpect(jsonPath("$.totals.tax.amount").value(0))
                .andExpect(jsonPath("$.totals.delivery.amount").value(0))
                .andExpect(jsonPath("$.totals.payable.amount").value(0));
    }

    @Test
    @DisplayName("each read uses the current format price, and quantity changes re-price the cart")
    void readsUseCurrentPriceAndQuantityChangesReprice() throws Exception {
        setQuantity(PAPERBACK, 1)
                .andExpect(jsonPath("$.items[0].unitPrice.amount").value(499.00))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(499.00));

        setPrice(PAPERBACK, new BigDecimal("254.00"));
        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].unitPrice.amount").value(254.00))
                .andExpect(jsonPath("$.items[0].lineTotal.amount").value(254.00))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(254.00))
                .andExpect(jsonPath("$.totals.tax.amount").value(31.00))
                .andExpect(jsonPath("$.totals.delivery.amount").value(40.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(325.00));

        setQuantity(PAPERBACK, 2)
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].lineTotal.amount").value(508.00))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(508.00))
                .andExpect(jsonPath("$.totals.tax.amount").value(62.00))
                .andExpect(jsonPath("$.totals.delivery.amount").value(0.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(570.00));
    }

    @ParameterizedTest(name = "physical subtotal {0} -> tax {1}, delivery {2}, payable {3}")
    @CsvSource({
        "498.99, 61.00, 40.00, 599.99",
        "499.00, 61.00, 40.00, 600.00",
        "499.01, 61.00, 0.00, 560.01"
    })
    @DisplayName("physical delivery is charged at or below INR 499 and waived above it")
    void physicalDeliveryBoundaries(String price, double tax, double delivery, double payable) throws Exception {
        setPrice(PAPERBACK, new BigDecimal(price));

        setQuantity(PAPERBACK, 1)
                .andExpect(jsonPath("$.items[0].physical").value(true))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(Double.parseDouble(price)))
                .andExpect(jsonPath("$.totals.tax.amount").value(tax))
                .andExpect(jsonPath("$.totals.delivery.amount").value(delivery))
                .andExpect(jsonPath("$.totals.payable.amount").value(payable));
    }

    @Test
    @DisplayName("a digital-only cart never pays delivery, even below the free-delivery threshold")
    void digitalOnlyCartHasNoDelivery() throws Exception {
        setQuantity(EBOOK, 2)
                .andExpect(jsonPath("$.items[0].physical").value(false))
                .andExpect(jsonPath("$.totals.subtotal.amount").value(398.00))
                .andExpect(jsonPath("$.totals.tax.amount").value(49.00))
                .andExpect(jsonPath("$.totals.delivery.amount").value(0.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(447.00));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"quantity\":1,\"unitPrice\":{\"amount\":1.00,\"currency\":\"INR\"}}",
        "{\"quantity\":1,\"lineTotal\":{\"amount\":1.00,\"currency\":\"INR\"}}",
        "{\"quantity\":1,\"totals\":{\"payable\":{\"amount\":0,\"currency\":\"INR\"}}}",
        "{\"quantity\":1,\"tax\":{\"amount\":0,\"currency\":\"INR\"}}",
        "{\"quantity\":1,\"availablePoints\":100000}"
    })
    @DisplayName("client-supplied price, tax, total, or balance fields are rejected and leave the cart unchanged")
    void rejectsClientSuppliedMoneyFields(String body) throws Exception {
        setQuantity(EBOOK, 1);

        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(1))
                .andExpect(jsonPath("$.items[0].unitPrice.amount").value(199.00))
                .andExpect(jsonPath("$.totals.payable.amount").value(223.00));
    }

    @Test
    @DisplayName("stale stock is flagged on the next read, and cart reads and writes never decrement stock")
    void staleAvailabilityIsAdvisoryAndStockIsUnchanged() throws Exception {
        setQuantity(PAPERBACK, 2).andExpect(jsonPath("$.items[0].available").value(true));
        assertThat(stock()).isEqualTo(SEEDED_STOCK);

        setStock(1);
        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].available").value(false))
                .andExpect(jsonPath("$.items[0].availableQuantity").doesNotExist());
        assertThat(stock()).isEqualTo(1);

        setQuantity(PAPERBACK, 1).andExpect(jsonPath("$.items[0].available").value(true));
        assertThat(stock()).isEqualTo(1);
    }

    private ResultActions setQuantity(UUID formatId, long quantity) throws Exception {
        return mockMvc.perform(put(itemPath(formatId))
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
    }

    private void setPrice(UUID formatId, BigDecimal price) {
        jdbc.update("UPDATE book_format SET price_amount = ? WHERE id = ?", price, formatId);
    }

    private void setStock(int quantity) {
        jdbc.update("UPDATE book_stock SET available_quantity = ? WHERE book_id = ?", quantity, BOOK);
    }

    private int stock() {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK);
    }

    private static String itemPath(UUID formatId) {
        return "/api/v1/cart/items/" + formatId;
    }
}
