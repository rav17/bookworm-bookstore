package com.bookworm.cart.service;

import com.bookworm.cart.config.CartPricingProperties;
import com.bookworm.cart.model.CartSelection;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CartPricingService {

    private static final String CURRENCY = "INR";
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal POINT_VALUE = BigDecimal.ONE;

    private final CartPricingProperties properties;

    public CartPricingService(CartPricingProperties properties) {
        this.properties = properties;
    }

    public Preview calculate(
            List<CartSelection> selections,
            Map<UUID, CartOfferData> offers,
            BigDecimal couponDiscount,
            long pointsSelected) {
        Objects.requireNonNull(selections);
        Objects.requireNonNull(offers);
        Map<UUID, Long> requestedPerBook = new HashMap<>();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        boolean hasPhysicalItem = false;
        List<PricedLine> lines = new ArrayList<>(selections.size());

        for (CartSelection selection : selections) {
            CartOfferData offer = offers.get(selection.bookFormatId());
            if (offer == null) {
                throw new ResourceNotFoundException();
            }
            if (!CURRENCY.equals(offer.currency()) || offer.unitPrice().signum() < 0) {
                throw new RequestValidationException();
            }
            requestedPerBook.merge(offer.bookId(), selection.quantity(), CartPricingService::safeAdd);

            BigDecimal lineTotal = currencyAmount(offer.unitPrice())
                    .multiply(BigDecimal.valueOf(selection.quantity()))
                    .setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);
            hasPhysicalItem |= offer.physical();
            lines.add(new PricedLine(offer, selection.quantity(), lineTotal, false));
        }

        BigDecimal tax = subtotal.multiply(properties.taxRate()).setScale(0, RoundingMode.HALF_UP)
                .setScale(CURRENCY_SCALE);
        BigDecimal delivery = hasPhysicalItem && subtotal.compareTo(properties.freeDeliveryThreshold()) <= 0
                ? currencyAmount(properties.physicalDeliveryFee())
                : BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        for (int index = 0; index < lines.size(); index++) {
            PricedLine line = lines.get(index);
            CartOfferData offer = line.offer();
            boolean available = requestedPerBook.get(offer.bookId()) <= offer.availableQuantity();
            lines.set(index, new PricedLine(offer, line.quantity(), line.lineTotal(), available));
        }

        BigDecimal zero = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        return applyBenefits(new Preview(lines, subtotal, tax, delivery, zero, zero, subtotal.add(tax).add(delivery)),
                couponDiscount, pointsSelected);
    }

    Preview applyBenefits(Preview base, BigDecimal couponDiscount, long pointsSelected) {
        BigDecimal discount = currencyAmount(Objects.requireNonNull(couponDiscount));
        if (pointsSelected < 0 || discount.signum() < 0 || discount.compareTo(base.subtotal()) > 0) {
            throw new RequestValidationException();
        }
        BigDecimal payableBeforePoints = base.subtotal().add(base.tax()).add(base.delivery()).subtract(discount);
        BigDecimal pointsValue = POINT_VALUE.multiply(BigDecimal.valueOf(pointsSelected)).setScale(CURRENCY_SCALE);
        if (pointsValue.compareTo(payableBeforePoints) > 0) {
            throw new RequestValidationException();
        }
        return new Preview(base.items(), base.subtotal(), base.tax(), base.delivery(), discount, pointsValue,
                payableBeforePoints.subtract(pointsValue).setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY));
    }

    private static BigDecimal currencyAmount(BigDecimal amount) {
        try {
            return amount.setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException invalidScale) {
            throw new RequestValidationException();
        }
    }

    private static long safeAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException overflow) {
            throw new RequestValidationException();
        }
    }

    public record PricedLine(CartOfferData offer, long quantity, BigDecimal lineTotal, boolean available) {}

    public record Preview(
            List<PricedLine> items,
            BigDecimal subtotal,
            BigDecimal tax,
            BigDecimal delivery,
            BigDecimal couponDiscount,
            BigDecimal pointsValue,
            BigDecimal payable) {
        public Preview {
            items = List.copyOf(items);
        }
    }
}
