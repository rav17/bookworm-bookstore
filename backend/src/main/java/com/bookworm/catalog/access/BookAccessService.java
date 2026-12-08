package com.bookworm.catalog.access;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookAccessService {

    private final JdbcTemplate jdbc;
    private final MemberBookAccessGrantRepository grants;
    private final Clock clock;

    public BookAccessService(JdbcTemplate jdbc, MemberBookAccessGrantRepository grants, Clock clock) {
        this.jdbc = jdbc;
        this.grants = grants;
        this.clock = clock;
    }

    public ReadContext readContext(UUID memberId) {
        return new ReadContext(memberId, clock.instant());
    }

    @Transactional(readOnly = true)
    public boolean canRead(UUID bookId, UUID memberId) {
        return canRead(bookId, readContext(memberId));
    }

    @Transactional(readOnly = true)
    public boolean canRead(UUID bookId, ReadContext context) {
        List<BookAccessPolicy> policies = jdbc.query(
                "SELECT access_policy FROM book WHERE id = ?",
                (result, rowNumber) -> BookAccessPolicy.valueOf(result.getString("access_policy")),
                bookId);
        if (policies.isEmpty()) {
            return false;
        }
        if (policies.getFirst() == BookAccessPolicy.PUBLIC) {
            return true;
        }
        return grants.find(context.memberId(), bookId)
                .filter(grant -> grant.isActiveAt(context.evaluatedAt()))
                .isPresent();
    }

    public record ReadContext(UUID memberId, Instant evaluatedAt) {

        public MapSqlParameterSource parameters() {
            return new MapSqlParameterSource()
                    .addValue("memberId", memberId, Types.OTHER)
                    .addValue("evaluatedAt", Timestamp.from(evaluatedAt));
        }
    }
}
