package com.bookworm.cart.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "guest_cart_transfer")
public class GuestCartTransfer {

    @Id
    @Column(name = "guest_basket_id", nullable = false, updatable = false)
    private UUID guestBasketId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "transferred_at", nullable = false, updatable = false)
    private Instant transferredAt;

    protected GuestCartTransfer() {}

    public GuestCartTransfer(UUID guestBasketId, UUID memberId, Instant transferredAt) {
        this.guestBasketId = guestBasketId;
        this.memberId = memberId;
        this.transferredAt = transferredAt;
    }

    public UUID guestBasketId() {
        return guestBasketId;
    }

    public UUID memberId() {
        return memberId;
    }
}
