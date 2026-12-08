package com.bookworm.order.service;

import com.bookworm.cart.order.CartOrderCheckoutData;
import com.bookworm.cart.order.CartOrderCheckoutService;
import com.bookworm.catalog.order.CatalogOrderStockService;
import com.bookworm.catalog.order.CatalogOrderStockService.Offer;
import com.bookworm.catalog.order.CatalogOrderStockService.Reservation;
import com.bookworm.contract.model.CheckoutQuote;
import com.bookworm.contract.model.PlaceOrderRequest;
import com.bookworm.member.order.OrderAddressData;
import com.bookworm.member.order.OrderAddressService;
import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderAddressSnapshot;
import com.bookworm.order.model.OrderSubmission;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.order.persistence.OrderSubmissionRepository;
import com.bookworm.order.mapping.OrderResponseMapper;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.DeliveryEstimateData;
import com.bookworm.shipping.api.FulfillmentService;
import com.bookworm.shipping.api.ShipmentData;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderPlacementTransactionService {

    private static final String CURRENCY = "INR";

    private final CartOrderCheckoutService cart;
    private final CatalogOrderStockService catalog;
    private final OrderAddressService addresses;
    private final CheckoutReviewFingerprint reviews;
    private final OrderRepository orders;
    private final OrderSubmissionRepository submissions;
    private final OrderResponseMapper responses;
    private final FulfillmentService fulfillment;
    private final OrderExpiryService expiries;
    private final Clock clock;

    public OrderPlacementTransactionService(
            CartOrderCheckoutService cart,
            CatalogOrderStockService catalog,
            OrderAddressService addresses,
            CheckoutReviewFingerprint reviews,
            OrderRepository orders,
            OrderSubmissionRepository submissions,
            OrderResponseMapper responses,
            FulfillmentService fulfillment,
            OrderExpiryService expiries,
            Clock clock) {
        this.cart = cart;
        this.catalog = catalog;
        this.addresses = addresses;
        this.reviews = reviews;
        this.orders = orders;
        this.submissions = submissions;
        this.responses = responses;
        this.fulfillment = fulfillment;
        this.expiries = expiries;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CheckoutQuote quote(UUID memberId, UUID addressId) {
        CartOrderCheckoutData checkout = cart.current(memberId);
        List<Offer> offers = currentOffers(checkout);
        OrderAddressData address = ownedAddress(addressId);
        requireAddressIfPhysical(checkout, address);
        DeliveryEstimateData estimate = estimate(checkout, address);
        String token = reviews.calculate(memberId, checkout, offers, address, estimate);
        return responses.toQuote(token, checkout, offers, address, estimate);
    }

    @Transactional
    public com.bookworm.contract.model.Order place(
            UUID memberId,
            String idempotencyKey,
            String requestFingerprint,
            PlaceOrderRequest request) {
        Optional<OrderSubmission> existing = submissions.findByMemberIdAndOperationAndIdempotencyKey(
                memberId, OrderSubmission.PLACE_ORDER, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.orElseThrow(), requestFingerprint);
        }

        CartOrderCheckoutData checkout = cart.current(memberId);
        int expired = expiries.expireDueOrdersForBooks(
                checkout.items().stream().map(CartOrderCheckoutData.Line::bookId).distinct().toList());
        if (expired > 0) {
            checkout = cart.current(memberId);
        }
        List<Offer> offers = currentOffers(checkout);
        OrderAddressData address = ownedAddress(request.getAddressId());
        requireAddressIfPhysical(checkout, address);
        DeliveryEstimateData estimate = estimate(checkout, address);
        if (!checkout.couponEligible() || !checkout.pointsEligible()) {
            throw new ResourceConflictException();
        }

        String currentToken = reviews.calculate(memberId, checkout, offers, address, estimate);
        if (!currentToken.equals(request.getReviewToken())) {
            throw new ResourceConflictException();
        }

        Instant placedAt = clock.instant();
        List<Order.LineData> orderLines = orderLines(checkout, offers);
        Order order = Order.pendingPayment(
                memberId,
                placedAt,
                checkout.subtotal(),
                checkout.tax(),
                checkout.delivery(),
                checkout.couponDiscount(),
                checkout.pointsValue(),
                checkout.payable(),
                checkout.couponId(),
                checkout.pointsSelected(),
                address == null ? null : address.id(),
                address == null ? null : addressSnapshot(address),
                estimate == null ? null : estimate.estimatedDeliveryDate(),
                orderLines);

        submissions.saveAndFlush(new OrderSubmission(
                memberId, idempotencyKey, requestFingerprint, order.id(), placedAt));
        orders.saveAndFlush(order);
        if (hasPhysicalItems(checkout)) {
            fulfillment.createPending(shipmentData(order.id(), address, estimate));
        }
        catalog.reserve(reservations(checkout));
        cart.completePlacement(memberId, checkout, order.id());
        return responses.toContract(order);
    }

    @Transactional(readOnly = true)
    public Optional<com.bookworm.contract.model.Order> replay(
            UUID memberId, String idempotencyKey, String requestFingerprint) {
        return submissions.findByMemberIdAndOperationAndIdempotencyKey(
                        memberId, OrderSubmission.PLACE_ORDER, idempotencyKey)
                .map(submission -> replay(submission, requestFingerprint));
    }

    private com.bookworm.contract.model.Order replay(OrderSubmission submission, String requestFingerprint) {
        if (!submission.requestFingerprint().equals(requestFingerprint)) {
            throw new IdempotencyKeyReusedException();
        }
        Order order = orders.findById(submission.orderId())
                .orElseThrow(() -> new IllegalStateException("An order submission refers to a missing order"));
        return responses.toContract(order);
    }

    private List<Offer> currentOffers(CartOrderCheckoutData checkout) {
        List<UUID> formatIds = checkout.items().stream()
                .map(CartOrderCheckoutData.Line::bookFormatId)
                .toList();
        List<Offer> offers = catalog.findCurrentOffers(formatIds);
        Map<UUID, Offer> offersByFormat = new HashMap<>();
        offers.forEach(offer -> offersByFormat.put(offer.bookFormatId(), offer));
        Map<UUID, Long> totalsByBook = new TreeMap<>();

        for (CartOrderCheckoutData.Line line : checkout.items()) {
            Offer offer = offersByFormat.get(line.bookFormatId());
            if (offer == null) {
                throw new ResourceNotFoundException();
            }
            if (!offer.bookId().equals(line.bookId())
                    || !offer.formatCode().equals(line.formatCode())
                    || !CURRENCY.equals(offer.currency())
                    || !offer.unitPrice().equals(line.unitPrice())
                    || offer.physical() != line.physical()) {
                throw new ResourceConflictException();
            }
            try {
                long total = Math.addExact(totalsByBook.getOrDefault(line.bookId(), 0L), line.quantity());
                if (line.quantity() <= 0 || total > Integer.MAX_VALUE) {
                    throw new RequestValidationException();
                }
                totalsByBook.put(line.bookId(), total);
            } catch (ArithmeticException overflow) {
                throw new RequestValidationException();
            }
        }
        totalsByBook.forEach((bookId, quantity) -> {
            Offer offer = offers.stream().filter(value -> value.bookId().equals(bookId)).findFirst().orElseThrow();
            if (quantity > offer.availableQuantity()) {
                throw new ResourceConflictException();
            }
        });
        return offers;
    }

    private static List<Order.LineData> orderLines(CartOrderCheckoutData checkout, List<Offer> offers) {
        Map<UUID, Offer> offersByFormat = new HashMap<>();
        offers.forEach(offer -> offersByFormat.put(offer.bookFormatId(), offer));
        List<Order.LineData> lines = new ArrayList<>(checkout.items().size());
        for (CartOrderCheckoutData.Line line : checkout.items()) {
            Offer offer = offersByFormat.get(line.bookFormatId());
            lines.add(new Order.LineData(
                    line.bookId(),
                    line.bookFormatId(),
                    offer.title(),
                    line.formatCode(),
                    offer.physical() ? "PHYSICAL" : "DIGITAL",
                    line.quantity(),
                    line.unitPrice(),
                    line.lineTotal()));
        }
        return List.copyOf(lines);
    }

    private static List<Reservation> reservations(CartOrderCheckoutData checkout) {
        return checkout.items().stream()
                .map(line -> new Reservation(line.bookId(), line.quantity()))
                .toList();
    }

    private OrderAddressData ownedAddress(UUID addressId) {
        return addressId == null ? null : addresses.getOwnedAddress(addressId);
    }

    private static void requireAddressIfPhysical(CartOrderCheckoutData checkout, OrderAddressData address) {
        if (address == null && checkout.items().stream().anyMatch(CartOrderCheckoutData.Line::physical)) {
            throw new RequestValidationException();
        }
    }

    private DeliveryEstimateData estimate(CartOrderCheckoutData checkout, OrderAddressData address) {
        if (!hasPhysicalItems(checkout) || address == null) {
            return null;
        }
        return fulfillment.estimate(address.postalCode(), address.countryCode()).orElse(null);
    }

    private static boolean hasPhysicalItems(CartOrderCheckoutData checkout) {
        return checkout.items().stream().anyMatch(CartOrderCheckoutData.Line::physical);
    }

    private static ShipmentData shipmentData(
            UUID orderId, OrderAddressData address, DeliveryEstimateData estimate) {
        return new ShipmentData(
                orderId,
                address.recipientName(),
                address.contactPhone(),
                address.addressLine1(),
                address.addressLine2(),
                address.locality(),
                address.region(),
                address.postalCode(),
                address.countryCode(),
                estimate == null ? null : estimate.estimatedDeliveryDate(),
                estimate == null ? null : estimate.zonePrefix());
    }

    private static OrderAddressSnapshot addressSnapshot(OrderAddressData address) {
        return new OrderAddressSnapshot(
                address.recipientName(),
                address.contactPhone(),
                address.addressLine1(),
                address.addressLine2(),
                address.locality(),
                address.region(),
                address.postalCode(),
                address.countryCode());
    }
}
