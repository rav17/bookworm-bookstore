package com.bookworm.cart.service;

import com.bookworm.cart.model.CartSnapshot;
import java.util.Objects;

public record CartQuote(
        CartSnapshot cart,
        CartPricingService.Preview pricing,
        Boolean couponEligible,
        Boolean pointsEligible) {

    public CartQuote(CartSnapshot cart, CartPricingService.Preview pricing, Boolean couponEligible) {
        this(cart, pricing, couponEligible, null);
    }

    public CartQuote {
        Objects.requireNonNull(cart);
        Objects.requireNonNull(pricing);
    }
}
