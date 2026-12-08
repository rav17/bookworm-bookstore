package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.cart.model.CartSelection;
import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.service.CartPricingService;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CartPricingServiceTest {

    private static final UUID FIRST_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID SECOND_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");

    private final CartPricingService service = new CartPricingService(new CartPricingProperties(
            new BigDecimal("0.122"), new BigDecimal("40.00"), new BigDecimal("499.00"), 5, 900));

    @Test
    @DisplayName("cart pricing applies one basket tax, a trusted coupon, and points after the coupon")
    void pricesTheApprovedInrExample() {
        List<CartSelection> selections = List.of(
                new CartSelection(FIRST_FORMAT, 1), new CartSelection(SECOND_FORMAT, 1));
        Map<UUID, CartOfferData> offers = Map.of(
                FIRST_FORMAT, offer(FIRST_FORMAT, new BigDecimal("254.00"), 10, true),
                SECOND_FORMAT, offer(SECOND_FORMAT, new BigDecimal("254.00"), 10, false));
        CartPricingService.Preview beforePoints =
                service.calculate(selections, offers, new BigDecimal("100.00"), 0);
        CartPricingService.Preview preview = service.calculate(selections, offers, new BigDecimal("100.00"), 10);

        assertThat(preview.subtotal()).isEqualByComparingTo("508.00");
        assertThat(preview.tax()).isEqualByComparingTo("62.00");
        assertThat(preview.delivery()).isEqualByComparingTo("0.00");
        assertThat(preview.couponDiscount()).isEqualByComparingTo("100.00");
        assertThat(beforePoints.payable()).isEqualByComparingTo("470.00");
        assertThat(preview.pointsValue()).isEqualByComparingTo("10.00");
        assertThat(preview.payable()).isEqualByComparingTo("460.00");
    }

    @Test
    @DisplayName("tax is rounded once after summing line totals")
    void roundsTaxOnceForTheBasket() {
        CartPricingService.Preview preview = service.calculate(
                List.of(new CartSelection(FIRST_FORMAT, 1), new CartSelection(SECOND_FORMAT, 1)),
                Map.of(
                        FIRST_FORMAT, offer(FIRST_FORMAT, new BigDecimal("0.05"), 10, false),
                        SECOND_FORMAT, offer(SECOND_FORMAT, new BigDecimal("0.05"), 10, false)),
                BigDecimal.ZERO,
                0);

        assertThat(preview.subtotal()).isEqualByComparingTo("0.10");
        assertThat(preview.tax()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("physical delivery is charged at the configured threshold and waived above it")
    void pricesDeliveryAtThreshold() {
        assertThat(previewFor(new BigDecimal("498.99"), true).delivery()).isEqualByComparingTo("40.00");
        assertThat(previewFor(new BigDecimal("499.00"), true).delivery()).isEqualByComparingTo("40.00");
        assertThat(previewFor(new BigDecimal("499.01"), true).delivery()).isEqualByComparingTo("0.00");
        assertThat(previewFor(new BigDecimal("100.00"), false).delivery()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("invalid trusted discounts and unsupported currencies are rejected")
    void rejectsInvalidPriceInputs() {
        assertThatThrownBy(() -> service.calculate(
                        List.of(new CartSelection(FIRST_FORMAT, 1)),
                        Map.of(FIRST_FORMAT, offer(FIRST_FORMAT, new BigDecimal("10.00"), 10, false)),
                        new BigDecimal("10.01"),
                        0))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> service.calculate(
                        List.of(new CartSelection(FIRST_FORMAT, 1)),
                        Map.of(FIRST_FORMAT, offer(FIRST_FORMAT, new BigDecimal("10.00"), 10, false, "USD")),
                        BigDecimal.ZERO,
                        0))
                .isInstanceOf(RequestValidationException.class);
    }

    private CartPricingService.Preview previewFor(BigDecimal price, boolean physical) {
        return service.calculate(
                List.of(new CartSelection(FIRST_FORMAT, 1)),
                Map.of(FIRST_FORMAT, offer(FIRST_FORMAT, price, 10, physical)),
                BigDecimal.ZERO,
                0);
    }

    private static CartOfferData offer(UUID formatId, BigDecimal price, int stock, boolean physical) {
        return offer(formatId, price, stock, physical, "INR");
    }

    private static CartOfferData offer(
            UUID formatId, BigDecimal price, int stock, boolean physical, String currency) {
        return new CartOfferData(BOOK, formatId, "PAPERBACK", price, currency, stock, physical);
    }
}
