package com.bookworm.catalog.book;

import com.bookworm.catalog.category.Genre;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "book_genre")
public class BookGenre {

    @EmbeddedId
    private BookGenreId id;

    @MapsId("bookId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @MapsId("genreId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "genre_id", nullable = false, updatable = false)
    private Genre genre;

    protected BookGenre() {}

    public BookGenreId id() {
        return id;
    }

    public Book book() {
        return book;
    }

    public Genre genre() {
        return genre;
    }
}
