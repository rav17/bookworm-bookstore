package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.support.ContainerRuntimeGuard;
import com.bookworm.support.TestDatabases;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@ExtendWith(ContainerRuntimeGuard.class)
class CancelReturnShippingMigrationTest {

    @Test
    void appliesCancelReturnAndShippingSchemaToAnEmptyDatabase() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            flyway(database).migrate();
            JdbcTemplate jdbc = jdbc(database);

            assertThat(migrationHistory(jdbc)).extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
            assertSchema(jdbc);
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    @Test
    void upgradesV7WithoutChangingPreviousMigrationChecksums() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            flyway(database, MigrationVersion.fromVersion("7")).migrate();
            JdbcTemplate jdbc = jdbc(database);
            List<Map<String, Object>> before = migrationHistory(jdbc);
            assertThat(before).extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6", "7");
            assertThat(jdbc.queryForObject(
                    "SELECT to_regclass('order_cancellation') IS NULL", Boolean.class)).isTrue();

            flyway(database).migrate();

            List<Map<String, Object>> after = migrationHistory(jdbc);
            assertThat(after).hasSize(10);
            assertThat(after.subList(0, 7)).isEqualTo(before);
            assertSchema(jdbc);
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_name IN (
                            'order_cancellation', 'order_return_request', 'order_return_line',
                            'order_refund_work', 'shipment', 'shipment_event',
                            'return_shipment', 'return_shipment_event', 'cart_points_adjustment'
                          )
                        ORDER BY table_name
                        """,
                        String.class))
                .containsExactly(
                        "cart_points_adjustment",
                        "order_cancellation",
                        "order_refund_work",
                        "order_return_line",
                        "order_return_request",
                        "return_shipment",
                        "return_shipment_event",
                        "shipment",
                        "shipment_event");
        assertThat(jdbc.queryForObject(
                        """
                        SELECT is_nullable
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'customer_order'
                          AND column_name = 'estimated_delivery_date'
                        """,
                        String.class))
                .isEqualTo("YES");
        assertConstraint(jdbc, "customer_order", "ck_customer_order_status", "CANCELLED");
        assertConstraint(jdbc, "order_return_request", "ck_order_return_request_reason", "DEFECTIVE");
        assertConstraint(jdbc, "order_refund_work", "ck_order_refund_work_amount_positive", "amount >");
        assertConstraint(jdbc, "cart_points_adjustment", "uq_cart_points_adjustment_source",
                "UNIQUE (source_type, source_id)");

        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM member_role_authority
                        WHERE role_code = 'ADMIN' AND authority_code = 'shipping:manage'
                        """,
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM member_role_authority
                        WHERE role_code = 'CUSTOMER' AND authority_code = 'shipping:manage'
                        """,
                        Integer.class))
                .isZero();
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

    private static Flyway flyway(TestDatabases.Database database) {
        return flyway(database, null);
    }

    private static Flyway flyway(TestDatabases.Database database, MigrationVersion target) {
        Flyway flyway = Flyway.configure()
                .dataSource(database.jdbcUrl(), database.username(), database.password())
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load();
        if (target != null) {
            return Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(target)
                    .cleanDisabled(true)
                    .load();
        }
        return flyway;
    }

    private static JdbcTemplate jdbc(TestDatabases.Database database) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(database.jdbcUrl());
        dataSource.setUsername(database.username());
        dataSource.setPassword(database.password());
        return new JdbcTemplate(dataSource);
    }

    private static List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);
    }
}
