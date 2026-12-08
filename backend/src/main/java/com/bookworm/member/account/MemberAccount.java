package com.bookworm.member.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "member_account")
public class MemberAccount {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "username", nullable = false, length = 32, unique = true)
    private String username;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private MemberAccountStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "member_account_role",
            joinColumns = @JoinColumn(name = "member_id"),
            inverseJoinColumns = @JoinColumn(name = "role_code"))
    private Set<MemberRole> roles = new HashSet<>();

    protected MemberAccount() {}

    MemberAccount(
            UUID id,
            String username,
            String contactEmail,
            String passwordHash,
            MemberAccountStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.username = username;
        this.contactEmail = contactEmail;
        this.passwordHash = passwordHash;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    UUID id() {
        return id;
    }

    String username() {
        return username;
    }

    String contactEmail() {
        return contactEmail;
    }

    String passwordHash() {
        return passwordHash;
    }

    MemberAccountStatus status() {
        return status;
    }

    Set<MemberRole> roles() {
        return Set.copyOf(roles);
    }

    void addRole(MemberRole role) {
        roles.add(role);
    }

    void updateTimestamp(Instant timestamp) {
        updatedAt = timestamp;
    }
}
