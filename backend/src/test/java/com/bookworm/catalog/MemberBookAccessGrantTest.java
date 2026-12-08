package com.bookworm.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.catalog.access.MemberBookAccessGrant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberBookAccessGrantTest {

    private static final UUID MEMBER_ID = UUID.fromString("70000000-0000-0000-0000-000000000001");
    private static final UUID BOOK_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final Instant VALID_FROM = Instant.parse("2026-03-01T10:00:00Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-03-02T10:00:00Z");

    @Test
    @DisplayName("grant start is inclusive and expiry is exclusive")
    void grantWindowUsesInclusiveStartAndExclusiveExpiry() {
        MemberBookAccessGrant grant =
                new MemberBookAccessGrant(MEMBER_ID, BOOK_ID, VALID_FROM, EXPIRES_AT);

        assertThat(grant.isActiveAt(VALID_FROM)).isTrue();
        assertThat(grant.isActiveAt(EXPIRES_AT.minusNanos(1))).isTrue();
        assertThat(grant.isActiveAt(EXPIRES_AT)).isFalse();
    }

    @Test
    @DisplayName("a grant without an expiry remains active after its start")
    void grantWithoutExpiryRemainsActive() {
        MemberBookAccessGrant grant = new MemberBookAccessGrant(MEMBER_ID, BOOK_ID, VALID_FROM, null);

        assertThat(grant.isActiveAt(VALID_FROM.minusNanos(1))).isFalse();
        assertThat(grant.isActiveAt(EXPIRES_AT)).isTrue();
    }
}
