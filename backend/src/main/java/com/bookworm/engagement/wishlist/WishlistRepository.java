package com.bookworm.engagement.wishlist;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WishlistRepository {

    private final JdbcTemplate jdbc;

    public WishlistRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(UUID memberId, UUID bookId, Instant createdAt) {
        jdbc.update(
                """
                INSERT INTO wishlist_entry (member_id, book_id, created_at)
                VALUES (?, ?, ?)
                ON CONFLICT (member_id, book_id) DO NOTHING
                """,
                memberId,
                bookId,
                Timestamp.from(createdAt));
    }

    public void remove(UUID memberId, UUID bookId) {
        jdbc.update("DELETE FROM wishlist_entry WHERE member_id = ? AND book_id = ?", memberId, bookId);
    }

    public List<WishlistEntry> findPage(UUID memberId, int page, int size) {
        return jdbc.query(
                """
                SELECT member_id, book_id, created_at
                FROM wishlist_entry
                WHERE member_id = ?
                ORDER BY created_at ASC, book_id ASC
                LIMIT ? OFFSET ?
                """,
                (result, rowNumber) -> new WishlistEntry(
                        result.getObject("member_id", UUID.class),
                        result.getObject("book_id", UUID.class),
                        result.getTimestamp("created_at").toInstant()),
                memberId,
                size,
                (long) page * size);
    }

    public long count(UUID memberId) {
        return jdbc.queryForObject("SELECT count(*) FROM wishlist_entry WHERE member_id = ?", Long.class, memberId);
    }
}
