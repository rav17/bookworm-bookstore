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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

@ExtendWith(OutputCaptureExtension.class)
class FailedMigrationTest extends DatabaseBackedTest {

    private static final Logger LOG = LoggerFactory.getLogger(FailedMigrationTest.class);
    private static final String FIXTURE_LOCATIONS = "classpath:db/migration,classpath:fixture-migrations";

    @Test
    void failedVersionElevenLeavesSchemaAndRetryWithoutFixtureSucceeds(CapturedOutput output) throws SQLException {
        TestDatabases.Database database = database();

        Throwable migrationFailure = startupFailure(database, FIXTURE_LOCATIONS);

        assertThat(migrationFailure).isNotNull();
        String reportedFailure = operatorVisibleFailure(migrationFailure, output).replace("\\\"", "\"");
        assertThat(reportedFailure)
                .contains("Failed to execute script V11__failing_fixture.sql")
                .contains("Migration of schema \"public\" to version \"11 - failing fixture\" failed!");

        List<MigrationState> historyAfterFailure = migrationHistory(database);
        LOG.info("T076 migration history after failed V10: {}", historyAfterFailure);
        assertThat(historyAfterFailure)
                .containsExactly(
                        new MigrationState("1", true),
                        new MigrationState("2", true),
                        new MigrationState("3", true),
                        new MigrationState("4", true),
                        new MigrationState("5", true),
                        new MigrationState("6", true),
                        new MigrationState("7", true),
                        new MigrationState("8", true),
                        new MigrationState("9", true),
                        new MigrationState("10", true));

        try (ConfigurableApplicationContext context = startApplication(database, null)) {
            assertThat(context.isRunning()).isTrue();
            List<MigrationState> historyAfterRetry = migrationHistory(database);
            LOG.info("T076 migration history after retry without fixture location: {}", historyAfterRetry);
            assertThat(historyAfterRetry)
                    .containsExactly(
                            new MigrationState("1", true),
                            new MigrationState("2", true),
                            new MigrationState("3", true),
                            new MigrationState("4", true),
                            new MigrationState("5", true),
                            new MigrationState("6", true),
                            new MigrationState("7", true),
                            new MigrationState("8", true),
                            new MigrationState("9", true),
                            new MigrationState("10", true));
        }
    }

    private static ConfigurableApplicationContext startApplication(
            TestDatabases.Database database, String flywayLocations) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        new HashMap<>(Map.of(
                                "BOOKWORM_DB_URL", database.jdbcUrl(),
                                "BOOKWORM_DB_USER", database.username(),
                                "BOOKWORM_DB_PASSWORD", database.password()))));

        SpringApplicationBuilder application = new SpringApplicationBuilder(BookWormApplication.class)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off");
        if (flywayLocations != null) {
            return application.run("--spring.flyway.locations=" + flywayLocations);
        }
        return application.run();
    }

    private static Throwable startupFailure(TestDatabases.Database database, String flywayLocations) {
        return catchThrowable(() -> {
            try (ConfigurableApplicationContext context = startApplication(database, flywayLocations)) {
                // Close an unexpectedly successful context before the assertion reports the missing failure.
            }
        });
    }

    private static List<MigrationState> migrationHistory(TestDatabases.Database database) throws SQLException {
        List<MigrationState> history = new ArrayList<>();
        try (Connection connection =
                        DriverManager.getConnection(database.jdbcUrl(), database.username(), database.password());
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank");
                ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                history.add(new MigrationState(result.getString("version"), result.getBoolean("success")));
            }
        }
        return List.copyOf(history);
    }

    private static String operatorVisibleFailure(Throwable failure, CapturedOutput output) {
        String causeChain = Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .map(Throwable::toString)
                .collect(Collectors.joining("\n"));
        return causeChain + "\n" + output.getAll();
    }

    private record MigrationState(String version, boolean success) {}
}
