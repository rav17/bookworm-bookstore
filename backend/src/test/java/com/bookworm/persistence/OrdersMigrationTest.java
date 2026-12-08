package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.ContainerRuntimeGuard;
import com.bookworm.support.TestDatabases;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@ExtendWith(ContainerRuntimeGuard.class)
class OrdersMigrationTest {

    @Test
    void appliesOrdersSchemaToFreshDatabaseAndValidatesItOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            List<Map<String, Object>> firstHistory;
            try (ConfigurableApplicationContext first = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(first.getBean(javax.sql.DataSource.class));
                firstHistory = migrationHistory(jdbc);
                assertThat(firstHistory).extracting(row -> row.get("version"))
                        .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                assertOrderSchema(jdbc);
            }

            try (ConfigurableApplicationContext second = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
                assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
                assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
                assertOrderSchema(jdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    @Test
    void upgradesV5WithoutChangingPriorMigrationChecksums() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("5"))
                    .load()
                    .migrate();

            JdbcTemplate v5Jdbc = jdbc(database);
            List<Map<String, Object>> before = migrationHistory(v5Jdbc);
            assertThat(before).extracting(row -> row.get("version")).containsExactly("1", "2", "3", "4", "5");
            assertThat(v5Jdbc.queryForObject("SELECT to_regclass('customer_order') IS NULL", Boolean.class)).isTrue();

            try (ConfigurableApplicationContext upgraded = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(upgraded.getBean(javax.sql.DataSource.class));
                List<Map<String, Object>> after = migrationHistory(jdbc);
                assertThat(after).hasSize(10);
                assertThat(after.subList(0, 5)).isEqualTo(before);
                assertOrderSchema(jdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertOrderSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_name IN (
                            'customer_order', 'order_line', 'order_status_history',
                            'order_submission', 'cart_buy_again_submission'
                          )
                        ORDER BY table_name
                        """,
                        String.class))
                .containsExactly(
                        "cart_buy_again_submission",
                        "customer_order",
                        "order_line",
                        "order_status_history",
                        "order_submission");
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'coupon_redemption'
                          AND column_name = 'order_id'
                          AND is_nullable = 'YES'
                        """,
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT condeferrable AND condeferred
                        FROM pg_constraint
                        WHERE conrelid = 'order_submission'::regclass
                          AND conname = 'fk_order_submission_order'
                        """,
                        Boolean.class))
                .isTrue();
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname IN (
                            'idx_customer_order_member_placed',
                            'idx_customer_order_status_expiry',
                            'idx_customer_order_coupon_id',
                            'idx_order_line_order_id',
                            'idx_order_status_history_order_id',
                            'idx_coupon_redemption_order_id'
                          )
                        """,
                        Integer.class))
                .isEqualTo(6);
        assertConstraint(jdbc, "customer_order", "ck_customer_order_status", "PENDING_PAYMENT");
        assertConstraint(jdbc, "customer_order", "ck_customer_order_expiry", "00:15:00");
        assertConstraint(jdbc, "customer_order", "ck_customer_order_amounts_consistent", "payable =");
        assertConstraint(jdbc, "order_line", "ck_order_line_quantity_positive", "quantity > 0");
        assertConstraint(jdbc, "order_submission", "uq_order_submission_member_operation_key",
                "UNIQUE (member_id, operation, idempotency_key)");
        assertConstraint(jdbc, "order_submission", "ck_order_submission_key", "[0-9a-fA-F]{8}");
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

        SpringApplicationBuilder builder = new SpringApplicationBuilder(BookWormApplication.class)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off");
        return builder.run();
    }

    private static JdbcTemplate jdbc(TestDatabases.Database database) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(database.jdbcUrl());
        dataSource.setUsername(database.username());
        dataSource.setPassword(database.password());
        return new JdbcTemplate(dataSource);
    }
}
