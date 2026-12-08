package com.bookworm.cart.order;

import com.bookworm.cart.service.CartPricingService;
import com.bookworm.cart.service.CartQuote;
import com.bookworm.cart.service.CartService;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.security.MemberPrincipal;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartOrderCheckoutService {

    private final CartService carts;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CartOrderCheckoutService(CartService carts, JdbcTemplate jdbc, Clock clock) {
        this.carts = carts;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CartOrderCheckoutData current(UUID memberId) {
        requireCurrentMember(memberId);
        CartQuote quote = carts.getCart(null);
        if (quote.cart().items().isEmpty()) {
            throw new RequestValidationException();
        }

        Map<String, Object> cart = jdbc.queryForMap(
                "SELECT id, version, coupon_id FROM cart WHERE member_id = ?", memberId);
        CartPricingService.Preview pricing = quote.pricing();
        List<CartOrderCheckoutData.Line> items = pricing.items().stream()
                .map(line -> new CartOrderCheckoutData.Line(
                        line.offer().bookId(),
                        line.offer().bookFormatId(),
                        line.offer().formatCode(),
                        line.offer().currency(),
                        line.offer().physical(),
                        line.offer().availableQuantity(),
                        line.quantity(),
                        line.offer().unitPrice(),
                        line.lineTotal()))
                .toList();
        UUID couponId = (UUID) cart.get("coupon_id");
        long pointsSelected = quote.cart().pointsSelected();
        return new CartOrderCheckoutData(
                (UUID) cart.get("id"),
                ((Number) cart.get("version")).longValue(),
                couponId,
                pointsSelected,
                couponId == null || Boolean.TRUE.equals(quote.couponEligible()),
                pointsSelected == 0 || Boolean.TRUE.equals(quote.pointsEligible()),
                items,
                pricing.subtotal(),
                pricing.tax(),
                pricing.delivery(),
                pricing.couponDiscount(),
                pricing.pointsValue(),
                pricing.payable());
    }

    @Transactional
    public void completePlacement(UUID memberId, CartOrderCheckoutData expected, UUID orderId) {
        requireCurrentMember(memberId);
        Map<String, Object> cart = jdbc.queryForMap(
                "SELECT id, version, coupon_id, points_selected FROM cart WHERE member_id = ? FOR UPDATE",
                memberId);
        UUID cartId = (UUID) cart.get("id");
        long version = ((Number) cart.get("version")).longValue();
        UUID couponId = (UUID) cart.get("coupon_id");
        long pointsSelected = ((Number) cart.get("points_selected")).longValue();
        if (!expected.cartId().equals(cartId)
                || expected.cartVersion() != version
                || !java.util.Objects.equals(expected.couponId(), couponId)
                || expected.pointsSelected() != pointsSelected
                || !expected.couponEligible()
                || !expected.pointsEligible()) {
            throw new ResourceConflictException();
        }

        if (pointsSelected > 0) {
            int debited = jdbc.update(
                    """
                    UPDATE gift_points_balance
                    SET available_points = available_points - ?, version = version + 1,
                        updated_at = CURRENT_TIMESTAMP
                    WHERE member_id = ? AND available_points >= ?
                    """,
                    pointsSelected,
                    memberId,
                    pointsSelected);
            if (debited != 1) {
                throw new ResourceConflictException();
            }
        }
        if (couponId != null) {
            jdbc.update(
                    """
                    INSERT INTO coupon_redemption (coupon_id, member_id, order_id)
                    VALUES (?, ?, ?)
                    """,
                    couponId,
                    memberId,
                    orderId);
        }

        int cleared = jdbc.update(
                """
                UPDATE cart
                SET coupon_id = NULL, points_selected = 0, version = version + 1, updated_at = ?
                WHERE id = ? AND version = ?
                """,
                Timestamp.from(clock.instant()),
                cartId,
                version);
        if (cleared != 1) {
            throw new ResourceConflictException();
        }
        jdbc.update("DELETE FROM cart_line WHERE cart_id = ?", cartId);
    }

    @Transactional
    public void restoreExpiredOrder(UUID memberId, UUID couponId, UUID orderId, long pointsUsed) {
        if (pointsUsed < 0) {
            throw new IllegalArgumentException("Persisted order points must not be negative");
        }
        if (pointsUsed > 0) {
            int restored = jdbc.update(
                    """
                    UPDATE gift_points_balance
                    SET available_points = available_points + ?, version = version + 1,
                        updated_at = ?
                    WHERE member_id = ? AND available_points <= ? - ?
                    """,
                    pointsUsed,
                    Timestamp.from(clock.instant()),
                    memberId,
                    Long.MAX_VALUE,
                    pointsUsed);
            if (restored != 1) {
                throw new IllegalStateException("Could not restore a persisted order points balance");
            }
        }
        if (couponId != null) {
            int reversed = jdbc.update(
                    """
                    DELETE FROM coupon_redemption
                    WHERE coupon_id = ? AND member_id = ? AND order_id = ?
                    """,
                    couponId,
                    memberId,
                    orderId);
            if (reversed != 1) {
                throw new IllegalStateException("Could not reverse a persisted order coupon redemption");
            }
        }
    }

    private static void requireCurrentMember(UUID memberId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        if (!(authentication.getPrincipal() instanceof MemberPrincipal principal)
                || !principal.memberId().equals(memberId)) {
            throw new AccessDeniedException("The checkout member does not match the authenticated member");
        }
    }
}
