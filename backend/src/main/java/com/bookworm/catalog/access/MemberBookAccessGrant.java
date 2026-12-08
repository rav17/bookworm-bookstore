package com.bookworm.catalog.access;

import java.time.Instant;
import java.util.UUID;

public record MemberBookAccessGrant(UUID memberId, UUID bookId, Instant validFrom, Instant expiresAt) {

    public boolean isActiveAt(Instant instant) {
        return !validFrom.isAfter(instant) && (expiresAt == null || instant.isBefore(expiresAt));
    }
}
