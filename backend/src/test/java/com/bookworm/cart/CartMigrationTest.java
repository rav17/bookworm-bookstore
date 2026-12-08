package com.bookworm.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.BookWormApplication;
import com.bookworm.support.ContainerRuntimeGuard;
import com.bookworm.support.TestDatabases;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(ContainerRuntimeGuard.class)
class CartMigrationTest {

    @Test
    void installsCartSchemaOnAnEmptyDatabaseAndValidatesItOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            assertApplicationMigration(database);
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    @Test
    void upgradesAnExistingV4DatabaseAndValidatesTheCartSchemaOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("4"))
                    .load()
                    .migrate();

            assertThat(migrationVersions(database)).containsExactly("1", "2", "3", "4");
            assertApplicationMigration(database);
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertApplicationMigration(TestDatabases.Database database) {
        List<Map<String, Object>> firstHistory;
        try (ConfigurableApplicationContext first = startApplication(database)) {
            JdbcTemplate jdbc = new JdbcTemplate(first.getBean(javax.sql.DataSource.class));
            firstHistory = migrationHistory(jdbc);
            assertThat(firstHistory)
                    .extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
            assertCartSchema(jdbc);
            assertInvalidCouponRowsAreRejected(jdbc);
        }

        try (ConfigurableApplicationContext second = startApplication(database)) {
            JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
            assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
            assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
            assertCartSchema(jdbc);
        }
    }

    private static void assertCartSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_name IN (
                            'cart', 'cart_line', 'guest_cart_transfer',
                            'coupon_offer', 'coupon_redemption', 'gift_points_balance'
                          )
                        ORDER BY table_name
                        """,
                        String.class))
                .containsExactly(
                        "cart",
                        "cart_line",
                        "coupon_offer",
                        "coupon_redemption",
                        "gift_points_balance",
                        "guest_cart_transfer");

        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'book_format'
                          AND column_name = 'delivery_class'
                        """,
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book_format WHERE format_code = 'EBOOK' AND delivery_class = 'DIGITAL'",
                        Integer.class))
                .isEqualTo(8);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book_format WHERE format_code <> 'EBOOK' AND delivery_class = 'PHYSICAL'",
                        Integer.class))
                .isEqualTo(8);

        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND (
                            (table_name = 'cart_line' AND column_name = 'quantity' AND data_type = 'bigint')
                            OR (table_name = 'cart' AND column_name = 'points_selected' AND data_type = 'bigint')
                            OR (table_name = 'gift_points_balance' AND column_name = 'available_points'
                                AND data_type = 'bigint')
                          )
                        """,
                        Integer.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name IN ('cart', 'gift_points_balance')
                          AND column_name = 'version'
                          AND data_type = 'bigint'
                        """,
                        Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM pg_constraint
                        WHERE conrelid = 'gift_points_balance'::regclass
                          AND contype = 'c'
                          AND pg_get_constraintdef(oid) LIKE '%available_points >= 0%'
                        """,
                        Integer.class))
                .isEqualTo(1);
        assertConstraint(jdbc, "cart", "uq_cart_member_id", "UNIQUE (member_id)");
        assertConstraint(jdbc, "cart", "ck_cart_points_selected_nonnegative", "points_selected >= 0");
        assertConstraint(jdbc, "cart_line", "uq_cart_line_cart_format", "UNIQUE (cart_id, book_format_id)");
        assertConstraint(jdbc, "cart_line", "ck_cart_line_quantity_positive", "quantity > 0");
        assertConstraint(jdbc, "cart_line", "fk_cart_line_cart", "ON DELETE CASCADE");
        assertConstraint(jdbc, "cart_line", "fk_cart_line_book_format", "ON DELETE RESTRICT");
        assertConstraint(jdbc, "guest_cart_transfer", "guest_cart_transfer_pkey", "PRIMARY KEY (guest_basket_id)");
        assertConstraint(jdbc, "coupon_offer", "uq_coupon_offer_code", "UNIQUE (code)");
        assertConstraint(jdbc, "coupon_redemption", "pk_coupon_redemption", "PRIMARY KEY (coupon_id, member_id)");
        assertConstraint(
                jdbc,
                "gift_points_balance",
                "ck_gift_points_balance_nonnegative",
                "available_points >= 0");
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE book_format SET delivery_class = 'UNSUPPORTED' WHERE format_code = 'EBOOK'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void assertConstraint(JdbcTemplate jdbc, String table, String name, String definition) {
        assertThat(jdbc.queryForObject(
                        """
                        SELECT pg_get_constraintdef(oid)
                        FROM pg_constraint
                        WHERE conrelid = to_regclass(?)
                          AND conname = ?
                        """,
                        String.class,
                        table,
                        name))
                .contains(definition);
    }

    private static void assertInvalidCouponRowsAreRejected(JdbcTemplate jdbc) {
        assertCouponRejected(jdbc, "INVALID", BigDecimal.TEN, null, null, null);
        assertCouponRejected(jdbc, "FIXED", BigDecimal.TEN, BigDecimal.TEN, null, null);
        assertCouponRejected(jdbc, "FIXED", null, null, null, null);
        assertCouponRejected(jdbc, "FIXED", BigDecimal.ONE.negate(), null, null, null);
        assertCouponRejected(jdbc, "FIXED", BigDecimal.TEN, null, BigDecimal.ONE.negate(), null);
        assertCouponRejected(jdbc, "FIXED", BigDecimal.TEN, null, null, BigDecimal.ONE.negate());
        assertCouponRejected(jdbc, "PERCENT", null, BigDecimal.ZERO, null, null);
        assertCouponRejected(jdbc, "PERCENT", null, new BigDecimal("100.01"), null, null);
    }

    private static void assertCouponRejected(
            JdbcTemplate jdbc,
            String kind,
            BigDecimal fixedAmount,
            BigDecimal percentage,
            BigDecimal minimumSubtotal,
            BigDecimal maximumDiscount) {
        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO coupon_offer (
                            id, code, kind, fixed_amount, percentage,
                            minimum_subtotal, maximum_discount, starts_at, ends_at, enabled
                        ) VALUES (
                            ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP - INTERVAL '1 day',
                            CURRENT_TIMESTAMP + INTERVAL '1 day', true
                        )
                        """,
                        UUID.randomUUID(),
                        "T-" + UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT),
                        kind,
                        fixedAmount,
                        percentage,
                        minimumSubtotal,
                        maximumDiscount))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static List<String> migrationVersions(TestDatabases.Database database) {
        return java.util.Arrays.stream(Flyway.configure()
                        .dataSource(database.jdbcUrl(), database.username(), database.password())
                        .load()
                        .info()
                        .applied())
                .map(info -> info.getVersion().getVersion())
                .toList();
    }

    private static List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);
    }

    private static ConfigurableApplicationContext startApplication(TestDatabases.Database database) {
        ConfigurableEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of(
                                "BOOKWORM_DB_URL", database.jdbcUrl(),
                                "BOOKWORM_DB_USER", database.username(),
                                "BOOKWORM_DB_PASSWORD", database.password())));

        return new SpringApplicationBuilder(BookWormApplication.class)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off")
                .run();
    }
}
