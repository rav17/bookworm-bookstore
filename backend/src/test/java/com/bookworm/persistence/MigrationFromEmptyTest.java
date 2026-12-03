package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.TestDatabases;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

class MigrationFromEmptyTest extends DatabaseBackedTest {

    private static final Logger LOG = LoggerFactory.getLogger(MigrationFromEmptyTest.class);
    private static final long MIGRATION_BUDGET_NANOS = TimeUnit.MINUTES.toNanos(1);

    @Test
    void appliesBaselineOnceToAnEmptyDatabaseAndRevokesPublicCreate() throws SQLException {
        TestDatabases.Database database = database();
        String nonOwnerRole = "t073_non_owner_" + UUID.randomUUID().toString().replace("-", "");

        createNonOwnerRole(database, nonOwnerRole);
        try {
            grantCreateToPublic(database);
            assertThat(hasSchemaCreate(database, nonOwnerRole)).isTrue();

            long startupStarted = System.nanoTime();
            ConfigurableApplicationContext first = startApplication(database);
            long migrationApplied = System.nanoTime();

            List<Map<String, Object>> firstHistory;
            try (first) {
                assertThat(first.isRunning()).isTrue();
                JdbcTemplate jdbc = new JdbcTemplate(first.getBean(DataSource.class));
                firstHistory = migrationHistory(jdbc);
                assertAppliedBaseline(firstHistory);
                assertThat(nonFlywayTableCount(jdbc)).isZero();
                assertThat(hasSchemaCreate(jdbc, nonOwnerRole)).isFalse();

                Flyway flyway = first.getBean(Flyway.class);
                assertThat(flyway.getConfiguration().isCleanDisabled()).isTrue();
                Throwable cleanFailure = catchThrowable(flyway::clean);
                assertThat(cleanFailure).isNotNull();
                assertThat(cleanFailure.getMessage()).contains("flyway.cleanDisabled");
                assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
                assertThat(nonFlywayTableCount(jdbc)).isZero();

                long elapsedNanos = migrationApplied - startupStarted;
                assertThat(elapsedNanos)
                        .as("starting the application and applying V1 to an empty database")
                        .isLessThanOrEqualTo(MIGRATION_BUDGET_NANOS);
                LOG.info("T073 empty-database startup and V1 migration completed in {} ms",
                        TimeUnit.NANOSECONDS.toMillis(elapsedNanos));
            }

            try (ConfigurableApplicationContext second = startApplication(database)) {
                assertThat(second.isRunning()).isTrue();
                JdbcTemplate jdbc = new JdbcTemplate(second.getBean(DataSource.class));

                assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
                assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
                assertThat(nonFlywayTableCount(jdbc)).isZero();
            }
        } finally {
            executeAsDatabaseOwner(database, "DROP ROLE IF EXISTS " + nonOwnerRole);
        }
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

    private static List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);
    }

    private static void assertAppliedBaseline(List<Map<String, Object>> history) {
        assertThat(history).hasSize(1);
        assertThat(history.get(0))
                .containsEntry("version", "1")
                .containsEntry("description", "baseline")
                .containsEntry("type", "SQL")
                .containsEntry("script", "V1__baseline.sql")
                .containsEntry("success", true);
        assertThat(history.get(0).get("checksum")).isNotNull();
    }

    private static int nonFlywayTableCount(JdbcTemplate jdbc) {
        return jdbc.queryForObject(
                """
                SELECT count(*)
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                """,
                Integer.class);
    }

    private static void createNonOwnerRole(TestDatabases.Database database, String role) throws SQLException {
        executeAsDatabaseOwner(database, "CREATE ROLE " + role + " NOLOGIN");
    }

    private static void grantCreateToPublic(TestDatabases.Database database) throws SQLException {
        executeAsDatabaseOwner(database, "GRANT CREATE ON SCHEMA public TO PUBLIC");
    }

    private static boolean hasSchemaCreate(TestDatabases.Database database, String role) throws SQLException {
        try (Connection connection =
                        DriverManager.getConnection(database.jdbcUrl(), database.username(), database.password());
                PreparedStatement statement =
                        connection.prepareStatement("SELECT has_schema_privilege(?, 'public', 'CREATE')")) {
            statement.setString(1, role);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private static boolean hasSchemaCreate(JdbcTemplate jdbc, String role) {
        return jdbc.queryForObject(
                "SELECT has_schema_privilege(?, 'public', 'CREATE')",
                Boolean.class,
                role);
    }

    private static void executeAsDatabaseOwner(TestDatabases.Database database, String sql) throws SQLException {
        try (Connection connection =
                        DriverManager.getConnection(database.jdbcUrl(), database.username(), database.password());
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
