package com.bookworm.catalog.book;

import com.bookworm.catalog.author.Author;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "book_author")
public class BookAuthor {

    @EmbeddedId
    private BookAuthorId id;

    @MapsId("bookId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @MapsId("authorId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false)
    private Author author;

    @Column(name = "display_order", nullable = false)
    private short displayOrder;

    protected BookAuthor() {}

    public BookAuthorId id() {
        return id;
    }

    public Book book() {
        return book;
    }

    public Author author() {
        return author;
    }

    public short displayOrder() {
        return displayOrder;
    }
}
