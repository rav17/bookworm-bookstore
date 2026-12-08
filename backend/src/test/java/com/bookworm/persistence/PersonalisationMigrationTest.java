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
class PersonalisationMigrationTest {

    @Test
    void appliesPersonalisationSchemaToAFreshDatabaseAndValidatesItOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            List<Map<String, Object>> firstHistory;
            try (ConfigurableApplicationContext first = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(first.getBean(javax.sql.DataSource.class));
                firstHistory = migrationHistory(jdbc);
                assertThat(firstHistory).extracting(row -> row.get("version"))
                        .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                assertPersonalisationSchema(jdbc);
            }

            try (ConfigurableApplicationContext second = startApplication(database)) {
                JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
                assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
                assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
                assertPersonalisationSchema(jdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    @Test
    void upgradesV9WithoutChangingPriorMigrationChecksums() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("9"))
                    .load()
                    .migrate();

            JdbcTemplate jdbc = jdbc(database);
            List<Map<String, Object>> before = migrationHistory(jdbc);
            assertThat(before).extracting(row -> row.get("version"))
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9");

            try (ConfigurableApplicationContext upgraded = startApplication(database)) {
                JdbcTemplate upgradedJdbc = new JdbcTemplate(upgraded.getBean(javax.sql.DataSource.class));
                List<Map<String, Object>> after = migrationHistory(upgradedJdbc);
                assertThat(after).extracting(row -> row.get("version"))
                        .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                assertThat(after.subList(0, 9)).isEqualTo(before);
                assertPersonalisationSchema(upgradedJdbc);
            }
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertPersonalisationSchema(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject(
                        """
                        SELECT column_default
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'book'
                          AND column_name = 'access_policy'
                        """,
                        String.class))
                .contains("PUBLIC");
        assertThat(jdbc.queryForList(
                        """
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_name IN (
                            'member_book_access_grant', 'book_review', 'wishlist_entry', 'followed_writer'
                          )
                        ORDER BY table_name
                        """,
                        String.class))
                .containsExactly("book_review", "followed_writer", "member_book_access_grant", "wishlist_entry");
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'member_book_access_grant'
                          AND column_name IN ('member_id', 'book_id', 'valid_from', 'expires_at')
                        """,
                        Integer.class))
                .isEqualTo(4);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM pg_constraint
                        WHERE conrelid = 'book_review'::regclass
                          AND conname = 'ck_book_review_rating'
                        """,
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        """
                        SELECT count(*)
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname IN (
                            'idx_member_book_access_grant_book',
                            'idx_wishlist_entry_book',
                            'idx_followed_writer_author'
                          )
                        """,
                        Integer.class))
                .isEqualTo(3);
    }

    private static List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);
    }

    private static JdbcTemplate jdbc(TestDatabases.Database database) {
        return new JdbcTemplate(new DriverManagerDataSource(
                database.jdbcUrl(), database.username(), database.password()));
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
