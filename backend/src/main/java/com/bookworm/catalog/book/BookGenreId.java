package com.bookworm.catalog.book;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class BookGenreId implements Serializable {

    @Column(name = "book_id", nullable = false)
    private UUID bookId;

    @Column(name = "genre_id", nullable = false)
    private UUID genreId;

    protected BookGenreId() {}

    public UUID bookId() {
        return bookId;
    }

    public UUID genreId() {
        return genreId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BookGenreId that)) {
            return false;
        }
        return Objects.equals(bookId, that.bookId) && Objects.equals(genreId, that.genreId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bookId, genreId);
    }
}
