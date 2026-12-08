package com.bookworm.catalog.book;

import com.bookworm.catalog.publisher.Publisher;
import com.bookworm.catalog.access.BookAccessPolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "book")
public class Book {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "title", nullable = false, length = 250)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "language_code", nullable = false, length = 8)
    private String languageCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_policy", nullable = false, length = 24)
    private BookAccessPolicy accessPolicy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publisher_id", nullable = false)
    private Publisher publisher;

    @Column(name = "display_rating", precision = 2, scale = 1)
    private BigDecimal displayRating;

    @Column(name = "display_copies_sold")
    private Long displayCopiesSold;

    @Column(name = "tentative_delivery_date")
    private LocalDate tentativeDeliveryDate;

    protected Book() {}

    public UUID id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public String languageCode() {
        return languageCode;
    }

    public BookAccessPolicy accessPolicy() {
        return accessPolicy;
    }

    public Publisher publisher() {
        return publisher;
    }

    public BigDecimal displayRating() {
        return displayRating;
    }

    public Long displayCopiesSold() {
        return displayCopiesSold;
    }

    public LocalDate tentativeDeliveryDate() {
        return tentativeDeliveryDate;
    }
}
