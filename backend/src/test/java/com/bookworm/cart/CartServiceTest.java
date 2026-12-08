package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.model.CartSelection;
import com.bookworm.cart.model.CartSnapshot;
import com.bookworm.cart.model.MemberCart;
import com.bookworm.cart.model.CouponOffer;
import com.bookworm.cart.model.GiftPointsBalance;
import com.bookworm.cart.persistence.CouponOfferRepository;
import com.bookworm.cart.persistence.CouponRedemptionRepository;
import com.bookworm.cart.persistence.GiftPointsBalanceRepository;
import com.bookworm.cart.persistence.MemberCartRepository;
import com.bookworm.cart.service.CartPricingService;
import com.bookworm.cart.service.CartQuote;
import com.bookworm.cart.service.CartService;
import com.bookworm.cart.service.CouponApplicationService;
import com.bookworm.cart.service.CouponAttemptRateLimiter;
import com.bookworm.cart.service.GiftPointsService;
import com.bookworm.cart.session.GuestCartSessionStore;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.catalog.book.CartOfferReadService;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.security.MemberPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;

class CartServiceTest {

    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_BOOK = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID OTHER_FORMAT = UUID.fromString("60000000-0000-0000-0000-000000000003");

    private final MemberCartRepository carts = mock(MemberCartRepository.class);
    private final CartOfferReadService catalog = mock(CartOfferReadService.class);
    private final GuestCartSessionStore guestCarts = new GuestCartSessionStore();
    private final Map<UUID, CartOfferData> offers = new HashMap<>();
    private final CartPricingProperties properties = new CartPricingProperties(
            new BigDecimal("0.122"), new BigDecimal("40.00"), new BigDecimal("499.00"), 5, 900);
    private final CartPricingService pricing = new CartPricingService(properties);
    private final GiftPointsBalanceRepository pointBalances = mock(GiftPointsBalanceRepository.class);
    private final GiftPointsService giftPoints = new GiftPointsService(pointBalances);
    private final CouponOfferRepository couponOffers = mock(CouponOfferRepository.class);
    private final CouponApplicationService coupons = new CouponApplicationService(
            couponOffers, mock(CouponRedemptionRepository.class), Clock.systemUTC(),
            new CouponAttemptRateLimiter(properties, System::nanoTime));
    private final CartService service =
            new CartService(carts, catalog, guestCarts, pricing, coupons, giftPoints, Clock.systemUTC());
    private final MockHttpSession session = new MockHttpSession();

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        when(pointBalances.findById(any())).thenReturn(Optional.empty());
        offers.clear();
        offers.put(EBOOK, offer(BOOK, EBOOK, "EBOOK", 3));
        offers.put(PAPERBACK, offer(BOOK, PAPERBACK, "PAPERBACK", 3));
        offers.put(OTHER_FORMAT, offer(OTHER_BOOK, OTHER_FORMAT, "EBOOK", 8));
        when(catalog.findByFormatIds(anyCollection())).thenAnswer(invocation -> {
            Collection<UUID> ids = invocation.getArgument(0);
            return ids.stream().map(offers::get).filter(java.util.Objects::nonNull).toList();
        });
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("setting a format repeatedly updates one line and the count sums quantities")
    void repeatedSameFormatSetsKeepOneLineAndAggregateQuantity() {
        service.setQuantity(session, EBOOK, 2);
        service.setQuantity(session, EBOOK, 3);

        CartSnapshot cart = service.getCart(session).cart();
        assertThat(cart.items()).containsExactly(new CartSelection(EBOOK, 3));
        assertThat(cart.itemCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("a quantity is the desired final value, and removing an absent line leaves the cart unchanged")
    void setReplacesQuantityAndRemoveIsIdempotent() {
        service.setQuantity(session, EBOOK, 3);
        service.setQuantity(session, OTHER_FORMAT, 2);

        assertThat(service.setQuantity(session, EBOOK, 1).cart().items())
                .containsExactly(new CartSelection(EBOOK, 1), new CartSelection(OTHER_FORMAT, 2));
        assertThat(service.removeItem(session, PAPERBACK).cart().items())
                .containsExactly(new CartSelection(EBOOK, 1), new CartSelection(OTHER_FORMAT, 2));
        assertThat(service.removeItem(session, EBOOK).cart().items())
                .containsExactly(new CartSelection(OTHER_FORMAT, 2));
        assertThat(service.getCart(session).cart().itemCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("unknown formats and nonpositive quantities leave the guest cart unchanged")
    void rejectsUnknownFormatsAndInvalidQuantitiesWithoutWrites() {
        UUID unknownFormat = UUID.randomUUID();

        assertThatThrownBy(() -> service.setQuantity(session, unknownFormat, 1))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.setQuantity(session, EBOOK, 0))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> service.setQuantity(session, EBOOK, -1))
                .isInstanceOf(RequestValidationException.class);

        assertThat(service.getCart(session).cart().items()).isEmpty();
    }

    @Test
    @DisplayName("format lines of one book share stock and an overstock change is atomic")
    void validatesSharedBookStockWithoutPartialWrites() {
        service.setQuantity(session, EBOOK, 2);

        assertThatThrownBy(() -> service.setQuantity(session, PAPERBACK, 2))
                .isInstanceOf(ResourceConflictException.class);

        CartSnapshot cart = service.getCart(session).cart();
        assertThat(cart.items()).containsExactly(new CartSelection(EBOOK, 2));
        assertThat(cart.itemCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("stale lines can be reduced or removed after stock falls")
    void allowsReducingAndRemovingStaleLines() {
        service.setQuantity(session, EBOOK, 3);
        offers.put(EBOOK, offer(BOOK, EBOOK, "EBOOK", 1));

        CartQuote stale = service.getCart(session);
        assertThat(stale.pricing().items()).singleElement().satisfies(line -> assertThat(line.available()).isFalse());
        assertThat(service.setQuantity(session, EBOOK, 1).cart().items())
                .containsExactly(new CartSelection(EBOOK, 1));
        assertThatThrownBy(() -> service.setQuantity(session, EBOOK, 3))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(service.getCart(session).cart().items())
                .containsExactly(new CartSelection(EBOOK, 1));

        assertThat(service.removeItem(session, EBOOK).cart().items()).isEmpty();
    }

    @Test
    @DisplayName("separate books do not share availability limits")
    void availabilityIsBookScoped() {
        service.setQuantity(session, EBOOK, 3);
        service.setQuantity(session, OTHER_FORMAT, 4);

        assertThat(service.getCart(session).cart().items())
                .containsExactlyInAnyOrder(new CartSelection(EBOOK, 3), new CartSelection(OTHER_FORMAT, 4));
        assertThat(service.getCart(session).cart().itemCount()).isEqualTo(7);
    }

    @Test
    @DisplayName("every read prices the cart from the current catalogue offer")
    void readsUseCurrentCatalogPrices() {
        assertThat(service.setQuantity(session, PAPERBACK, 2).pricing().subtotal()).isEqualByComparingTo("398.00");

        offers.put(PAPERBACK, offer(BOOK, PAPERBACK, "PAPERBACK", 3, "254.00"));

        CartQuote current = service.getCart(session);
        assertThat(current.pricing().items()).singleElement()
                .satisfies(line -> assertThat(line.lineTotal()).isEqualByComparingTo("508.00"));
        assertThat(current.pricing().subtotal()).isEqualByComparingTo("508.00");
        assertThat(current.pricing().tax()).isEqualByComparingTo("62.00");
        assertThat(current.pricing().delivery()).isEqualByComparingTo("0.00");
        assertThat(current.pricing().payable()).isEqualByComparingTo("570.00");
    }

    @Test
    @DisplayName("a guest without a session reads and removes from an empty, zero-valued cart")
    void guestWithoutSessionHasAnEmptyCart() {
        CartQuote read = service.getCart(null);
        CartQuote removed = service.removeItem(null, EBOOK);

        assertThat(read.cart().items()).isEmpty();
        assertThat(read.pricing().payable()).isEqualByComparingTo("0.00");
        assertThat(removed.cart().items()).isEmpty();
    }

    @Test
    @DisplayName("a member optimistic-lock failure becomes the shared safe conflict")
    void memberOptimisticConflictBecomesResourceConflict() {
        UUID memberId = UUID.randomUUID();
        MemberPrincipal principal =
                new MemberPrincipal(memberId, User.withUsername("member").password("unused").roles("MEMBER").build());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        when(carts.findByMemberId(memberId)).thenReturn(Optional.of(MemberCart.create(memberId, Clock.systemUTC().instant())));
        when(carts.saveAndFlush(any(MemberCart.class)))
                .thenThrow(new OptimisticLockingFailureException("concurrent cart update"));

        assertThatThrownBy(() -> service.setQuantity(session, EBOOK, 1))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void couponApplyReplaceReadAndClearUseOneCurrentDiscountWithoutChangingStock() {
        MemberCart cart = memberCart();
        offers.put(PAPERBACK, offer(BOOK, PAPERBACK, "PAPERBACK", 3, "359.00"));
        offers.put(OTHER_FORMAT, offer(OTHER_BOOK, OTHER_FORMAT, "EBOOK", 8, "149.00"));
        service.setQuantity(session, PAPERBACK, 1);
        service.setQuantity(session, OTHER_FORMAT, 1);
        CouponOffer fixed = coupon("SAVE100", CouponOffer.Kind.FIXED, "100", null, null);
        coupon("TEN", CouponOffer.Kind.PERCENT, null, "10", null);

        assertThat(service.setCoupon(" save100 ").pricing().payable()).isEqualByComparingTo("470");
        assertThat(cart.couponId()).isEqualTo(fixed.id());
        assertThat(service.getCart(session).pricing().payable()).isEqualByComparingTo("470");
        assertThat(service.getCart(session).couponEligible()).isTrue();
        assertThat(service.setCoupon("TEN").pricing().couponDiscount()).isEqualByComparingTo("50.80");
        assertThat(service.clearCoupon().pricing().payable()).isEqualByComparingTo("570");
        assertThat(cart.couponId()).isNull();
        assertThat(service.getCart(session).couponEligible()).isNull();
        assertThat(offers.get(PAPERBACK).availableQuantity()).isEqualTo(3);
    }

    @Test
    void invalidCouponDoesNotReplaceValidSelectionAndPriceChangesRecheckMinimum() {
        MemberCart cart = memberCart();
        service.setQuantity(session, PAPERBACK, 2);
        CouponOffer original = coupon("MINIMUM", CouponOffer.Kind.FIXED, "10", null, "300");
        service.setCoupon("MINIMUM");

        assertThatThrownBy(() -> service.setCoupon("UNKNOWN")).isInstanceOf(RequestValidationException.class);
        assertThat(cart.couponId()).isEqualTo(original.id());
        assertThat(service.getCart(session).pricing().couponDiscount()).isEqualByComparingTo("10");

        offers.put(PAPERBACK, offer(BOOK, PAPERBACK, "PAPERBACK", 3, "149.95"));
        CartQuote stale = service.getCart(session);
        assertThat(stale.cart().couponCode()).isEqualTo("MINIMUM");
        assertThat(stale.couponEligible()).isFalse();
        assertThat(stale.pricing().couponDiscount()).isEqualByComparingTo("0");
        assertThat(service.removeItem(session, PAPERBACK).pricing().payable()).isEqualByComparingTo("0");
        assertThat(cart.couponId()).isEqualTo(original.id());
        assertThat(service.clearCoupon().cart().couponCode()).isNull();
    }

    @Test
    void guestCannotApplyOrClearMemberCouponsEvenWhenCallingServiceDirectly() {
        assertThatThrownBy(() -> service.setCoupon("SAVE"))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(service::clearCoupon)
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    void pointsAreAppliedAfterCouponAndInvalidSelectionsKeepThePreviousValue() {
        MemberCart cart = memberCart();
        offers.put(EBOOK, offer(BOOK, EBOOK, "EBOOK", 3, "149.00"));
        offers.put(PAPERBACK, offer(BOOK, PAPERBACK, "PAPERBACK", 3, "359.00"));
        when(pointBalances.findById(cart.memberId()))
                .thenReturn(Optional.of(new GiftPointsBalance(cart.memberId(), 10)));
        service.setQuantity(session, EBOOK, 1);
        service.setQuantity(session, PAPERBACK, 1);
        coupon("SAVE100", CouponOffer.Kind.FIXED, "100", null, null);
        service.setCoupon("SAVE100");

        CartQuote selected = service.setPoints(10L);

        assertThat(selected.pricing().payable()).isEqualByComparingTo("460.00");
        assertThat(selected.pricing().couponDiscount()).isEqualByComparingTo("100.00");
        assertThat(selected.pricing().pointsValue()).isEqualByComparingTo("10.00");
        assertThat(selected.cart().pointsSelected()).isEqualTo(10);
        assertThat(selected.cart().availablePoints()).isEqualTo(10);
        assertThat(selected.pointsEligible()).isTrue();
        assertThatThrownBy(() -> service.setPoints(11L)).isInstanceOf(RequestValidationException.class);
        assertThat(cart.pointsSelected()).isEqualTo(10);
    }

    @Test
    void stalePointSelectionIsFlaggedAndNotAppliedAfterPayableFalls() {
        MemberCart cart = memberCart();
        offers.put(EBOOK, offer(BOOK, EBOOK, "EBOOK", 3, "149.00"));
        when(pointBalances.findById(cart.memberId()))
                .thenReturn(Optional.of(new GiftPointsBalance(cart.memberId(), 20)));
        service.setQuantity(session, EBOOK, 1);
        service.setPoints(10L);
        offers.put(EBOOK, offer(BOOK, EBOOK, "EBOOK", 3, "5.00"));

        CartQuote stale = service.getCart(session);

        assertThat(stale.cart().pointsSelected()).isEqualTo(10);
        assertThat(stale.pointsEligible()).isFalse();
        assertThat(stale.pricing().pointsValue()).isEqualByComparingTo("0.00");
        assertThat(stale.pricing().payable()).isEqualByComparingTo("6.00");
        assertThat(cart.pointsSelected()).isEqualTo(10);
    }

    private MemberCart memberCart() {
        UUID member = UUID.randomUUID();
        MemberPrincipal principal =
                new MemberPrincipal(member, User.withUsername("member").password("unused").roles("MEMBER").build());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        MemberCart cart = MemberCart.create(member, Instant.now());
        when(carts.findByMemberId(member)).thenReturn(Optional.of(cart));
        return cart;
    }

    private CouponOffer coupon(String code, CouponOffer.Kind kind, String fixed, String percent, String minimum) {
        CouponOffer offer = new CouponOffer(UUID.randomUUID(), code, kind,
                fixed == null ? null : new BigDecimal(fixed), percent == null ? null : new BigDecimal(percent),
                minimum == null ? null : new BigDecimal(minimum), null,
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(600), true);
        when(couponOffers.findByCode(code)).thenReturn(Optional.of(offer));
        when(couponOffers.findById(offer.id())).thenReturn(Optional.of(offer));
        return offer;
    }

    private static CartOfferData offer(UUID bookId, UUID formatId, String formatCode, int stock) {
        return offer(bookId, formatId, formatCode, stock, "199.00");
    }

    private static CartOfferData offer(UUID bookId, UUID formatId, String formatCode, int stock, String price) {
        return new CartOfferData(
                bookId,
                formatId,
                formatCode,
                new BigDecimal(price),
                "INR",
                stock,
                !formatCode.equals("EBOOK"));
    }
}
