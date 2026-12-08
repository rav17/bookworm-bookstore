package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.model.CouponOffer;
import com.bookworm.cart.persistence.CouponOfferRepository;
import com.bookworm.cart.persistence.CouponRedemptionRepository;
import com.bookworm.cart.service.CouponApplicationService;
import com.bookworm.cart.service.CouponAttemptRateLimiter;
import com.bookworm.platform.error.RequestValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CouponApplicationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T00:00:00Z");
    private static final UUID MEMBER = UUID.randomUUID();
    private static final UUID COUPON = UUID.randomUUID();
    private final CouponOfferRepository offers = mock(CouponOfferRepository.class);
    private final CouponRedemptionRepository redemptions = mock(CouponRedemptionRepository.class);
    private final CouponApplicationService service = new CouponApplicationService(
            offers, redemptions, Clock.fixed(NOW, ZoneOffset.UTC),
            new CouponAttemptRateLimiter(new CartPricingProperties(
                    new BigDecimal("0.122"), new BigDecimal("40"), new BigDecimal("499"), 5, 900),
                    System::nanoTime));

    @Test
    void normalizesCodesAndCapsFixedSavingsAtMerchandiseOnly() {
        CouponOffer offer = offer(" save100 ", CouponOffer.Kind.FIXED, "100", null, null, null, NOW, NOW.plusSeconds(60), true);
        when(offers.findByCode("SAVE100")).thenReturn(Optional.of(offer));

        var result = service.apply(MEMBER, " SaVe100 ", new BigDecimal("50.00"));

        assertThat(offer.code()).isEqualTo("SAVE100");
        assertThat(result.code()).isEqualTo("SAVE100");
        assertThat(result.discount()).isEqualByComparingTo("50.00");
        assertThat(result.eligible()).isTrue();
    }

    @Test
    void roundsPercentageHalfUpAndHonorsBothBounds() {
        CouponOffer offer = offer("TEN", CouponOffer.Kind.PERCENT, null, "10", "149.95", "15.00", NOW, NOW.plusSeconds(60), true);
        when(offers.findByCode("TEN")).thenReturn(Optional.of(offer));

        assertThat(service.apply(MEMBER, "TEN", new BigDecimal("149.95")).discount()).isEqualByComparingTo("15.00");
        assertThat(service.apply(MEMBER, "TEN", new BigDecimal("500")).discount()).isEqualByComparingTo("15.00");
        assertThatThrownBy(() -> service.apply(MEMBER, "TEN", new BigDecimal("149.94")))
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void unknownDisabledExpiredFutureAndRedeemedOffersAreRejected() {
        assertThatThrownBy(() -> service.apply(MEMBER, "UNKNOWN", BigDecimal.TEN))
                .isInstanceOf(RequestValidationException.class);
        for (CouponOffer offer : new CouponOffer[] {
            offer("SAVE", CouponOffer.Kind.FIXED, "1", null, null, null, NOW, NOW.plusSeconds(60), false),
            offer("SAVE", CouponOffer.Kind.FIXED, "1", null, null, null, NOW.minusSeconds(60), NOW, true),
            offer("SAVE", CouponOffer.Kind.FIXED, "1", null, null, null, NOW.plusSeconds(1), NOW.plusSeconds(60), true)
        }) {
            when(offers.findByCode("SAVE")).thenReturn(Optional.of(offer));
            assertThatThrownBy(() -> service.apply(MEMBER, "SAVE", BigDecimal.TEN))
                    .isInstanceOf(RequestValidationException.class);
        }
        when(offers.findByCode("SAVE")).thenReturn(Optional.of(
                offer("SAVE", CouponOffer.Kind.FIXED, "1", null, null, null, NOW, NOW.plusSeconds(60), true)));
        when(redemptions.existsByIdCouponIdAndIdMemberId(COUPON, MEMBER)).thenReturn(true);
        assertThatThrownBy(() -> service.apply(MEMBER, "SAVE", BigDecimal.TEN))
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void stalePreviewRetainsCodeWithNoSavingsAndEmptyCartStaysZero() {
        when(offers.findById(COUPON)).thenReturn(Optional.of(
                offer("OLD", CouponOffer.Kind.FIXED, "100", null, null, null, NOW.minusSeconds(60), NOW, true)));

        var stale = service.preview(MEMBER, COUPON, BigDecimal.TEN);
        assertThat(stale.code()).isEqualTo("OLD");
        assertThat(stale.eligible()).isFalse();
        assertThat(stale.discount()).isEqualByComparingTo("0");

        when(offers.findById(COUPON)).thenReturn(Optional.of(
                offer("SAVE", CouponOffer.Kind.FIXED, "100", null, null, null, NOW, NOW.plusSeconds(60), true)));
        assertThat(service.preview(MEMBER, COUPON, BigDecimal.ZERO).discount()).isEqualByComparingTo("0");
    }

    @ParameterizedTest
    @CsvSource({
        "FIXED,,, ,", "FIXED,10,10,,", "PERCENT,10,,,", "PERCENT,,0,,",
        "PERCENT,,100.01,,", "FIXED,-1,,,", "FIXED,1,,-1,", "FIXED,1,,,-1"
    })
    void rejectsInvalidOfferTerms(CouponOffer.Kind kind, String fixed, String percent, String minimum, String maximum) {
        assertThatThrownBy(() -> offer("SAVE", kind, fixed, percent, minimum, maximum, NOW, NOW.plusSeconds(60), true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBlankCodeAndNonIncreasingValidityWindow() {
        assertThatThrownBy(() -> offer(" ", CouponOffer.Kind.FIXED, "1", null, null, null, NOW, NOW.plusSeconds(1), true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> offer("SAVE", CouponOffer.Kind.FIXED, "1", null, null, null, NOW, NOW, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static CouponOffer offer(String code, CouponOffer.Kind kind, String fixed, String percent,
            String minimum, String maximum, Instant starts, Instant ends, boolean enabled) {
        return new CouponOffer(COUPON, code, kind, decimal(fixed), decimal(percent),
                decimal(minimum), decimal(maximum), starts, ends, enabled);
    }

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
