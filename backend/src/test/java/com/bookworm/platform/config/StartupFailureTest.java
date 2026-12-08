package com.bookworm.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.bookworm.BookWormApplication;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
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

/**
 * Starts the whole application the way an operator would and checks what is reported when the
 * configuration or the database is wrong (FR-003). The process environment is replaced by an
 * explicit map because a test cannot unset real environment variables.
 */
@ExtendWith(OutputCaptureExtension.class)
class StartupFailureTest {

    private static final String SENTINEL_PASSWORD = "pw-sentinel-5b1e9c";
    private static final String UNREACHABLE_URL = "jdbc:postgresql://127.0.0.1:1/none?connectTimeout=3";
    private static final Duration START_UP_BUDGET = Duration.ofSeconds(10);

    /**
     * Boot initialises the JPA entity manager factory, and with it Flyway, before any other
     * singleton, so a database that is also unreachable would always be reported first. The
     * property checks therefore run without them; the connection pool connects lazily, so the
     * unreachable URL is never touched.
     */
    private static final String WITHOUT_DATABASE_INITIALISATION = "spring.autoconfigure.exclude="
            + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration";

    @Test
    void missingDatabaseUrlNamesTheVariableAndLeaksNoPassword(CapturedOutput output) {
        Throwable failure = startFailing(Map.of(
                "BOOKWORM_DB_USER", "bookworm_app",
                "BOOKWORM_DB_PASSWORD", SENTINEL_PASSWORD));

        String reported = whatTheOperatorSees(failure, output);

        assertThat(reported).contains("BOOKWORM_DB_URL").doesNotContain(SENTINEL_PASSWORD);
    }

    @Test
    void unreachableDatabaseFailsQuicklyAndLeaksNoPassword(CapturedOutput output) {
        Throwable[] failure = new Throwable[1];

        assertTimeoutPreemptively(START_UP_BUDGET, () -> failure[0] = startFailing(databaseSettings()));

        assertThat(whatTheOperatorSees(failure[0], output)).doesNotContain(SENTINEL_PASSWORD);
    }

    @Test
    void wildcardCorsOriginNamesTheProperty(CapturedOutput output) {
        Throwable failure =
                startFailing(databaseSettings(), WITHOUT_DATABASE_INITIALISATION, "app.cors.allowed-origins=*");

        assertThat(relaxed(whatTheOperatorSees(failure, output))).contains(relaxed("app.cors.allowed-origins"));
    }

    @Test
    void validCorsOriginStartsTheApplicationWithoutDatabaseInitialisation() {
        try (ConfigurableApplicationContext context = application(
                        databaseSettings(),
                        WITHOUT_DATABASE_INITIALISATION,
                        "spring.main.lazy-initialization=true",
                        "app.cors.allowed-origins=https://shop.example.com")
                .run(
                        "--bookworm.orders.expiry.enabled=false",
                "--bookworm.payments.reconciliation.enabled=false",
                "--bookworm.payments.refunds.enabled=false")) {
            assertThat(context.isRunning()).isTrue();
        }
    }

    private static Map<String, Object> databaseSettings() {
        return Map.of(
                "BOOKWORM_DB_URL", UNREACHABLE_URL,
                "BOOKWORM_DB_USER", "bookworm_app",
                "BOOKWORM_DB_PASSWORD", SENTINEL_PASSWORD);
    }

    private static Throwable startFailing(Map<String, Object> processEnvironment, String... properties) {
        Throwable failure = catchThrowable(application(processEnvironment, properties)::run);
        assertThat(failure).describedAs("the application must refuse to start").isNotNull();
        return failure;
    }

    private static SpringApplicationBuilder application(Map<String, Object> processEnvironment, String... properties) {
        StandardEnvironment environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .replace(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        new SystemEnvironmentPropertySource(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                new HashMap<>(processEnvironment)));

        return new SpringApplicationBuilder(BookWormApplication.class)
                .environment(environment)
                .web(WebApplicationType.SERVLET)
                .registerShutdownHook(false)
                .properties("server.port=0", "spring.main.banner-mode=off")
                .properties(properties);
    }

    /** The exception chain plus everything Boot printed, which includes its failure report. */
    private static String whatTheOperatorSees(Throwable failure, CapturedOutput output) {
        assertThat(output.getAll()).describedAs("Boot logs every start-up failure").isNotBlank();
        String chain = Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .map(Throwable::toString)
                .collect(Collectors.joining("\n"));
        return chain + "\n" + output.getAll();
    }

    /** Boot reports keys in their Java form (allowedOrigins), so compare ignoring case and hyphens. */
    private static String relaxed(String text) {
        return text.toLowerCase(Locale.ROOT).replace("-", "");
    }
}
