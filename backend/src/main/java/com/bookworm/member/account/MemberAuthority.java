package com.bookworm.member.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "member_authority")
public class MemberAuthority {

    @Id
    @Column(name = "code", nullable = false, length = 64)
    private String code;

    protected MemberAuthority() {}

    public String code() {
        return code;
    }
}
