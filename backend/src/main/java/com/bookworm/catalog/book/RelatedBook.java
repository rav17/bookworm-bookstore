package com.bookworm.catalog.book;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "related_book")
public class RelatedBook {

    @EmbeddedId
    private RelatedBookId id;

    @MapsId("bookId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @MapsId("relatedBookId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "related_book_id", nullable = false, updatable = false)
    private Book relatedBook;

    @Column(name = "relation_type", nullable = false, length = 32)
    private String relationType;

    @Column(name = "display_order", nullable = false)
    private short displayOrder;

    protected RelatedBook() {}

    public RelatedBookId id() {
        return id;
    }

    public Book book() {
        return book;
    }

    public Book relatedBook() {
        return relatedBook;
    }

    public String relationType() {
        return relationType;
    }

    public short displayOrder() {
        return displayOrder;
    }
}
