package com.bookworm.catalog.home;

import com.bookworm.catalog.book.Book;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "home_section_book")
public class HomeSectionBook {

    @EmbeddedId
    private HomeSectionBookId id;

    @MapsId("sectionKey")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_key", nullable = false, updatable = false)
    private HomeSection section;

    @MapsId("bookId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @Column(name = "display_order", nullable = false)
    private short displayOrder;

    protected HomeSectionBook() {}

    public HomeSectionBookId id() {
        return id;
    }

    public HomeSection section() {
        return section;
    }

    public Book book() {
        return book;
    }

    public short displayOrder() {
        return displayOrder;
    }
}
