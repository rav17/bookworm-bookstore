package com.bookworm.member.address;

import com.bookworm.member.account.MemberAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "member_address",
        indexes = @Index(name = "idx_member_address_member_id", columnList = "member_id"))
public class MemberAddress {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, updatable = false)
    private MemberAccount member;

    @Column(name = "recipient_name", nullable = false, length = 120)
    private String recipientName;

    @Column(name = "contact_phone", nullable = false, length = 32)
    private String contactPhone;

    @Column(name = "address_line_1", nullable = false, length = 200)
    private String addressLine1;

    @Column(name = "address_line_2", length = 200)
    private String addressLine2;

    @Column(name = "locality", nullable = false, length = 120)
    private String locality;

    @Column(name = "region", nullable = false, length = 120)
    private String region;

    @Column(name = "postal_code", nullable = false, length = 32)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2)
    @JdbcTypeCode(SqlTypes.CHAR)
    private String countryCode;

    @Column(name = "label", length = 60)
    private String label;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MemberAddress() {}

    MemberAddress(
            UUID id,
            MemberAccount member,
            CreateMemberAddressCommand command,
            Instant timestamp) {
        this.id = id;
        this.member = member;
        this.recipientName = command.recipientName().strip();
        this.contactPhone = command.contactPhone();
        this.addressLine1 = command.addressLine1();
        this.addressLine2 = command.addressLine2();
        this.locality = command.locality();
        this.region = command.region();
        this.postalCode = command.postalCode();
        this.countryCode = command.countryCode();
        this.label = command.label();
        this.isDefault = false;
        this.createdAt = timestamp;
        this.updatedAt = timestamp;
    }

    MemberAddressData toData() {
        return new MemberAddressData(
                id,
                recipientName,
                contactPhone,
                addressLine1,
                addressLine2,
                locality,
                region,
                postalCode,
                countryCode,
                label,
                isDefault,
                createdAt,
                updatedAt);
    }

    void update(UpdateMemberAddressCommand command, Instant timestamp) {
        if (command.recipientName() != null) {
            recipientName = command.recipientName().strip();
        }
        if (command.contactPhone() != null) {
            contactPhone = command.contactPhone();
        }
        if (command.addressLine1() != null) {
            addressLine1 = command.addressLine1();
        }
        if (command.addressLine2() != null) {
            addressLine2 = command.addressLine2();
        }
        if (command.locality() != null) {
            locality = command.locality();
        }
        if (command.region() != null) {
            region = command.region();
        }
        if (command.postalCode() != null) {
            postalCode = command.postalCode();
        }
        if (command.countryCode() != null) {
            countryCode = command.countryCode();
        }
        if (command.label() != null) {
            label = command.label();
        }
        updatedAt = timestamp;
    }

    void setDefault(boolean isDefault, Instant timestamp) {
        this.isDefault = isDefault;
        this.updatedAt = timestamp;
    }
}
