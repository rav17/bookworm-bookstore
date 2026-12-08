package com.bookworm.cart.web;

import com.bookworm.cart.model.CartSnapshot;
import com.bookworm.cart.service.CartPricingService;
import com.bookworm.cart.service.CartQuote;
import com.bookworm.contract.model.Cart;
import com.bookworm.contract.model.CartLine;
import com.bookworm.contract.model.CartTotals;
import com.bookworm.contract.model.Price;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CartResponseMapper {

    private static final String CURRENCY = "INR";

    public Cart toContract(CartQuote quote) {
        CartSnapshot snapshot = quote.cart();
        CartPricingService.Preview preview = quote.pricing();
        List<CartLine> lines = preview.items().stream()
                .map(line -> new CartLine(
                        line.offer().bookId(),
                        line.offer().bookFormatId(),
                        line.offer().formatCode(),
                        line.quantity(),
                        price(line.offer().unitPrice(), line.offer().currency()),
                        price(line.lineTotal(), line.offer().currency()),
                        line.offer().physical(),
                        line.available()))
                .toList();
        CartTotals totals = new CartTotals(
                price(preview.subtotal(), CURRENCY),
                price(preview.tax(), CURRENCY),
                price(preview.delivery(), CURRENCY),
                price(preview.couponDiscount(), CURRENCY),
                price(preview.pointsValue(), CURRENCY),
                price(preview.payable(), CURRENCY));
        return new Cart(lines, snapshot.itemCount(), totals)
                .couponCode(snapshot.couponCode())
                .couponEligible(quote.couponEligible())
                .pointsSelected(snapshot.pointsSelected())
                .availablePoints(snapshot.availablePoints())
                .pointsEligible(quote.pointsEligible());
    }

    private static Price price(BigDecimal amount, String currency) {
        return new Price(amount, currency);
    }
}
