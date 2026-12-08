package com.bookworm.cart.service;

import com.bookworm.cart.model.GuestCartTransfer;
import com.bookworm.cart.model.MemberCart;
import com.bookworm.cart.persistence.GuestCartTransferRepository;
import com.bookworm.cart.persistence.MemberCartRepository;
import com.bookworm.cart.session.GuestBasket;
import com.bookworm.cart.session.GuestCartSessionStore;
import com.bookworm.platform.error.ResourceConflictException;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@NamedInterface("cart-transfer")
public class CartTransferService {

    private static final String MEMBER_CART_UNIQUE_CONSTRAINT = "uq_cart_member_id";

    private final GuestCartTransferRepository transfers;
    private final MemberCartRepository carts;
    private final GuestCartSessionStore guestCarts;
    private final Clock clock;

    public CartTransferService(
            GuestCartTransferRepository transfers,
            MemberCartRepository carts,
            GuestCartSessionStore guestCarts,
            Clock clock) {
        this.transfers = transfers;
        this.carts = carts;
        this.guestCarts = guestCarts;
        this.clock = clock;
    }

    @Transactional
    public void transferGuestBasket(HttpSession session, UUID memberId) {
        Objects.requireNonNull(session);
        Objects.requireNonNull(memberId);
        GuestBasket basket = guestCarts.get(session).orElse(null);
        if (basket == null) {
            return;
        }

        int inserted = transfers.insertIfAbsent(basket.id(), memberId, clock.instant());
        if (inserted == 0) {
            GuestCartTransfer previous = transfers.findById(basket.id())
                    .orElseThrow(() -> new IllegalStateException("Guest-cart transfer marker was not found"));
            if (!previous.memberId().equals(memberId)) {
                throw new ResourceConflictException();
            }
            clearAfterCommit(session, basket.id());
            return;
        }

        MemberCart cart = carts.findByMemberId(memberId).orElseGet(() -> MemberCart.create(memberId, clock.instant()));
        for (var entry : basket.quantities().entrySet()) {
            long quantity = cart.lines().stream()
                    .filter(line -> line.bookFormatId().equals(entry.getKey()))
                    .mapToLong(line -> addQuantities(line.quantity(), entry.getValue()))
                    .findFirst()
                    .orElse(entry.getValue());
            cart.setQuantity(entry.getKey(), quantity, clock.instant());
        }

        try {
            carts.saveAndFlush(cart);
        } catch (OptimisticLockingFailureException conflict) {
            throw new ResourceConflictException();
        } catch (DataIntegrityViolationException conflict) {
            if (violatesConstraint(conflict, MEMBER_CART_UNIQUE_CONSTRAINT)) {
                throw new ResourceConflictException();
            }
            throw conflict;
        }
        clearAfterCommit(session, basket.id());
    }

    private static long addQuantities(long existing, long transferred) {
        try {
            return Math.addExact(existing, transferred);
        } catch (ArithmeticException overflow) {
            throw new ResourceConflictException();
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

    private void clearAfterCommit(HttpSession session, UUID basketId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Guest-cart transfer requires an active transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                guestCarts.clear(session, basketId);
            }
        });
    }
}
