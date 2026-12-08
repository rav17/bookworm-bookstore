package com.bookworm.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.order.engagement.OrderEngagementApi;
import com.bookworm.support.DatabaseBackedTest;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
class OrderEngagementIntegrationTest extends DatabaseBackedTest {

    private static final UUID BOOK_ONE = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID BOOK_TWO = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final UUID BOOK_THREE = UUID.fromString("40000000-0000-0000-0000-000000000003");
    private static final UUID BOOK_FOUR = UUID.fromString("40000000-0000-0000-0000-000000000004");
    private static final UUID BOOK_FIVE = UUID.fromString("40000000-0000-0000-0000-000000000005");
    private static final UUID BOOK_SIX = UUID.fromString("40000000-0000-0000-0000-000000000006");
    private static final UUID PAPERBACK_ONE = UUID.fromString("60000000-0000-0000-0000-000000000002");

    @Autowired
    private OrderEngagementApi orderEngagement;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("purchase signals include only qualifying states and remain member-scoped")
    void purchaseSignalsAreQualifiedAndMemberScoped() {
        UUID owner = createMember();
        UUID other = createMember();
        UUID ownerAddress = createAddress(owner);
        UUID otherAddress = createAddress(other);

        insertOrder(owner, ownerAddress, "CONFIRMED", BOOK_ONE);
        insertOrder(owner, ownerAddress, "SHIPPED", BOOK_TWO);
        insertOrder(owner, ownerAddress, "DELIVERED", BOOK_THREE);
        insertOrder(owner, ownerAddress, "DELIVERED", BOOK_ONE);
        insertOrder(owner, ownerAddress, "PENDING_PAYMENT", BOOK_FOUR);
        insertOrder(owner, ownerAddress, "EXPIRED", BOOK_FIVE);
        insertOrder(owner, ownerAddress, "CANCELLED", BOOK_SIX);
        insertOrder(other, otherAddress, "CONFIRMED", BOOK_FOUR);

        assertThat(orderEngagement.qualifyingPurchasedBookIds(owner))
                .containsExactly(BOOK_ONE, BOOK_TWO, BOOK_THREE);
        assertThat(orderEngagement.qualifyingPurchasedBookIds(other)).containsExactly(BOOK_FOUR);
        assertThat(orderEngagement.hasQualifyingPurchase(owner, BOOK_ONE)).isTrue();
        assertThat(orderEngagement.hasQualifyingPurchase(owner, BOOK_FOUR)).isFalse();
        assertThat(orderEngagement.hasQualifyingPurchase(other, BOOK_FOUR)).isTrue();
        assertThat(orderEngagement.hasQualifyingPurchase(other, BOOK_ONE)).isFalse();
    }

    private UUID createMember() {
        UUID memberId = UUID.randomUUID();
        Instant now = Instant.now();
        String username = "ord" + memberId.toString().replace("-", "").substring(0, 12);
        jdbc.update(
                """
                INSERT INTO member_account (id, username, password_hash, status, created_at, updated_at)
                VALUES (?, ?, 'test-hash', 'ACTIVE', ?, ?)
                """,
                memberId,
                username,
                Timestamp.from(now),
                Timestamp.from(now));
        return memberId;
    }

    private UUID createAddress(UUID memberId) {
        UUID addressId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update(
                """
                INSERT INTO member_address (
                    id, member_id, recipient_name, contact_phone, address_line_1, locality,
                    region, postal_code, country_code, is_default, created_at, updated_at
                )
                VALUES (?, ?, 'Test Recipient', '+1-555-0100', '1 Test Street', 'Test City',
                        'Test Region', 'B2C 3D4', 'US', TRUE, ?, ?)
                """,
                addressId,
                memberId,
                Timestamp.from(now),
                Timestamp.from(now));
        return addressId;
    }

    private void insertOrder(UUID memberId, UUID addressId, String status, UUID bookId) {
        UUID orderId = UUID.randomUUID();
        UUID lineId = UUID.randomUUID();
        Instant placedAt = Instant.now();
        BigDecimal unitPrice = new BigDecimal("499.00");
        jdbc.update(
                """
                INSERT INTO customer_order (
                    id, member_id, status, placed_at, expires_at, confirmed_at, subtotal, tax, delivery,
                    coupon_discount, points_value, payable, currency_code, points_used,
                    delivery_address_id, recipient_name, contact_phone, address_line_1,
                    locality, region, postal_code, country_code
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, ?, 'INR', 0,
                        ?, 'Test Recipient', '+1-555-0100', '1 Test Street',
                        'Test City', 'Test Region', 'B2C 3D4', 'US')
                """,
                orderId,
                memberId,
                status,
                Timestamp.from(placedAt),
                Timestamp.from(placedAt.plusSeconds(900)),
                requiresConfirmationTimestamp(status) ? Timestamp.from(placedAt.plusSeconds(1)) : null,
                unitPrice,
                unitPrice,
                addressId);
        jdbc.update(
                """
                INSERT INTO order_line (
                    id, order_id, book_id, book_format_id, title, format_code, delivery_class,
                    quantity, unit_price, line_total
                )
                VALUES (?, ?, ?, ?, 'Engagement Test Book', 'PAPERBACK', 'PHYSICAL', 1, ?, ?)
                """,
                lineId,
                orderId,
                bookId,
                PAPERBACK_ONE,
                unitPrice,
                unitPrice);
    }

    private static boolean requiresConfirmationTimestamp(String status) {
        return switch (status) {
            case "CONFIRMED", "SHIPPED", "DELIVERED", "CANCELLED" -> true;
            default -> false;
        };
    }
}
