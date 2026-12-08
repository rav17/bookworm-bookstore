package com.bookworm.catalog.book;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class RelatedBookId implements Serializable {

    @Column(name = "book_id", nullable = false)
    private UUID bookId;

    @Column(name = "related_book_id", nullable = false)
    private UUID relatedBookId;

    protected RelatedBookId() {}

    public UUID bookId() {
        return bookId;
    }

    public UUID relatedBookId() {
        return relatedBookId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RelatedBookId that)) {
            return false;
        }
        return Objects.equals(bookId, that.bookId) && Objects.equals(relatedBookId, that.relatedBookId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bookId, relatedBookId);
    }
}
