package com.bookworm.order.service;

import com.bookworm.cart.order.CartOrderAdjustmentData;
import com.bookworm.cart.order.CartOrderAdjustmentService;
import com.bookworm.catalog.order.CatalogOrderStockService;
import com.bookworm.catalog.order.CatalogOrderStockService.Reservation;
import com.bookworm.order.api.RefundWorkSourceType;
import com.bookworm.order.model.CancellationRequest;
import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderRefundWork;
import com.bookworm.order.model.OrderStatus;
import com.bookworm.order.persistence.CancellationRequestRepository;
import com.bookworm.order.persistence.OrderRefundWorkRepository;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.FulfillmentService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCancellationTransactionService {

    private static final Duration CANCELLATION_WINDOW = Duration.ofHours(48);

    private final OrderRepository orders;
    private final CancellationRequestRepository cancellations;
    private final OrderRefundWorkRepository refundWork;
    private final CatalogOrderStockService catalog;
    private final CartOrderAdjustmentService cart;
    private final FulfillmentService fulfillment;
    private final Clock clock;

    public OrderCancellationTransactionService(
            OrderRepository orders,
            CancellationRequestRepository cancellations,
            OrderRefundWorkRepository refundWork,
            CatalogOrderStockService catalog,
            CartOrderAdjustmentService cart,
            FulfillmentService fulfillment,
            Clock clock) {
        this.orders = orders;
        this.cancellations = cancellations;
        this.refundWork = refundWork;
        this.catalog = catalog;
        this.cart = cart;
        this.fulfillment = fulfillment;
        this.clock = clock;
    }

    @Transactional
    public CancellationRequest cancel(
            UUID memberId, UUID orderId, String idempotencyKey, String requestFingerprint) {
        Order order = orders.findForUpdateByIdAndMemberId(orderId, memberId)
                .orElseThrow(ResourceNotFoundException::new);
        var existing = cancellations.findByOrderIdAndMemberId(orderId, memberId);
        if (existing.isPresent()) {
            return existing.orElseThrow();
        }

        Instant now = clock.instant();
        Instant confirmedAt = order.confirmedAt();
        if (order.status() != OrderStatus.CONFIRMED
                || confirmedAt == null
                || now.isBefore(confirmedAt)
                || !now.isBefore(confirmedAt.plus(CANCELLATION_WINDOW))) {
            throw new ResourceConflictException();
        }
        Instant acceptedAt = now.truncatedTo(ChronoUnit.MICROS);
        if (!order.cancel(acceptedAt)) {
            throw new ResourceConflictException();
        }

        fulfillment.cancelReady(order.id());
        catalog.release(order.lines().stream()
                .map(line -> new Reservation(line.bookId(), line.quantity()))
                .toList());

        CancellationRequest cancellation = cancellations.saveAndFlush(new CancellationRequest(
                order.id(),
                memberId,
                idempotencyKey,
                requestFingerprint,
                acceptedAt,
                order.payable()));
        if (order.pointsUsed() > 0) {
            cart.restorePoints(new CartOrderAdjustmentData(
                    memberId,
                    order.id(),
                    CartOrderAdjustmentData.SourceType.CANCELLATION,
                    cancellation.id(),
                    order.pointsUsed()));
        }
        if (order.payable().signum() > 0) {
            refundWork.saveAndFlush(new OrderRefundWork(
                    order.id(),
                    RefundWorkSourceType.CANCELLATION,
                    cancellation.id(),
                    order.payable(),
                    acceptedAt));
        }
        return cancellation;
    }

    @Transactional(readOnly = true)
    public CancellationRequest get(UUID memberId, UUID orderId) {
        return cancellations.findByOrderIdAndMemberId(orderId, memberId)
                .orElseThrow(ResourceNotFoundException::new);
    }
}
