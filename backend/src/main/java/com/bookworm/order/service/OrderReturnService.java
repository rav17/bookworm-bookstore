package com.bookworm.order.service;

import com.bookworm.contract.model.OrderReturn;
import com.bookworm.contract.model.OrderReturnPage;
import com.bookworm.contract.model.ReturnRequestInput;
import com.bookworm.contract.model.ReturnRequestInputLinesInner;
import com.bookworm.order.mapping.OrderReturnResponseMapper;
import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderLine;
import com.bookworm.order.model.OrderStatus;
import com.bookworm.order.model.ReturnRequest;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.order.persistence.ReturnLineRepository;
import com.bookworm.order.persistence.ReturnRequestRepository;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.platform.security.MemberPrincipal;
import com.bookworm.shipping.api.FulfillmentService;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderReturnService {

    private final OrderRepository orders;
    private final ReturnRequestRepository requests;
    private final ReturnLineRepository lines;
    private final FulfillmentService fulfillment;
    private final OrderReturnResponseMapper responses;
    private final Clock clock;

    public OrderReturnService(
            OrderRepository orders,
            ReturnRequestRepository requests,
            ReturnLineRepository lines,
            FulfillmentService fulfillment,
            OrderReturnResponseMapper responses,
            Clock clock) {
        this.orders = orders;
        this.requests = requests;
        this.lines = lines;
        this.fulfillment = fulfillment;
        this.responses = responses;
        this.clock = clock;
    }

    @Transactional
    public OrderReturn request(String idempotencyKey, UUID orderId, ReturnRequestInput input) {
        UUID memberId = currentMemberId();
        String key = IdempotencyKeyNormalizer.normalize(idempotencyKey);
        String fingerprint = fingerprint(memberId, orderId, input);
        Order order = orders.findForUpdateByIdAndMemberId(orderId, memberId)
                .orElseThrow(ResourceNotFoundException::new);

        var byKey = requests.findByOrderIdAndMemberIdAndIdempotencyKey(orderId, memberId, key);
        if (byKey.isPresent()) {
            ReturnRequest existing = byKey.orElseThrow();
            if (!existing.requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            return responses.toContract(existing);
        }
        var byFingerprint = requests.findByOrderIdAndRequestFingerprint(orderId, fingerprint);
        if (byFingerprint.isPresent()) {
            return responses.toContract(byFingerprint.orElseThrow());
        }

        Instant now = clock.instant();
        if (order.status() != OrderStatus.DELIVERED || !withinReturnWindow(order, now)) {
            throw new ResourceConflictException();
        }
        String instructions = fulfillment.returnInstructions().orElseThrow(ResourceConflictException::new);
        List<ReturnRequest.LineData> selectedLines = validateLines(order, input);
        ReturnRequest request = requests.saveAndFlush(new ReturnRequest(
                orderId,
                memberId,
                key,
                fingerprint,
                input.getReason().getValue(),
                now,
                instructions,
                selectedLines));
        fulfillment.createReturnShipment(request.id(), instructions);
        return responses.toContract(request);
    }

    @Transactional(readOnly = true)
    public OrderReturnPage list(UUID orderId) {
        UUID memberId = currentMemberId();
        if (!orders.existsByIdAndMemberId(orderId, memberId)) {
            throw new ResourceNotFoundException();
        }
        return new OrderReturnPage(requests.findAllByOrderIdAndMemberIdOrderByRequestedAtAscIdAsc(orderId, memberId)
                .stream()
                .map(responses::toContract)
                .toList());
    }

    private List<ReturnRequest.LineData> validateLines(Order order, ReturnRequestInput input) {
        if (input.getLines() == null || input.getLines().isEmpty() || input.getLines().size() > 100) {
            throw new RequestValidationException();
        }
        Map<UUID, OrderLine> orderLines = order.lines().stream()
                .collect(Collectors.toMap(OrderLine::bookFormatId, line -> line));
        Set<UUID> selectedFormats = new HashSet<>();
        List<ReturnRequest.LineData> result = new ArrayList<>();
        for (var requested : input.getLines()) {
            if (requested == null || requested.getBookFormatId() == null || requested.getQuantity() == null
                    || requested.getQuantity() < 1 || !selectedFormats.add(requested.getBookFormatId())) {
                throw new RequestValidationException();
            }
            OrderLine orderLine = orderLines.get(requested.getBookFormatId());
            if (orderLine == null || !"PHYSICAL".equals(orderLine.deliveryClass())) {
                throw new ResourceConflictException();
            }
            long alreadyRequested = lines.requestedQuantityForActiveReturns(orderLine.id());
            long newTotal;
            try {
                newTotal = Math.addExact(alreadyRequested, requested.getQuantity().longValue());
            } catch (ArithmeticException overflow) {
                throw new RequestValidationException();
            }
            if (newTotal > orderLine.quantity()) {
                throw new ResourceConflictException();
            }
            result.add(new ReturnRequest.LineData(orderLine.id(), orderLine.bookFormatId(), requested.getQuantity()));
        }
        result.sort(Comparator.comparing(ReturnRequest.LineData::bookFormatId));
        return List.copyOf(result);
    }

    private static boolean withinReturnWindow(Order order, Instant now) {
        Instant deliveredAt = order.statusHistory().stream()
                .filter(change -> OrderStatus.DELIVERED.name().equals(change.status()))
                .map(com.bookworm.order.model.OrderStatusHistory::changedAt)
                .reduce((first, second) -> second)
                .orElse(null);
        if (deliveredAt == null) {
            return false;
        }
        var deliveryDate = deliveredAt.atZone(ZoneOffset.UTC).toLocalDate();
        var requestDate = now.atZone(ZoneOffset.UTC).toLocalDate();
        return !requestDate.isBefore(deliveryDate) && !requestDate.isAfter(deliveryDate.plusDays(7));
    }

    private static UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        if (authentication.getPrincipal() instanceof MemberPrincipal principal) {
            return principal.memberId();
        }
        throw new AccessDeniedException("The authenticated principal is not a member");
    }

    private static String fingerprint(UUID memberId, UUID orderId, ReturnRequestInput input) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-return-request-v1");
            write(canonical, memberId.toString());
            write(canonical, orderId.toString());
            write(canonical, input.getReason().getValue());
            List<ReturnRequestInputLinesInner> sorted = input.getLines().stream()
                    .sorted(Comparator.comparing(line -> line.getBookFormatId().toString()))
                    .toList();
            write(canonical, sorted.size());
            for (ReturnRequestInputLinesInner line : sorted) {
                write(canonical, line.getBookFormatId().toString());
                write(canonical, line.getQuantity());
            }
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the return request", impossible);
        }
    }

    private static void write(DataOutputStream output, String value) throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private static void write(DataOutputStream output, int value) throws IOException {
        output.writeInt(value);
    }
}
