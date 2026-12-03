package com.bookworm.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bookwormfixture.mismatch.MismatchedEntity;
import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.TestDatabases;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

@ExtendWith(OutputCaptureExtension.class)
class SchemaMismatchTest extends DatabaseBackedTest {

    @Test
    void unmigratedEntityFailsValidationButDefaultEntityScanStarts(CapturedOutput output) {
        TestDatabases.Database database = database();

        try (ConfigurableApplicationContext context = startApplication(database, false)) {
            assertThat(context.isRunning()).isTrue();
        }

        Throwable failure = startupFailure(database, true);

        assertThat(failure).isNotNull();
        assertThat(operatorVisibleFailure(failure, output))
                .contains("Schema validation: missing table [t075_mismatched_entity]");
    }

    private static ConfigurableApplicationContext startApplication(
            TestDatabases.Database database, boolean includeFixtureEntity) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        new HashMap<>(Map.of(
                                "BOOKWORM_DB_URL", database.jdbcUrl(),
                                "BOOKWORM_DB_USER", database.username(),
                                "BOOKWORM_DB_PASSWORD", database.password()))));

        Class<?>[] sources = includeFixtureEntity
                ? new Class<?>[] {BookWormApplication.class, FixtureEntityScanConfiguration.class}
                : new Class<?>[] {BookWormApplication.class};
        return new SpringApplicationBuilder(sources)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off")
                .run();
    }

    private static Throwable startupFailure(TestDatabases.Database database, boolean includeFixtureEntity) {
        return catchThrowable(() -> {
            try (ConfigurableApplicationContext context = startApplication(database, includeFixtureEntity)) {
                // Close an unexpectedly successful context before the assertion reports the missing failure.
            }
        });
    }

    private static String operatorVisibleFailure(Throwable failure, CapturedOutput output) {
        String causeChain = Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .map(Throwable::toString)
                .collect(Collectors.joining("\n"));
        return causeChain + "\n" + output.getAll();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = MismatchedEntity.class)
    static class FixtureEntityScanConfiguration {}
}
