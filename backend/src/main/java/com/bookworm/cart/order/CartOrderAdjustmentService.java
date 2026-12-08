package com.bookworm.cart.order;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartOrderAdjustmentService {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CartOrderAdjustmentService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public void restorePoints(CartOrderAdjustmentData adjustment) {
        Objects.requireNonNull(adjustment);
        int inserted = jdbc.update(
                """
                INSERT INTO cart_points_adjustment (
                    id, member_id, order_id, source_type, source_id, points, created_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (source_type, source_id) DO NOTHING
                """,
                adjustment.sourceId(),
                adjustment.memberId(),
                adjustment.orderId(),
                adjustment.sourceType().name(),
                adjustment.sourceId(),
                adjustment.points(),
                Timestamp.from(clock.instant()));
        if (inserted == 0) {
            assertMatchingReplay(adjustment);
            return;
        }

        int restored = jdbc.update(
                """
                UPDATE gift_points_balance
                SET available_points = available_points + ?, version = version + 1,
                    updated_at = ?
                WHERE member_id = ? AND available_points <= ? - ?
                """,
                adjustment.points(),
                Timestamp.from(clock.instant()),
                adjustment.memberId(),
                Long.MAX_VALUE,
                adjustment.points());
        if (restored != 1) {
            throw new IllegalStateException("Could not apply the persisted order points adjustment");
        }
    }

    private void assertMatchingReplay(CartOrderAdjustmentData adjustment) {
        List<Map<String, Object>> existing = jdbc.queryForList(
                """
                SELECT member_id, order_id, source_type, points
                FROM cart_points_adjustment
                WHERE source_type = ? AND source_id = ?
                """,
                adjustment.sourceType().name(),
                adjustment.sourceId());
        if (existing.size() != 1
                || !adjustment.memberId().equals(existing.get(0).get("member_id"))
                || !adjustment.orderId().equals(existing.get(0).get("order_id"))
                || ((Number) existing.get(0).get("points")).longValue() != adjustment.points()) {
            throw new IllegalStateException("An order points adjustment source was reused with different data");
        }
    }
}
