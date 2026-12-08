package com.bookworm.order.service;

import com.bookworm.cart.order.CartOrderAdjustmentData;
import com.bookworm.cart.order.CartOrderAdjustmentService;
import com.bookworm.order.api.RefundWorkSourceType;
import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderRefundWork;
import com.bookworm.order.model.ReturnDecisionEvent;
import com.bookworm.order.model.ReturnLine;
import com.bookworm.order.model.ReturnRequest;
import com.bookworm.order.model.ReturnRequestStatus;
import com.bookworm.order.mapping.OrderReturnResponseMapper;
import com.bookworm.order.persistence.OrderRefundWorkRepository;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.order.persistence.ReturnDecisionEventRepository;
import com.bookworm.order.persistence.ReturnLineRepository;
import com.bookworm.order.persistence.ReturnRequestRepository;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.shipping.api.FulfillmentService;
import com.bookworm.shipping.api.ReturnShipmentProgressData;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderReturnOperationsService {

    private final OrderRepository orders;
    private final ReturnRequestRepository requests;
    private final ReturnLineRepository lines;
    private final ReturnDecisionEventRepository decisions;
    private final OrderRefundWorkRepository refundWork;
    private final CartOrderAdjustmentService cart;
    private final FulfillmentService fulfillment;
    private final ReturnValueAllocator allocator;
    private final OrderReturnResponseMapper responses;
    private final Clock clock;

    public OrderReturnOperationsService(
            OrderRepository orders,
            ReturnRequestRepository requests,
            ReturnLineRepository lines,
            ReturnDecisionEventRepository decisions,
            OrderRefundWorkRepository refundWork,
            CartOrderAdjustmentService cart,
            FulfillmentService fulfillment,
            ReturnValueAllocator allocator,
            OrderReturnResponseMapper responses,
            Clock clock) {
        this.orders = orders;
        this.requests = requests;
        this.lines = lines;
        this.decisions = decisions;
        this.refundWork = refundWork;
        this.cart = cart;
        this.fulfillment = fulfillment;
        this.allocator = allocator;
        this.responses = responses;
        this.clock = clock;
    }

    @Transactional
    public com.bookworm.contract.model.OrderReturn recordShipmentProgress(
            UUID returnId, UUID operatorId, String structuredKey, String status, String reference) {
        ReturnRequest request = lockRequestAndOrder(returnId);
        ReturnShipmentProgressData progress = fulfillment.recordReturnProgress(
                returnId,
                operatorId,
                IdempotencyKeyNormalizer.normalize(structuredKey),
                status,
                reference);
        if (progress.newlyRecorded()) {
            if ("IN_TRANSIT".equals(progress.status())) {
                request.markInTransit();
            } else if ("RECEIVED".equals(progress.status())) {
                request.markReceived();
            } else {
                throw new ResourceConflictException();
            }
        }
        return responses.toContract(request);
    }

    @Transactional
    public com.bookworm.contract.model.OrderReturn decide(
            UUID returnId, UUID operatorId, String structuredKey, String decision) {
        ReturnRequest request = lockRequestAndOrder(returnId);
        String key = IdempotencyKeyNormalizer.normalize(structuredKey);
        String fingerprint = decisionFingerprint(decision);
        var existing = decisions.findByReturnRequestIdAndOperatorMemberIdAndIdempotencyKey(
                returnId, operatorId, key);
        if (existing.isPresent()) {
            if (!existing.orElseThrow().requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            return responses.toContract(request);
        }
        if (decisions.existsByReturnRequestId(returnId)) {
            throw new ResourceConflictException();
        }
        if (request.status() != ReturnRequestStatus.RECEIVED) {
            throw new ResourceConflictException();
        }
        if (!"ACCEPTED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new ResourceConflictException();
        }

        if ("REJECTED".equals(decision)) {
            request.reject();
            fulfillment.closeReturnShipment(returnId);
        } else {
            accept(request);
            fulfillment.closeReturnShipment(returnId);
        }
        decisions.saveAndFlush(new ReturnDecisionEvent(
                returnId, operatorId, key, fingerprint, decision, clock.instant()));
        return responses.toContract(request);
    }

    private void accept(ReturnRequest request) {
        Order order = orders.findForUpdateById(request.orderId()).orElseThrow(ResourceNotFoundException::new);
        Map<UUID, com.bookworm.order.model.OrderLine> orderLines = order.lines().stream()
                .collect(Collectors.toMap(com.bookworm.order.model.OrderLine::id, line -> line));
        java.math.BigDecimal returnedSubtotal = request.lines().stream()
                .map(line -> {
                    var orderLine = orderLines.get(line.orderLineId());
                    if (orderLine == null) {
                        throw new IllegalStateException("A return line refers to a missing order line");
                    }
                    return orderLine.unitPrice().multiply(java.math.BigDecimal.valueOf(line.requestedQuantity()));
                })
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        java.math.BigDecimal previousSubtotal = lines.previouslyReturnedSubtotal(order.id());
        java.math.BigDecimal previousCash = lines.previouslyAllocatedCash(order.id());
        ReturnValueAllocator.Allocation allocation = allocator.allocate(
                order.subtotal(),
                order.couponDiscount(),
                order.tax(),
                order.pointsUsed(),
                returnedSubtotal,
                previousSubtotal,
                previousCash);

        request.accept(allocation.cashRefund(), allocation.points());
        allocateAcrossLines(request.lines(), orderLines, returnedSubtotal, allocation);
        if (allocation.points() > 0) {
            cart.restorePoints(new CartOrderAdjustmentData(
                    request.memberId(),
                    order.id(),
                    CartOrderAdjustmentData.SourceType.RETURN,
                    request.id(),
                    allocation.points()));
        }
        if (allocation.cashRefund().signum() > 0) {
            refundWork.saveAndFlush(new OrderRefundWork(
                    order.id(),
                    RefundWorkSourceType.RETURN,
                    request.id(),
                    allocation.cashRefund(),
                    clock.instant()));
        }
    }

    private static void allocateAcrossLines(
            java.util.List<ReturnLine> returnLines,
            Map<UUID, com.bookworm.order.model.OrderLine> orderLines,
            java.math.BigDecimal returnedSubtotal,
            ReturnValueAllocator.Allocation total) {
        java.math.BigDecimal remainingCash = total.cashRefund();
        long remainingPoints = total.points();
        for (int index = 0; index < returnLines.size(); index++) {
            ReturnLine line = returnLines.get(index);
            java.math.BigDecimal lineSubtotal = orderLines.get(line.orderLineId())
                    .unitPrice()
                    .multiply(java.math.BigDecimal.valueOf(line.requestedQuantity()));
            boolean last = index == returnLines.size() - 1;
            java.math.BigDecimal lineCash = last
                    ? remainingCash
                    : total.cashRefund().multiply(lineSubtotal).divide(returnedSubtotal, 2, java.math.RoundingMode.HALF_UP)
                            .min(remainingCash);
            long linePoints = last
                    ? remainingPoints
                    : java.math.BigDecimal.valueOf(total.points())
                            .multiply(lineSubtotal)
                            .divide(returnedSubtotal, 0, java.math.RoundingMode.HALF_UP)
                            .longValueExact();
            linePoints = Math.min(linePoints, remainingPoints);
            line.allocate(lineCash, linePoints);
            remainingCash = remainingCash.subtract(lineCash);
            remainingPoints -= linePoints;
        }
    }

    private ReturnRequest lockRequestAndOrder(UUID returnId) {
        ReturnRequest reference = requests.findById(returnId).orElseThrow(ResourceNotFoundException::new);
        orders.findForUpdateById(reference.orderId()).orElseThrow(ResourceNotFoundException::new);
        return requests.findForUpdateById(returnId).orElseThrow(ResourceNotFoundException::new);
    }

    private static String decisionFingerprint(String decision) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            byte[] domain = "bookworm-return-decision-v1".getBytes(StandardCharsets.UTF_8);
            canonical.writeInt(domain.length);
            canonical.write(domain);
            byte[] value = decision.getBytes(StandardCharsets.UTF_8);
            canonical.writeInt(value.length);
            canonical.write(value);
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the return decision", impossible);
        }
    }
}
