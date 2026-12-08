package com.bookworm.catalog.home;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class HomeSectionBookId implements Serializable {

    @Column(name = "section_key", nullable = false, length = 32)
    private String sectionKey;

    @Column(name = "book_id", nullable = false)
    private UUID bookId;

    protected HomeSectionBookId() {}

    public String sectionKey() {
        return sectionKey;
    }

    public UUID bookId() {
        return bookId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof HomeSectionBookId that)) {
            return false;
        }
        return Objects.equals(sectionKey, that.sectionKey) && Objects.equals(bookId, that.bookId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sectionKey, bookId);
    }
}
