package com.bookworm.catalog.book;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class BookCategoryId implements Serializable {

    @Column(name = "book_id", nullable = false)
    private UUID bookId;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    protected BookCategoryId() {}

    public UUID bookId() {
        return bookId;
    }

    public UUID categoryId() {
        return categoryId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BookCategoryId that)) {
            return false;
        }
        return Objects.equals(bookId, that.bookId) && Objects.equals(categoryId, that.categoryId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bookId, categoryId);
    }
}
