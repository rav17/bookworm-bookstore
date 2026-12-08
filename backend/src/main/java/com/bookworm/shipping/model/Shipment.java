package com.bookworm.shipping.model;

import com.bookworm.shipping.api.ShipmentData;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "shipment")
public class Shipment {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ShipmentStatus status;

    @Column(name = "recipient_name", nullable = false, length = 120, updatable = false)
    private String recipientName;

    @Column(name = "contact_phone", nullable = false, length = 32, updatable = false)
    private String contactPhone;

    @Column(name = "address_line_1", nullable = false, length = 200, updatable = false)
    private String addressLine1;

    @Column(name = "address_line_2", length = 200, updatable = false)
    private String addressLine2;

    @Column(nullable = false, length = 120, updatable = false)
    private String locality;

    @Column(nullable = false, length = 120, updatable = false)
    private String region;

    @Column(name = "postal_code", nullable = false, length = 32, updatable = false)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2, updatable = false)
    private String countryCode;

    @Column(name = "estimated_delivery_date", updatable = false)
    private LocalDate estimatedDeliveryDate;

    @Column(name = "zone_prefix", length = 6, updatable = false)
    private String zonePrefix;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Shipment() {}

    public Shipment(ShipmentData data, Instant createdAt) {
        Objects.requireNonNull(data);
        this.id = UUID.randomUUID();
        this.orderId = Objects.requireNonNull(data.orderId());
        this.status = ShipmentStatus.PENDING_PAYMENT;
        this.recipientName = Objects.requireNonNull(data.recipientName());
        this.contactPhone = Objects.requireNonNull(data.contactPhone());
        this.addressLine1 = Objects.requireNonNull(data.addressLine1());
        this.addressLine2 = data.addressLine2();
        this.locality = Objects.requireNonNull(data.locality());
        this.region = Objects.requireNonNull(data.region());
        this.postalCode = Objects.requireNonNull(data.postalCode());
        this.countryCode = Objects.requireNonNull(data.countryCode());
        this.estimatedDeliveryDate = data.estimatedDeliveryDate();
        this.zonePrefix = data.zonePrefix();
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public ShipmentStatus status() {
        return status;
    }

    public LocalDate estimatedDeliveryDate() {
        return estimatedDeliveryDate;
    }

    public boolean activate(Instant now) {
        Objects.requireNonNull(now);
        if (status != ShipmentStatus.PENDING_PAYMENT) {
            return false;
        }
        status = ShipmentStatus.READY;
        updatedAt = now;
        return true;
    }

    public boolean cancelReady(Instant now) {
        Objects.requireNonNull(now);
        if (status != ShipmentStatus.READY) {
            return false;
        }
        status = ShipmentStatus.CANCELLED;
        updatedAt = now;
        return true;
    }

    public boolean cancelBeforeShipment(Instant now) {
        Objects.requireNonNull(now);
        if (status != ShipmentStatus.PENDING_PAYMENT && status != ShipmentStatus.READY) {
            return false;
        }
        status = ShipmentStatus.CANCELLED;
        updatedAt = now;
        return true;
    }

    public boolean markShipped(Instant now) {
        Objects.requireNonNull(now);
        if (status != ShipmentStatus.READY) {
            return false;
        }
        status = ShipmentStatus.SHIPPED;
        updatedAt = now;
        return true;
    }

    public boolean markDelivered(Instant now) {
        Objects.requireNonNull(now);
        if (status != ShipmentStatus.SHIPPED) {
            return false;
        }
        status = ShipmentStatus.DELIVERED;
        updatedAt = now;
        return true;
    }
}
