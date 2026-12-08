package com.bookworm.catalog.access;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MemberBookAccessGrantRepository {

    private static final String FIND_GRANT = """
            SELECT member_id, book_id, valid_from, expires_at
            FROM member_book_access_grant
            WHERE member_id = :memberId AND book_id = :bookId
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public MemberBookAccessGrantRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<MemberBookAccessGrant> find(UUID memberId, UUID bookId) {
        if (memberId == null) {
            return Optional.empty();
        }
        List<MemberBookAccessGrant> grants = jdbc.query(
                FIND_GRANT,
                Map.of("memberId", memberId, "bookId", bookId),
                (result, rowNumber) -> {
                    Timestamp expiresAt = result.getTimestamp("expires_at");
                    return new MemberBookAccessGrant(
                            result.getObject("member_id", UUID.class),
                            result.getObject("book_id", UUID.class),
                            result.getTimestamp("valid_from").toInstant(),
                            expiresAt == null ? null : expiresAt.toInstant());
                });
        return grants.stream().findFirst();
    }
}
