package com.bookworm.cart.service;

import com.bookworm.cart.model.CartLine;
import com.bookworm.cart.model.CartSelection;
import com.bookworm.cart.model.CartSnapshot;
import com.bookworm.cart.model.MemberCart;
import com.bookworm.cart.persistence.MemberCartRepository;
import com.bookworm.cart.session.GuestBasket;
import com.bookworm.cart.session.GuestCartSessionStore;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.catalog.book.CartOfferReadService;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.security.MemberPrincipal;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    private static final String CURRENCY = "INR";
    private static final String MEMBER_CART_UNIQUE_CONSTRAINT = "uq_cart_member_id";

    private final MemberCartRepository carts;
    private final CartOfferReadService catalog;
    private final GuestCartSessionStore guestCarts;
    private final CartPricingService pricing;
    private final CouponApplicationService coupons;
    private final GiftPointsService giftPoints;
    private final Clock clock;

    public CartService(
            MemberCartRepository carts,
            CartOfferReadService catalog,
            GuestCartSessionStore guestCarts,
            CartPricingService pricing,
            CouponApplicationService coupons,
            GiftPointsService giftPoints,
            Clock clock) {
        this.carts = carts;
        this.catalog = catalog;
        this.guestCarts = guestCarts;
        this.pricing = pricing;
        this.coupons = coupons;
        this.giftPoints = giftPoints;
        this.clock = clock;
    }

    /** Reads the caller's cart; a guest without a session has an empty cart and no session is created. */
    @Transactional(readOnly = true)
    public CartQuote getCart(HttpSession session) {
        Optional<UUID> memberId = currentMemberId();
        if (memberId.isPresent()) {
            return carts.findByMemberId(memberId.orElseThrow())
                    .map(this::quote)
                    .orElseGet(() -> quote(MemberCart.create(memberId.orElseThrow(), clock.instant())));
        }
        if (session == null) {
            return quote(empty());
        }
        return quote(guestCarts.get(session).map(CartService::snapshot).orElseGet(CartService::empty));
    }

    @Transactional
    public CartQuote setQuantity(HttpSession session, UUID bookFormatId, long quantity) {
        if (bookFormatId == null || quantity <= 0) {
            throw new RequestValidationException();
        }
        if (session == null) {
            throw new IllegalArgumentException("A cart write requires an HTTP session");
        }

        Optional<UUID> memberId = currentMemberId();
        List<CartSelection> current = selections(memberId, session);
        Map<UUID, CartOfferData> offers = offersFor(current, bookFormatId);
        CartOfferData requestedOffer = offers.get(bookFormatId);
        if (requestedOffer == null) {
            throw new ResourceNotFoundException();
        }
        if (!CURRENCY.equals(requestedOffer.currency())) {
            throw new RequestValidationException();
        }

        long previousQuantity = current.stream()
                .filter(item -> item.bookFormatId().equals(bookFormatId))
                .mapToLong(CartSelection::quantity)
                .findFirst()
                .orElse(0);
        if (quantity > previousQuantity) {
            validateStock(requestedOffer, bookFormatId, quantity, current, offers);
        }

        if (memberId.isPresent()) {
            return quote(setMemberQuantity(memberId.orElseThrow(), bookFormatId, quantity), offers);
        }

        GuestBasket updated = guestCarts.setQuantity(session, bookFormatId, quantity);
        return quote(snapshot(updated), offers);
    }

    /** Removes one format; removing an absent line, or from a guest without a session, returns the cart unchanged. */
    @Transactional
    public CartQuote removeItem(HttpSession session, UUID bookFormatId) {
        if (bookFormatId == null) {
            throw new RequestValidationException();
        }
        Optional<UUID> memberId = currentMemberId();
        if (memberId.isEmpty()) {
            if (session == null) {
                return quote(empty());
            }
            return quote(guestCarts.remove(session, bookFormatId)
                    .map(CartService::snapshot)
                    .orElseGet(CartService::empty));
        }

        Optional<MemberCart> cart = carts.findByMemberId(memberId.orElseThrow());
        if (cart.isEmpty()) {
            return quote(MemberCart.create(memberId.orElseThrow(), clock.instant()));
        }
        MemberCart current = cart.orElseThrow();
        boolean hasLine = current.lines().stream().anyMatch(line -> line.bookFormatId().equals(bookFormatId));
        if (!hasLine) {
            return quote(current);
        }

        current.removeLine(bookFormatId, clock.instant());
        save(current);
        return quote(current);
    }

    @Transactional
    public CartQuote setCoupon(String code) {
        UUID memberId = requireMemberId();
        MemberCart cart = carts.findByMemberId(memberId).orElseGet(() -> MemberCart.create(memberId, clock.instant()));
        CartPricingService.Preview base = basePrice(cart, offersFor(snapshot(cart).items(), null));
        CouponApplicationService.Selection selection = coupons.apply(memberId, code, base.subtotal());
        CartQuote result = quote(cart, base, selection);
        if (!selection.couponId().equals(cart.couponId())) {
            cart.setCouponId(selection.couponId(), clock.instant());
            save(cart);
        }
        return result;
    }

    @Transactional
    public CartQuote clearCoupon() {
        Optional<MemberCart> existing = carts.findByMemberId(requireMemberId());
        if (existing.isEmpty()) {
            return quote(MemberCart.create(requireMemberId(), clock.instant()));
        }
        MemberCart cart = existing.orElseThrow();
        CartQuote result = quote(cart, basePrice(cart, offersFor(snapshot(cart).items(), null)), null);
        if (cart.couponId() != null) {
            cart.setCouponId(null, clock.instant());
            save(cart);
        }
        return result;
    }

    @Transactional
    public CartQuote setPoints(Long pointsSelected) {
        UUID memberId = requireMemberId();
        if (pointsSelected == null) {
            throw new RequestValidationException();
        }
        MemberCart cart = carts.findByMemberId(memberId).orElseGet(() -> MemberCart.create(memberId, clock.instant()));
        Map<UUID, CartOfferData> offers = offersFor(snapshot(cart).items(), null);
        CartPricingService.Preview base = basePrice(cart, offers);
        CouponApplicationService.Selection coupon = selectedCoupon(cart, base);
        BigDecimal discount = coupon == null ? BigDecimal.ZERO : coupon.discount();
        giftPoints.validateSelection(memberId, pointsSelected, base.payable().subtract(discount));

        if (cart.pointsSelected() != pointsSelected) {
            cart.setPointsSelected(pointsSelected, clock.instant());
            save(cart);
        }
        return quote(cart, base, coupon);
    }

    @Transactional
    public CartQuote clearPoints() {
        return setPoints(0L);
    }

    private CartQuote quote(CartSnapshot cart) {
        return quote(cart, offersFor(cart.items(), null));
    }

    private CartQuote quote(CartSnapshot cart, Map<UUID, CartOfferData> offers) {
        return new CartQuote(cart, pricing.calculate(cart.items(), offers, BigDecimal.ZERO, cart.pointsSelected()),
                null, null);
    }

    private CartQuote quote(MemberCart cart) {
        return quote(cart, offersFor(snapshot(cart).items(), null));
    }

    private CartQuote quote(MemberCart cart, Map<UUID, CartOfferData> offers) {
        CartPricingService.Preview base = basePrice(cart, offers);
        CouponApplicationService.Selection selection = selectedCoupon(cart, base);
        return quote(cart, base, selection);
    }

    private CouponApplicationService.Selection selectedCoupon(
            MemberCart cart, CartPricingService.Preview base) {
        return cart.couponId() == null ? null
                : coupons.preview(cart.memberId(), cart.couponId(), base.subtotal());
    }

    private CartPricingService.Preview basePrice(MemberCart cart, Map<UUID, CartOfferData> offers) {
        return pricing.calculate(snapshot(cart).items(), offers, BigDecimal.ZERO, 0);
    }

    private CartQuote quote(MemberCart cart, CartPricingService.Preview base, CouponApplicationService.Selection coupon) {
        BigDecimal discount = coupon == null ? BigDecimal.ZERO : coupon.discount();
        GiftPointsService.Assessment points =
                giftPoints.assess(cart.memberId(), cart.pointsSelected(), base.payable().subtract(discount));
        long applicablePoints = points.eligible() ? cart.pointsSelected() : 0;
        CartSnapshot result = new CartSnapshot(snapshot(cart).items(), coupon == null ? null : coupon.code(),
                cart.pointsSelected(), points.availablePoints());
        return new CartQuote(result,
                pricing.applyBenefits(base, discount, applicablePoints),
                coupon == null ? null : coupon.eligible(),
                cart.pointsSelected() == 0 ? null : points.eligible());
    }

    private MemberCart setMemberQuantity(UUID memberId, UUID bookFormatId, long quantity) {
        Optional<MemberCart> existing = carts.findByMemberId(memberId);
        MemberCart cart = existing.orElseGet(() -> MemberCart.create(memberId, clock.instant()));
        Optional<CartLine> currentLine = cart.lines().stream()
                .filter(line -> line.bookFormatId().equals(bookFormatId))
                .findFirst();
        if (currentLine.isPresent() && currentLine.orElseThrow().quantity() == quantity) {
            return cart;
        }

        cart.setQuantity(bookFormatId, quantity, clock.instant());
        save(cart);
        return cart;
    }

    private void save(MemberCart cart) {
        try {
            carts.saveAndFlush(cart);
        } catch (OptimisticLockingFailureException conflict) {
            throw new ResourceConflictException();
        } catch (DataIntegrityViolationException conflict) {
            if (violatesConstraint(conflict, MEMBER_CART_UNIQUE_CONSTRAINT)) {
                throw new ResourceConflictException();
            }
            throw conflict;
        }
    }

    private static boolean violatesConstraint(Throwable failure, String expectedConstraint) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && expectedConstraint.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    private List<CartSelection> selections(Optional<UUID> memberId, HttpSession session) {
        if (memberId.isPresent()) {
            return carts.findByMemberId(memberId.orElseThrow())
                    .map(CartService::snapshot)
                    .map(CartSnapshot::items)
                    .orElseGet(List::of);
        }
        return guestCarts.get(session)
                .map(CartService::snapshot)
                .map(CartSnapshot::items)
                .orElseGet(List::of);
    }

    private Map<UUID, CartOfferData> offersFor(List<CartSelection> current, UUID requestedFormatId) {
        Set<UUID> formatIds = new HashSet<>();
        current.forEach(item -> formatIds.add(item.bookFormatId()));
        if (requestedFormatId != null) {
            formatIds.add(requestedFormatId);
        }
        if (formatIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, CartOfferData> offers = new HashMap<>();
        for (CartOfferData offer : catalog.findByFormatIds(formatIds)) {
            offers.put(offer.bookFormatId(), offer);
        }
        return offers;
    }

    private static void validateStock(
            CartOfferData requestedOffer,
            UUID requestedFormatId,
            long requestedQuantity,
            List<CartSelection> current,
            Map<UUID, CartOfferData> offers) {
        long sameBookQuantity = 0;
        for (CartSelection item : current) {
            if (item.bookFormatId().equals(requestedFormatId)) {
                continue;
            }
            CartOfferData existingOffer = offers.get(item.bookFormatId());
            if (existingOffer == null) {
                throw new ResourceNotFoundException();
            }
            if (existingOffer.bookId().equals(requestedOffer.bookId())) {
                sameBookQuantity = safeAdd(sameBookQuantity, item.quantity());
            }
        }
        if (safeAdd(sameBookQuantity, requestedQuantity) > requestedOffer.availableQuantity()) {
            throw new ResourceConflictException();
        }
    }

    private static long safeAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException overflow) {
            throw new RequestValidationException();
        }
    }

    private Optional<UUID> currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        if (authentication.getPrincipal() instanceof MemberPrincipal principal) {
            return Optional.of(principal.memberId());
        }
        throw new AccessDeniedException("Authenticated principal cannot own a cart");
    }

    private UUID requireMemberId() {
        return currentMemberId().orElseThrow(() -> new AccessDeniedException("Coupon selection requires a member"));
    }

    private static CartSnapshot snapshot(MemberCart cart) {
        List<CartSelection> items = cart.lines().stream()
                .map(line -> new CartSelection(line.bookFormatId(), line.quantity()))
                .sorted(Comparator.comparing(CartSelection::bookFormatId))
                .toList();
        return new CartSnapshot(items, null, cart.pointsSelected(), null);
    }

    private static CartSnapshot snapshot(GuestBasket basket) {
        List<CartSelection> items = basket.quantities().entrySet().stream()
                .map(entry -> new CartSelection(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(CartSelection::bookFormatId))
                .toList();
        return new CartSnapshot(items, null, 0, null);
    }

    private static CartSnapshot empty() {
        return new CartSnapshot(List.of(), null, 0, null);
    }
}
