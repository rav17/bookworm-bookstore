package com.bookworm.member.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "member_role")
public class MemberRole {

    @Id
    @Column(name = "code", nullable = false, length = 32)
    private String code;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "member_role_authority",
            joinColumns = @JoinColumn(name = "role_code"),
            inverseJoinColumns = @JoinColumn(name = "authority_code"))
    private Set<MemberAuthority> authorities = new HashSet<>();

    protected MemberRole() {}

    public String code() {
        return code;
    }

    Set<MemberAuthority> authorities() {
        return Set.copyOf(authorities);
    }
}
