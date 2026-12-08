package com.bookworm.member.account;

public record RegisterMemberCommand(String username, String password, String contactEmail) {

    @Override
    public String toString() {
        return "RegisterMemberCommand[credential data redacted]";
    }
}
