package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_status_history")
public class OrderStatusHistory {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private Order order;

    @Column(nullable = false, length = 32, updatable = false)
    private String status;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected OrderStatusHistory() {}

    OrderStatusHistory(Order order, OrderStatus status, Instant changedAt) {
        this.id = UUID.randomUUID();
        this.order = order;
        this.status = status.name();
        this.changedAt = changedAt;
    }

    public String status() {
        return status;
    }

    public Instant changedAt() {
        return changedAt;
    }
}
