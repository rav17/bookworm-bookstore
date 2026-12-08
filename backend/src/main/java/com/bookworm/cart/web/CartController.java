package com.bookworm.cart.web;

import com.bookworm.cart.service.CartService;
import com.bookworm.contract.api.CartApi;
import com.bookworm.contract.model.Cart;
import com.bookworm.contract.model.SetCartCoupon;
import com.bookworm.contract.model.SetCartItemQuantity;
import com.bookworm.contract.model.SetCartPoints;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** The caller's cart is always resolved from its session or principal; no owner or cart ID is accepted. */
@RestController
public class CartController implements CartApi {

    private final CartService carts;
    private final CartResponseMapper responses;
    private final HttpServletRequest request;

    public CartController(CartService carts, CartResponseMapper responses, HttpServletRequest request) {
        this.carts = carts;
        this.responses = responses;
        this.request = request;
    }

    @Override
    public ResponseEntity<Cart> getCart() {
        return ResponseEntity.ok(responses.toContract(carts.getCart(request.getSession(false))));
    }

    @Override
    public ResponseEntity<Cart> setCartItemQuantity(UUID bookFormatId, SetCartItemQuantity body) {
        return ResponseEntity.ok(responses.toContract(
                carts.setQuantity(request.getSession(true), bookFormatId, body.getQuantity())));
    }

    @Override
    public ResponseEntity<Cart> removeCartItem(UUID bookFormatId) {
        return ResponseEntity.ok(responses.toContract(carts.removeItem(request.getSession(false), bookFormatId)));
    }

    @Override
    public ResponseEntity<Cart> setCartCoupon(SetCartCoupon body) {
        return ResponseEntity.ok(responses.toContract(carts.setCoupon(body.getCode())));
    }

    @Override
    public ResponseEntity<Cart> clearCartCoupon() {
        return ResponseEntity.ok(responses.toContract(carts.clearCoupon()));
    }

    @Override
    public ResponseEntity<Cart> setCartPoints(SetCartPoints body) {
        return ResponseEntity.ok(responses.toContract(carts.setPoints(body.getPoints())));
    }

    @Override
    public ResponseEntity<Cart> clearCartPoints() {
        return ResponseEntity.ok(responses.toContract(carts.clearPoints()));
    }
}
