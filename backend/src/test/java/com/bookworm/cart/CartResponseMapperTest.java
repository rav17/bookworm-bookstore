package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.model.CartSelection;
import com.bookworm.cart.model.CartSnapshot;
import com.bookworm.cart.service.CartPricingService;
import com.bookworm.cart.service.CartQuote;
import com.bookworm.cart.web.CartResponseMapper;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.contract.model.Cart;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CartResponseMapperTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000001");

    private final CartPricingService pricing = new CartPricingService(new CartPricingProperties(
            new BigDecimal("0.122"), new BigDecimal("40.00"), new BigDecimal("499.00"), 5, 900));
    private final CartResponseMapper mapper = new CartResponseMapper();

    @Test
    @DisplayName("response mapping emits the priced line and server-derived totals")
    void mapsThePricedLineAndTotals() {
        CartOfferData offer = new CartOfferData(BOOK, FORMAT, "PAPERBACK", new BigDecimal("254.00"), "INR", 3, true);
        CartSnapshot snapshot = new CartSnapshot(List.of(new CartSelection(FORMAT, 2)), null, 0, null);

        Cart result = mapper.toContract(new CartQuote(
                snapshot, pricing.calculate(snapshot.items(), Map.of(FORMAT, offer), BigDecimal.ZERO, 0), null));

        assertThat(result.getItemCount()).isEqualTo(2);
        assertThat(result.getItems())
                .singleElement()
                .satisfies(line -> {
                    assertThat(line.getBookId()).isEqualTo(BOOK);
                    assertThat(line.getUnitPrice().getAmount()).isEqualByComparingTo("254.00");
                    assertThat(line.getLineTotal().getAmount()).isEqualByComparingTo("508.00");
                    assertThat(line.getPhysical()).isTrue();
                    assertThat(line.getAvailable()).isTrue();
                });
        assertThat(result.getTotals().getSubtotal().getAmount()).isEqualByComparingTo("508.00");
        assertThat(result.getTotals().getTax().getAmount()).isEqualByComparingTo("62.00");
        assertThat(result.getTotals().getPayable().getAmount()).isEqualByComparingTo("570.00");
        assertThat(result.getTotals().getPayable().getCurrency()).isEqualTo("INR");
        assertThat(result.getCouponCode()).isNull();
        assertThat(result.getAvailablePoints()).isNull();
    }
}
