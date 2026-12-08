package com.bookworm.member.account;

import java.util.UUID;

public record MemberProfileData(UUID id, String username, String contactEmail) {}
