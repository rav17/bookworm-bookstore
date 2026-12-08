package com.bookworm.order.service;

import com.bookworm.order.mapping.OrderCancellationResponseMapper;
import com.bookworm.order.model.CancellationRequest;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.platform.security.MemberPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class OrderCancellationService {

    private final OrderCancellationTransactionService transactions;
    private final OrderCancellationResponseMapper responses;

    public OrderCancellationService(
            OrderCancellationTransactionService transactions, OrderCancellationResponseMapper responses) {
        this.transactions = transactions;
        this.responses = responses;
    }

    public com.bookworm.contract.model.OrderCancellation cancel(String idempotencyKey, UUID orderId) {
        UUID memberId = currentMemberId();
        String normalizedKey = IdempotencyKeyNormalizer.normalize(idempotencyKey);
        String fingerprint = fingerprint(memberId, orderId);
        CancellationRequest cancellation =
                transactions.cancel(memberId, orderId, normalizedKey, fingerprint);
        return responses.toContract(cancellation);
    }

    public com.bookworm.contract.model.OrderCancellation get(UUID orderId) {
        return responses.toContract(transactions.get(currentMemberId(), orderId));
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

    private static String fingerprint(UUID memberId, UUID orderId) {
        try {
            String canonical = "bookworm-cancel-order-v1|" + memberId + "|" + orderId;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the cancellation request fingerprint", impossible);
        }
    }
}
