package com.bookworm.catalog.book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "book_stock")
public class BookStock {

    @Id
    @Column(name = "book_id", nullable = false, updatable = false)
    private UUID bookId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @Column(name = "available_quantity", nullable = false)
    private int availableQuantity;

    protected BookStock() {}

    public UUID bookId() {
        return bookId;
    }

    public Book book() {
        return book;
    }

    public int availableQuantity() {
        return availableQuantity;
    }
}
