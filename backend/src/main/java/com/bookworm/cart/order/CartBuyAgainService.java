package com.bookworm.cart.order;

import com.bookworm.cart.model.CartLine;
import com.bookworm.cart.model.MemberCart;
import com.bookworm.cart.persistence.MemberCartRepository;
import com.bookworm.cart.service.CartService;
import com.bookworm.cart.web.CartResponseMapper;
import com.bookworm.catalog.book.CartOfferData;
import com.bookworm.catalog.book.CartOfferReadService;
import com.bookworm.contract.model.Cart;
import com.bookworm.contract.model.FieldError;
import com.bookworm.platform.error.BuyAgainUnavailableException;
import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.security.MemberPrincipal;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartBuyAgainService {

    private static final String OPERATION = "BUY_AGAIN";
    private static final String CURRENCY = "INR";
    private static final String CART_MEMBER_UNIQUE_CONSTRAINT = "uq_cart_member_id";

    private final MemberCartRepository carts;
    private final CartOfferReadService offers;
    private final CartService cartService;
    private final CartResponseMapper responses;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CartBuyAgainService(
            MemberCartRepository carts,
            CartOfferReadService offers,
            CartService cartService,
            CartResponseMapper responses,
            JdbcTemplate jdbc,
            Clock clock) {
        this.carts = carts;
        this.offers = offers;
        this.cartService = cartService;
        this.responses = responses;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public Cart merge(UUID memberId, String idempotencyKey, String fingerprint, CartBuyAgainData request) {
        requireCurrentMember(memberId);
        Optional<Cart> replay = replayIfPresent(memberId, idempotencyKey, fingerprint);
        if (replay.isPresent()) {
            return replay.orElseThrow();
        }

        MemberCart cart = carts.findForUpdateByMemberId(memberId).orElse(null);
        replay = replayIfPresent(memberId, idempotencyKey, fingerprint);
        if (replay.isPresent()) {
            return replay.orElseThrow();
        }

        Map<UUID, Long> additions = requestedQuantities(request.lines());
        List<UUID> formatIds = new ArrayList<>(additions.keySet());
        if (cart != null) {
            cart.lines().stream().map(CartLine::bookFormatId).forEach(formatIds::add);
        }
        Map<UUID, CartOfferData> currentOffers = offers.findByFormatIds(formatIds).stream()
                .collect(java.util.stream.Collectors.toMap(CartOfferData::bookFormatId, offer -> offer));

        Map<UUID, Long> quantitiesByFormat = currentQuantities(cart);
        Map<UUID, Long> quantitiesByBook = new HashMap<>();
        for (Map.Entry<UUID, Long> entry : quantitiesByFormat.entrySet()) {
            CartOfferData offer = currentOffers.get(entry.getKey());
            if (offer != null && CURRENCY.equals(offer.currency())) {
                quantitiesByBook.merge(offer.bookId(), entry.getValue(), CartBuyAgainService::safeAdd);
            }
        }

        Map<UUID, TreeSet<UUID>> requestedFormatsByBook = new HashMap<>();
        Map<UUID, String> unavailableFormats = new TreeMap<>();
        for (Map.Entry<UUID, Long> entry : additions.entrySet()) {
            CartOfferData offer = currentOffers.get(entry.getKey());
            if (offer == null || !CURRENCY.equals(offer.currency())) {
                unavailableFormats.put(entry.getKey(), "This format is no longer available.");
                continue;
            }
            requestedFormatsByBook.computeIfAbsent(offer.bookId(), ignored -> new TreeSet<>()).add(entry.getKey());
            quantitiesByBook.merge(offer.bookId(), entry.getValue(), CartBuyAgainService::safeAdd);
        }

        for (Map.Entry<UUID, TreeSet<UUID>> entry : requestedFormatsByBook.entrySet()) {
            CartOfferData representative = currentOffers.get(entry.getValue().first());
            if (quantitiesByBook.getOrDefault(entry.getKey(), 0L) > representative.availableQuantity()) {
                entry.getValue().forEach(formatId ->
                        unavailableFormats.put(formatId, "There is not enough shared stock for this selection."));
            }
        }
        if (!unavailableFormats.isEmpty()) {
            List<FieldError> errors = unavailableFormats.entrySet().stream()
                    .map(entry -> new FieldError("bookFormatId/" + entry.getKey(), entry.getValue()))
                    .toList();
            throw new BuyAgainUnavailableException(errors);
        }

        insertSubmission(memberId, idempotencyKey, fingerprint);
        if (cart == null) {
            cart = MemberCart.create(memberId, clock.instant());
        }
        for (Map.Entry<UUID, Long> entry : additions.entrySet()) {
            long newQuantity = safeAdd(quantitiesByFormat.getOrDefault(entry.getKey(), 0L), entry.getValue());
            cart.setQuantity(entry.getKey(), newQuantity, clock.instant());
        }
        try {
            carts.saveAndFlush(cart);
        } catch (OptimisticLockingFailureException conflict) {
            throw new ResourceConflictException();
        } catch (DataIntegrityViolationException conflict) {
            if (violatesConstraint(conflict, CART_MEMBER_UNIQUE_CONSTRAINT)) {
                throw new ResourceConflictException();
            }
            throw conflict;
        }
        return currentCart();
    }

    @Transactional(readOnly = true)
    public Optional<Cart> replay(UUID memberId, String idempotencyKey, String fingerprint) {
        requireCurrentMember(memberId);
        return replayIfPresent(memberId, idempotencyKey, fingerprint);
    }

    private Optional<Cart> replayIfPresent(UUID memberId, String idempotencyKey, String fingerprint) {
        List<String> storedFingerprints = jdbc.query(
                """
                SELECT request_fingerprint
                FROM cart_buy_again_submission
                WHERE member_id = ? AND operation = ? AND idempotency_key = ?
                """,
                (result, row) -> result.getString(1),
                memberId,
                OPERATION,
                idempotencyKey);
        if (storedFingerprints.isEmpty()) {
            return Optional.empty();
        }
        if (!storedFingerprints.getFirst().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException();
        }
        return Optional.of(currentCart());
    }

    private void insertSubmission(UUID memberId, String idempotencyKey, String fingerprint) {
        jdbc.update(
                """
                INSERT INTO cart_buy_again_submission
                    (id, member_id, operation, idempotency_key, request_fingerprint, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                memberId,
                OPERATION,
                idempotencyKey,
                fingerprint,
                Timestamp.from(clock.instant()));
    }

    private Cart currentCart() {
        return responses.toContract(cartService.getCart(null));
    }

    private static Map<UUID, Long> requestedQuantities(Collection<CartBuyAgainData.Line> lines) {
        if (lines.isEmpty()) {
            throw new RequestValidationException();
        }
        Map<UUID, Long> additions = new TreeMap<>();
        for (CartBuyAgainData.Line line : lines) {
            if (line.bookFormatId() == null || line.quantity() <= 0) {
                throw new IllegalStateException("Persisted order lines must have a format and positive quantity");
            }
            additions.merge(line.bookFormatId(), line.quantity(), CartBuyAgainService::safeAdd);
        }
        return additions;
    }

    private static Map<UUID, Long> currentQuantities(MemberCart cart) {
        Map<UUID, Long> quantities = new HashMap<>();
        if (cart != null) {
            cart.lines().forEach(line -> quantities.put(line.bookFormatId(), line.quantity()));
        }
        return quantities;
    }

    private static long safeAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    private static boolean violatesConstraint(Throwable failure, String expectedConstraint) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && expectedConstraint.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    private static void requireCurrentMember(UUID memberId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        if (!(authentication.getPrincipal() instanceof MemberPrincipal principal)
                || !principal.memberId().equals(memberId)) {
            throw new AccessDeniedException("The cart member does not match the authenticated member");
        }
    }
}
