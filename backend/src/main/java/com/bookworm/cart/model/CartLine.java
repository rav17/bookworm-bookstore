package com.bookworm.cart.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "cart_line")
public class CartLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false, updatable = false)
    private MemberCart cart;

    @Column(name = "book_format_id", nullable = false, updatable = false)
    private UUID bookFormatId;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    protected CartLine() {}

    CartLine(MemberCart cart, UUID bookFormatId, long quantity) {
        this.id = UUID.randomUUID();
        this.cart = cart;
        this.bookFormatId = bookFormatId;
        setQuantity(quantity);
    }

    public UUID id() {
        return id;
    }

    public UUID bookFormatId() {
        return bookFormatId;
    }

    public long quantity() {
        return quantity;
    }

    public void setQuantity(long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Cart quantity must be positive");
        }
        this.quantity = quantity;
    }
}
