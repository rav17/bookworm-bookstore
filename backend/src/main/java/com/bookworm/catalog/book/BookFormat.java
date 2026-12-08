package com.bookworm.catalog.book;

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
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "book_format")
public class BookFormat {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false, updatable = false)
    private Book book;

    @Column(name = "format_code", nullable = false, length = 32)
    private String formatCode;

    @Column(name = "price_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal priceAmount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_class", nullable = false, length = 16)
    private DeliveryClass deliveryClass;

    protected BookFormat() {}

    public UUID id() {
        return id;
    }

    public Book book() {
        return book;
    }

    public String formatCode() {
        return formatCode;
    }

    public BigDecimal priceAmount() {
        return priceAmount;
    }

    public String currencyCode() {
        return currencyCode;
    }

    public DeliveryClass deliveryClass() {
        return deliveryClass;
    }
}
