package com.bookworm.order.service;

import com.bookworm.cart.order.CartBuyAgainData;
import com.bookworm.cart.order.CartBuyAgainService;
import com.bookworm.contract.model.Cart;
import com.bookworm.order.model.Order;
import com.bookworm.order.model.OrderLine;
import com.bookworm.order.model.OrderStatus;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.platform.security.MemberPrincipal;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class OrderBuyAgainService {

    private final OrderRepository orders;
    private final CartBuyAgainService carts;

    public OrderBuyAgainService(OrderRepository orders, CartBuyAgainService carts) {
        this.orders = orders;
        this.carts = carts;
    }

    public Cart buyAgain(String structuredKey, UUID orderId) {
        UUID memberId = currentMemberId();
        String idempotencyKey = IdempotencyKeyNormalizer.normalize(structuredKey);
        Order order = orders.findWithLinesByIdAndMemberId(orderId, memberId)
                .orElseThrow(ResourceNotFoundException::new);
        if (order.status() != OrderStatus.CONFIRMED) {
            throw new ResourceConflictException();
        }

        List<OrderLine> sourceLines = order.lines();
        if (sourceLines.isEmpty()) {
            throw new ResourceConflictException();
        }
        CartBuyAgainData request = new CartBuyAgainData(sourceLines.stream()
                .map(line -> new CartBuyAgainData.Line(line.bookFormatId(), line.quantity()))
                .toList());
        String fingerprint = fingerprint(memberId, order, sourceLines);
        try {
            return carts.merge(memberId, idempotencyKey, fingerprint, request);
        } catch (DataIntegrityViolationException duplicate) {
            Optional<Cart> replay = carts.replay(memberId, idempotencyKey, fingerprint);
            if (replay.isPresent()) {
                return replay.orElseThrow();
            }
            throw duplicate;
        }
    }

    private static String fingerprint(UUID memberId, Order order, List<OrderLine> lines) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-buy-again-v1");
            write(canonical, memberId.toString());
            write(canonical, order.id().toString());
            write(canonical, lines.size());
            for (OrderLine line : lines.stream()
                    .sorted(java.util.Comparator.comparing(OrderLine::bookFormatId))
                    .toList()) {
                write(canonical, line.bookId().toString());
                write(canonical, line.bookFormatId().toString());
                write(canonical, line.title());
                write(canonical, line.formatCode());
                write(canonical, line.deliveryClass());
                write(canonical, line.quantity());
                write(canonical, line.unitPrice().toPlainString());
            }
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the Buy Again request fingerprint", impossible);
        }
    }

    private static void write(DataOutputStream output, String value) throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private static void write(DataOutputStream output, long value) throws IOException {
        output.writeLong(value);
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
}
