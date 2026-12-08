package com.bookworm.engagement.writer;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FollowedWriterRepository {

    private final JdbcTemplate jdbc;

    public FollowedWriterRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(UUID memberId, UUID writerId, Instant createdAt) {
        jdbc.update(
                """
                INSERT INTO followed_writer (member_id, author_id, created_at)
                VALUES (?, ?, ?)
                ON CONFLICT (member_id, author_id) DO NOTHING
                """,
                memberId,
                writerId,
                Timestamp.from(createdAt));
    }

    public void remove(UUID memberId, UUID writerId) {
        jdbc.update(
                "DELETE FROM followed_writer WHERE member_id = ? AND author_id = ?", memberId, writerId);
    }

    public List<FollowedWriter> findPage(UUID memberId, int page, int size) {
        return jdbc.query(
                """
                SELECT member_id, author_id, created_at
                FROM followed_writer
                WHERE member_id = ?
                ORDER BY created_at ASC, author_id ASC
                LIMIT ? OFFSET ?
                """,
                (result, rowNumber) -> new FollowedWriter(
                        result.getObject("member_id", UUID.class),
                        result.getObject("author_id", UUID.class),
                        result.getTimestamp("created_at").toInstant()),
                memberId,
                size,
                (long) page * size);
    }

    public long count(UUID memberId) {
        return jdbc.queryForObject("SELECT count(*) FROM followed_writer WHERE member_id = ?", Long.class, memberId);
    }
}
