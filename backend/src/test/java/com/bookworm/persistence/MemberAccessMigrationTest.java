package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.TestDatabases;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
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

class MemberAccessMigrationTest extends DatabaseBackedTest {

    @Test
    void upgradesAnExistingV1DatabaseOnceAndValidatesTheSchema() throws SQLException {
        TestDatabases.Database database = database();
        Flyway.configure()
                .dataSource(database.jdbcUrl(), database.username(), database.password())
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("1"))
                .load()
                .migrate();

        assertThat(migrationVersions(database)).containsExactly("1");

        List<Map<String, Object>> firstHistory;
        try (ConfigurableApplicationContext first = startApplication(database)) {
            assertThat(first.isRunning()).isTrue();
            assertThat(first.getBean(EntityManagerFactory.class).isOpen())
                    .as("application startup must pass Hibernate ddl-auto validation")
                    .isTrue();

            JdbcTemplate jdbc = new JdbcTemplate(first.getBean(javax.sql.DataSource.class));
            firstHistory = migrationHistory(jdbc);
            assertThat(firstHistory)
                    .extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
            assertThat(firstHistory.get(1))
                    .containsEntry("description", "member access")
                    .containsEntry("script", "V2__member_access.sql")
                    .containsEntry("success", true);
            assertSchema(jdbc);
        }

        try (ConfigurableApplicationContext second = startApplication(database)) {
            assertThat(second.isRunning()).isTrue();
            JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
            assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
            assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
            assertSchema(jdbc);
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

    private static List<String> migrationVersions(TestDatabases.Database database) throws SQLException {
        try (Connection connection =
                        DriverManager.getConnection(database.jdbcUrl(), database.username(), database.password());
                PreparedStatement statement =
                        connection.prepareStatement("SELECT version FROM flyway_schema_history ORDER BY installed_rank");
                ResultSet result = statement.executeQuery()) {
            ArrayList<String> versions = new ArrayList<>();
            while (result.next()) {
                versions.add(result.getString("version"));
            }
            return List.copyOf(versions);
        }
    }

    private static List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);
    }

    private static void assertSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                        "SELECT code FROM member_role ORDER BY code", String.class))
                .containsExactly("ADMIN", "CUSTOMER");
        assertThat(jdbc.queryForList(
                        "SELECT code FROM member_authority ORDER BY code", String.class))
                .containsExactly("address:manage", "member:admin", "member:read", "shipping:manage");
        assertThat(jdbc.queryForList(
                        "SELECT role_code || ':' || authority_code FROM member_role_authority "
                                + "ORDER BY role_code, authority_code",
                        String.class))
                .containsExactly(
                        "ADMIN:address:manage",
                        "ADMIN:member:admin",
                        "ADMIN:member:read",
                        "ADMIN:shipping:manage",
                        "CUSTOMER:address:manage",
                        "CUSTOMER:member:read");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM member_account", Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' "
                                + "AND indexname = 'uq_member_address_default_per_member' "
                                + "AND indexdef LIKE '%WHERE is_default%'",
                        Integer.class))
                .isEqualTo(1);
    }
}
