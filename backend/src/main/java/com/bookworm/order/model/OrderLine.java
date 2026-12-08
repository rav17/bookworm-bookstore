package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_line")
public class OrderLine {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private Order order;

    @Column(name = "book_id", nullable = false, updatable = false)
    private UUID bookId;

    @Column(name = "book_format_id", nullable = false, updatable = false)
    private UUID bookFormatId;

    @Column(nullable = false, length = 250, updatable = false)
    private String title;

    @Column(name = "format_code", nullable = false, length = 32, updatable = false)
    private String formatCode;

    @Column(name = "delivery_class", nullable = false, length = 16, updatable = false)
    private String deliveryClass;

    @Column(nullable = false, updatable = false)
    private long quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 38, scale = 2, updatable = false)
    private BigDecimal lineTotal;

    protected OrderLine() {}

    OrderLine(Order order, Order.LineData line) {
        this.id = UUID.randomUUID();
        this.order = order;
        this.bookId = line.bookId();
        this.bookFormatId = line.bookFormatId();
        this.title = line.title();
        this.formatCode = line.formatCode();
        this.deliveryClass = line.deliveryClass();
        this.quantity = line.quantity();
        this.unitPrice = line.unitPrice();
        this.lineTotal = line.lineTotal();
    }

    public UUID bookId() {
        return bookId;
    }

    public UUID id() {
        return id;
    }

    public UUID bookFormatId() {
        return bookFormatId;
    }

    public String title() {
        return title;
    }

    public String formatCode() {
        return formatCode;
    }

    public String deliveryClass() {
        return deliveryClass;
    }

    public long quantity() {
        return quantity;
    }

    public BigDecimal unitPrice() {
        return unitPrice;
    }

    public BigDecimal lineTotal() {
        return lineTotal;
    }
}
