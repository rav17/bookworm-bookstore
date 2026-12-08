package com.bookworm.order.mapping;

import com.bookworm.cart.order.CartOrderCheckoutData;
import com.bookworm.catalog.order.CatalogOrderStockService;
import com.bookworm.contract.model.AddressSnapshot;
import com.bookworm.contract.model.CheckoutQuote;
import com.bookworm.contract.model.DeliveryEstimate;
import com.bookworm.contract.model.OrderLine;
import com.bookworm.contract.model.OrderLine.DeliveryClassEnum;
import com.bookworm.contract.model.Order.StatusEnum;
import com.bookworm.contract.model.Order.CurrencyEnum;
import com.bookworm.contract.model.PriceBreakdown;
import com.bookworm.contract.model.StatusChange;
import com.bookworm.member.order.OrderAddressData;
import com.bookworm.order.model.OrderAddressSnapshot;
import com.bookworm.order.model.OrderStatusHistory;
import com.bookworm.shipping.api.DeliveryEstimateData;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class OrderResponseMapper {

    public CheckoutQuote toQuote(
            String reviewToken,
            CartOrderCheckoutData checkout,
            List<CatalogOrderStockService.Offer> offers,
            OrderAddressData address,
            DeliveryEstimateData estimate) {
        Map<UUID, CatalogOrderStockService.Offer> offersByFormat = offers.stream()
                .collect(Collectors.toMap(CatalogOrderStockService.Offer::bookFormatId, Function.identity()));
        List<OrderLine> lines = checkout.items().stream()
                .map(line -> toContractLine(line, offersByFormat.get(line.bookFormatId())))
                .toList();
        CheckoutQuote quote = new CheckoutQuote(
                        reviewToken,
                        lines,
                        totals(
                                checkout.subtotal(),
                                checkout.tax(),
                                checkout.delivery(),
                                checkout.couponDiscount(),
                                checkout.pointsValue(),
                                checkout.payable()),
                        CheckoutQuote.CurrencyEnum.INR)
                .deliveryAddress(address == null ? null : toContractAddress(address));
        if (estimate != null) {
            quote.deliveryEstimate(new DeliveryEstimate(estimate.estimatedDeliveryDate(), estimate.approximate()));
        }
        return quote;
    }

    public com.bookworm.contract.model.Order toContract(com.bookworm.order.model.Order order) {
        List<OrderLine> lines = order.lines().stream()
                .map(line -> new OrderLine(
                        line.bookFormatId(),
                        line.title(),
                        line.formatCode(),
                        DeliveryClassEnum.valueOf(line.deliveryClass()),
                        line.quantity(),
                        line.unitPrice(),
                        line.lineTotal()))
                .toList();
        List<StatusChange> history = order.statusHistory().stream()
                .map(this::toContractStatus)
                .toList();
        com.bookworm.contract.model.Order result = new com.bookworm.contract.model.Order(
                order.id(),
                OffsetDateTime.ofInstant(order.placedAt(), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(order.expiresAt(), ZoneOffset.UTC),
                StatusEnum.valueOf(order.status().name()),
                lines,
                totals(
                        order.subtotal(),
                        order.tax(),
                        order.delivery(),
                        order.couponDiscount(),
                        order.pointsValue(),
                        order.payable()),
                CurrencyEnum.INR,
                history);
        if (order.confirmedAt() != null) {
            result.confirmedAt(OffsetDateTime.ofInstant(order.confirmedAt(), ZoneOffset.UTC));
        }
        result.estimatedDeliveryDate(order.estimatedDeliveryDate());
        OrderAddressSnapshot address = order.addressSnapshot();
        if (address != null) {
            result.deliveryAddress(new AddressSnapshot(
                            address.recipientName(),
                            address.contactPhone(),
                            address.addressLine1(),
                            address.locality(),
                            address.region(),
                            address.postalCode(),
                            address.countryCode())
                    .addressLine2(address.addressLine2()));
        }
        return result;
    }

    private static OrderLine toContractLine(
            CartOrderCheckoutData.Line line, CatalogOrderStockService.Offer offer) {
        if (offer == null) {
            throw new IllegalStateException("The checkout offer is missing from the catalog snapshot");
        }
        return new OrderLine(
                line.bookFormatId(),
                offer.title(),
                line.formatCode(),
                line.physical() ? DeliveryClassEnum.PHYSICAL : DeliveryClassEnum.DIGITAL,
                line.quantity(),
                line.unitPrice(),
                line.lineTotal());
    }

    private StatusChange toContractStatus(OrderStatusHistory status) {
        return new StatusChange(
                StatusChange.StatusEnum.valueOf(status.status()),
                OffsetDateTime.ofInstant(status.changedAt(), ZoneOffset.UTC));
    }

    private static PriceBreakdown totals(
            java.math.BigDecimal subtotal,
            java.math.BigDecimal tax,
            java.math.BigDecimal delivery,
            java.math.BigDecimal couponDiscount,
            java.math.BigDecimal pointsValue,
            java.math.BigDecimal payable) {
        return new PriceBreakdown(subtotal, tax, delivery, couponDiscount, pointsValue, payable);
    }

    private static AddressSnapshot toContractAddress(OrderAddressData address) {
        return new AddressSnapshot(
                        address.recipientName(),
                        address.contactPhone(),
                        address.addressLine1(),
                        address.locality(),
                        address.region(),
                        address.postalCode(),
                        address.countryCode())
                .addressLine2(address.addressLine2());
    }
}
