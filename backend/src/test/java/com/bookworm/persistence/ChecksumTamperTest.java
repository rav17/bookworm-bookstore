package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.TestDatabases;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

@ExtendWith(OutputCaptureExtension.class)
class ChecksumTamperTest extends DatabaseBackedTest {

    @Test
    void checksumMismatchAndMissingAppliedMigrationFailStartup(CapturedOutput output) throws IOException, SQLException {
        TestDatabases.Database database = database();
        Integer originalChecksum;

        try (ConfigurableApplicationContext context = startApplication(database)) {
            assertThat(context.isRunning()).isTrue();
            originalChecksum = checksum(database);
            assertThat(originalChecksum).isNotNull();
        }

        int changedChecksum = originalChecksum ^ 1;
        updateChecksum(database, changedChecksum);
        try {
            Throwable checksumFailure = startupFailure(database, null);
            assertThat(checksumFailure).isNotNull();
            assertThat(operatorVisibleFailure(checksumFailure, output))
                    .contains("Migration checksum mismatch for migration version 1");
        } finally {
            updateChecksum(database, originalChecksum);
        }

        Path emptyMigrations = Files.createTempDirectory("t074-empty-migrations-");
        try {
            String location = "filesystem:" + emptyMigrations.toAbsolutePath().toString().replace('\\', '/');
            Throwable missingMigrationFailure = startupFailure(database, location);
            assertThat(missingMigrationFailure).isNotNull();
            assertThat(operatorVisibleFailure(missingMigrationFailure, output))
                    .contains("Detected applied migration not resolved locally: 1");
        } finally {
            Files.deleteIfExists(emptyMigrations);
        }
    }

    private static ConfigurableApplicationContext startApplication(TestDatabases.Database database) {
        return startApplication(database, null);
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

    private static Integer checksum(TestDatabases.Database database) throws SQLException {
        try (Connection connection = connect(database);
                PreparedStatement statement =
                        connection.prepareStatement("SELECT checksum FROM flyway_schema_history WHERE version = '1'");
                ResultSet result = statement.executeQuery()) {
            assertThat(result.next()).isTrue();
            return result.getObject(1, Integer.class);
        }
    }

    private static void updateChecksum(TestDatabases.Database database, int checksum) throws SQLException {
        try (Connection connection = connect(database);
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE flyway_schema_history SET checksum = ? WHERE version = '1'")) {
            statement.setInt(1, checksum);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private static Connection connect(TestDatabases.Database database) throws SQLException {
        return DriverManager.getConnection(database.jdbcUrl(), database.username(), database.password());
    }

    private static String operatorVisibleFailure(Throwable failure, CapturedOutput output) {
        String causeChain = Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .map(Throwable::toString)
                .collect(Collectors.joining("\n"));
        return causeChain + "\n" + output.getAll();
    }
}
