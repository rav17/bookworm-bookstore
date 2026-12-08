package com.bookworm.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Embeddable
public class OrderAddressSnapshot {

    @Column(name = "recipient_name", length = 120)
    private String recipientName;

    @Column(name = "contact_phone", length = 32)
    private String contactPhone;

    @Column(name = "address_line_1", length = 200)
    private String addressLine1;

    @Column(name = "address_line_2", length = 200)
    private String addressLine2;

    @Column(name = "locality", length = 120)
    private String locality;

    @Column(name = "region", length = 120)
    private String region;

    @Column(name = "postal_code", length = 32)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", length = 2)
    private String countryCode;

    protected OrderAddressSnapshot() {}

    public OrderAddressSnapshot(
            String recipientName,
            String contactPhone,
            String addressLine1,
            String addressLine2,
            String locality,
            String region,
            String postalCode,
            String countryCode) {
        this.recipientName = recipientName;
        this.contactPhone = contactPhone;
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.locality = locality;
        this.region = region;
        this.postalCode = postalCode;
        this.countryCode = countryCode;
    }

    public String recipientName() {
        return recipientName;
    }

    public String contactPhone() {
        return contactPhone;
    }

    public String addressLine1() {
        return addressLine1;
    }

    public String addressLine2() {
        return addressLine2;
    }

    public String locality() {
        return locality;
    }

    public String region() {
        return region;
    }

    public String postalCode() {
        return postalCode;
    }

    public String countryCode() {
        return countryCode;
    }
}
