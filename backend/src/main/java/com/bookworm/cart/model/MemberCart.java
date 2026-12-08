package com.bookworm.cart.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Entity
@Table(name = "cart")
public class MemberCart {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "coupon_id")
    private UUID couponId;

    @Column(name = "points_selected", nullable = false)
    private long pointsSelected;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<CartLine> lines = new ArrayList<>();

    protected MemberCart() {}

    public static MemberCart create(UUID memberId, Instant now) {
        MemberCart cart = new MemberCart();
        cart.id = UUID.randomUUID();
        cart.memberId = memberId;
        cart.createdAt = now;
        cart.updatedAt = now;
        return cart;
    }

    public UUID id() {
        return id;
    }

    public UUID memberId() {
        return memberId;
    }

    public UUID couponId() {
        return couponId;
    }

    public long pointsSelected() {
        return pointsSelected;
    }

    public List<CartLine> lines() {
        return List.copyOf(lines);
    }

    public void setQuantity(UUID bookFormatId, long quantity, Instant now) {
        Optional<CartLine> existing = lines.stream()
                .filter(line -> line.bookFormatId().equals(bookFormatId))
                .findFirst();
        if (existing.isPresent()) {
            existing.orElseThrow().setQuantity(quantity);
        } else {
            lines.add(new CartLine(this, bookFormatId, quantity));
        }
        updatedAt = now;
    }

    public void removeLine(UUID bookFormatId, Instant now) {
        boolean removed = lines.removeIf(line -> line.bookFormatId().equals(bookFormatId));
        if (removed) {
            updatedAt = now;
        }
    }

    public void setCouponId(UUID couponId, Instant now) {
        this.couponId = couponId;
        updatedAt = now;
    }

    public void setPointsSelected(long pointsSelected, Instant now) {
        this.pointsSelected = pointsSelected;
        updatedAt = now;
    }
}
