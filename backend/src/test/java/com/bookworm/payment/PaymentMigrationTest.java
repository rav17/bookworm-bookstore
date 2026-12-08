package com.bookworm.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.TestDatabases;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaymentMigrationTest {

    @Test
    void appliesPaymentSchemaToFreshDatabaseAndValidatesItOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            List<Map<String, Object>> firstHistory;
            try (ConfigurableApplicationContext first = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(first.getBean(javax.sql.DataSource.class));
                firstHistory = migrationHistory(jdbc);
                assertThat(firstHistory).extracting(row -> row.get("version"))
                        .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                assertPaymentSchema(jdbc);
            }

            try (ConfigurableApplicationContext second = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
                assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
                assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
                assertPaymentSchema(jdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    @Test
    void upgradesV6WithoutChangingPriorMigrationChecksums() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("6"))
                    .load()
                    .migrate();

            JdbcTemplate v6Jdbc = jdbc(database);
            List<Map<String, Object>> before = migrationHistory(v6Jdbc);
            assertThat(before).extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6");
            assertThat(v6Jdbc.queryForObject(
                    "SELECT to_regclass('payment_submission') IS NULL", Boolean.class)).isTrue();

            try (ConfigurableApplicationContext upgraded = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(upgraded.getBean(javax.sql.DataSource.class));
                List<Map<String, Object>> after = migrationHistory(jdbc);
                assertThat(after).hasSize(10);
                assertThat(after.subList(0, 6)).isEqualTo(before);
                assertPaymentSchema(jdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertPaymentSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_name IN ('payment_submission', 'payment_attempt', 'payment_refund')
                        ORDER BY table_name
                        """,
                        String.class))
                .containsExactly("payment_attempt", "payment_refund", "payment_submission");
        assertConstraint(jdbc, "payment_submission", "ck_payment_submission_operation", "PAY_ORDER");
        assertConstraint(jdbc, "payment_submission", "uq_payment_submission_member_operation_key",
                "UNIQUE (member_id, operation, idempotency_key)");
        assertConstraint(jdbc, "payment_submission", "ck_payment_submission_key", "[0-9a-fA-F]{8}");
        assertConstraint(jdbc, "payment_submission", "ck_payment_submission_fingerprint", "[0-9a-f]{64}");
        assertConstraint(jdbc, "payment_attempt", "ck_payment_attempt_method", "CREDIT_CARD");
        assertConstraint(jdbc, "payment_attempt", "ck_payment_attempt_amount_positive", "amount >");
        assertConstraint(jdbc, "payment_attempt", "ck_payment_attempt_currency", "INR");
        assertConstraint(jdbc, "payment_refund", "uq_payment_refund_payment_operation_key",
                "UNIQUE (payment_id, operation, idempotency_key)");
        assertConstraint(jdbc, "payment_refund", "ck_payment_refund_amount_positive", "amount >");
        assertThat(jdbc.queryForObject(
                        """
                        SELECT indexdef
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname = 'uq_payment_attempt_active_order'
                        """,
                        String.class))
                .contains("UNIQUE")
                .contains("order_id")
                .contains("PROCESSING")
                .contains("UNKNOWN")
                .contains("CAPTURED");
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname IN (
                            'idx_payment_submission_member_id',
                            'idx_payment_submission_order_id',
                            'idx_payment_attempt_submission_id',
                            'idx_payment_attempt_order_id',
                            'idx_payment_attempt_member_id',
                            'idx_payment_refund_payment_id'
                          )
                        """,
                        Integer.class))
                .isEqualTo(6);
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

        return new SpringApplicationBuilder(BookWormApplication.class)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off")
                .run();
    }

    private static JdbcTemplate jdbc(TestDatabases.Database database) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(database.jdbcUrl());
        dataSource.setUsername(database.username());
        dataSource.setPassword(database.password());
        return new JdbcTemplate(dataSource);
    }
}
