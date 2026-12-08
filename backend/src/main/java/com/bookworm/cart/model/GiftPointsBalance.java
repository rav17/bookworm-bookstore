package com.bookworm.cart.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "gift_points_balance")
public class GiftPointsBalance {

    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "available_points", nullable = false)
    private long availablePoints;

    @Version
    @Column(nullable = false)
    private long version;

    protected GiftPointsBalance() {}

    public GiftPointsBalance(UUID memberId, long availablePoints) {
        this.memberId = Objects.requireNonNull(memberId);
        if (availablePoints < 0) {
            throw new IllegalArgumentException("Available points must not be negative");
        }
        this.availablePoints = availablePoints;
    }

    public UUID memberId() {
        return memberId;
    }

    public long availablePoints() {
        return availablePoints;
    }
}
