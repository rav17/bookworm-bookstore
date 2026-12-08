package com.bookworm.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.TestDatabases;
import jakarta.persistence.EntityManagerFactory;
import java.util.Arrays;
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

class CatalogueMigrationTest extends DatabaseBackedTest {

    @Test
    void upgradesAnEmptyDatabaseOnceAndValidatesSchemaOnRestart() {
        assertUpgradesAndRestarts(database());
    }

    @Test
    void upgradesV2WithCuratedCatalogueDataAndValidatesSchemaOnRestart() {
        TestDatabases.Database database = TestDatabases.createFreshDatabase();
        try {
            Flyway.configure()
                    .dataSource(database.jdbcUrl(), database.username(), database.password())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("2"))
                    .load()
                    .migrate();

            assertThat(migrationVersions(database)).containsExactly("1", "2");
            assertUpgradesAndRestarts(database);
        } finally {
            TestDatabases.drop(database.name());
        }
    }

    private static void assertUpgradesAndRestarts(TestDatabases.Database database) {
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
            assertCatalogueSeed(jdbc);
        }

        try (ConfigurableApplicationContext second = startApplication(database)) {
            assertThat(second.isRunning()).isTrue();
            assertThat(second.getBean(EntityManagerFactory.class).isOpen()).isTrue();
            JdbcTemplate jdbc = new JdbcTemplate(second.getBean(javax.sql.DataSource.class));
            assertThat(second.getBean(Flyway.class).info().pending()).isEmpty();
            assertThat(migrationHistory(jdbc)).isEqualTo(firstHistory);
            assertCatalogueSeed(jdbc);
        }
    }

    private static void assertCatalogueSeed(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList("SELECT name FROM category ORDER BY display_order", String.class))
                .containsExactly(
                        "Fiction",
                        "Mystery & Thriller",
                        "Romance",
                        "Science Fiction & Fantasy",
                        "Horror",
                        "Historical Fiction",
                        "Contemporary Fiction",
                        "Literary Fiction",
                        "Poetry",
                        "Drama & Plays",
                        "Children’s Books",
                        "Young Adult",
                        "Comics & Graphic Novels",
                        "Biography & Memoir",
                        "History",
                        "Business & Economics",
                        "Self-Help & Personal Development",
                        "Science & Technology",
                        "Education & Reference",
                        "Religion & Spirituality");
        assertThat(count(jdbc, "book")).isEqualTo(8);
        assertThat(count(jdbc, "publisher")).isEqualTo(4);
        assertThat(count(jdbc, "author")).isEqualTo(6);
        assertThat(count(jdbc, "book_format")).isEqualTo(16);
        assertThat(count(jdbc, "book_stock")).isEqualTo(8);
        assertThat(count(jdbc, "related_book")).isEqualTo(3);
        assertThat(count(jdbc, "home_section")).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM book_stock WHERE available_quantity = 0", Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM publisher p WHERE NOT EXISTS "
                                + "(SELECT 1 FROM book b WHERE b.publisher_id = p.id)",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE display_rating IS NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE display_rating IS NOT NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE display_copies_sold IS NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE display_copies_sold IS NOT NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE tentative_delivery_date IS NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book WHERE tentative_delivery_date IS NOT NULL", Integer.class))
                .isGreaterThan(0);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM book_format WHERE currency_code <> 'INR'", Integer.class))
                .isZero();
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static List<String> migrationVersions(TestDatabases.Database database) {
        return Arrays.stream(Flyway.configure()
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
