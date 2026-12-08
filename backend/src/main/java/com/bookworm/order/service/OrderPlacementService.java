package com.bookworm.order.service;

import com.bookworm.contract.model.CheckoutQuote;
import com.bookworm.contract.model.PlaceOrderRequest;
import com.bookworm.order.model.OrderSubmission;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.platform.security.MemberPrincipal;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class OrderPlacementService {

    private final OrderPlacementTransactionService transactions;

    public OrderPlacementService(OrderPlacementTransactionService transactions) {
        this.transactions = transactions;
    }

    public CheckoutQuote quote(UUID addressId) {
        return transactions.quote(currentMemberId(), addressId);
    }

    public com.bookworm.contract.model.Order place(String idempotencyKey, PlaceOrderRequest request) {
        UUID memberId = currentMemberId();
        String normalizedKey = IdempotencyKeyNormalizer.normalize(idempotencyKey);
        String requestFingerprint = fingerprintRequest(memberId, request);
        try {
            return transactions.place(memberId, normalizedKey, requestFingerprint, request);
        } catch (DataIntegrityViolationException duplicate) {
            Optional<com.bookworm.contract.model.Order> replay =
                    transactions.replay(memberId, normalizedKey, requestFingerprint);
            if (replay.isPresent()) {
                return replay.orElseThrow();
            }
            throw duplicate;
        }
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

    private static String fingerprintRequest(UUID memberId, PlaceOrderRequest request) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-place-order-v1");
            write(canonical, memberId.toString());
            write(canonical, request.getReviewToken());
            write(canonical, request.getAddressId() == null ? null : request.getAddressId().toString());
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the order request fingerprint", impossible);
        }
    }

    private static void write(DataOutputStream output, String value) throws IOException {
        if (value == null) {
            output.writeInt(-1);
            return;
        }
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }
}
