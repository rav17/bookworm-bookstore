package com.bookworm.platform.health;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.ContainerRuntimeGuard;
import com.bookworm.support.DedicatedPostgres;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@ExtendWith(ContainerRuntimeGuard.class)
@SpringBootTest(
        classes = BookWormApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "app.health.cache-ttl=PT1S"
        })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class HealthDatabaseIntegrationTest {

    private static final Logger LOG = LoggerFactory.getLogger(HealthDatabaseIntegrationTest.class);
    private static final Duration CHECK_DEADLINE = Duration.ofSeconds(30);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(100);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);

    private static DedicatedPostgres postgres;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("BOOKWORM_DB_URL", () -> postgres().jdbcUrl());
        registry.add("BOOKWORM_DB_USER", () -> postgres().username());
        registry.add("BOOKWORM_DB_PASSWORD", () -> postgres().password());
        registry.add("spring.datasource.url", () -> postgres().jdbcUrl());
        registry.add("spring.datasource.username", () -> postgres().username());
        registry.add("spring.datasource.password", () -> postgres().password());
        registry.add("spring.flyway.user", () -> postgres().username());
        registry.add("spring.flyway.password", () -> postgres().password());
    }

    @AfterAll
    static void stopPostgres() {
        if (postgres != null) {
            postgres.close();
            postgres = null;
        }
    }

    @Test
    void healthReportsDatabaseLossAndRecoversWithoutRestarting() throws Exception {
        HttpResponse<String> ready = getHealth();
        assertReady(ready);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success",
                        Integer.class))
                .as("Flyway applies V1 to the empty database during application startup")
                .isEqualTo(1);

        DedicatedPostgres database = postgres();
        long pauseStarted = System.nanoTime();
        database.pause();
        long resumeStarted;
        try {
            HttpResponse<String> unavailable = awaitStatus(
                    503, pauseStarted + CHECK_DEADLINE.toNanos(), CHECK_DEADLINE);
            long detectionMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - pauseStarted);
            assertProblem(unavailable);
            LOG.info("T031 database pause detected in {} ms", detectionMillis);
        } finally {
            resumeStarted = System.nanoTime();
            database.unpause();
        }

        HttpResponse<String> recovered = awaitStatus(
                200, resumeStarted + CHECK_DEADLINE.toNanos(), CHECK_DEADLINE);
        long recoveryMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - resumeStarted);
        assertReady(recovered);
        LOG.info("T031 database recovery observed in {} ms without restarting the application", recoveryMillis);
    }

    private HttpResponse<String> awaitStatus(int expectedStatus, long deadline, Duration timeout) throws Exception {
        HttpResponse<String> response = null;
        long responseAt = Long.MIN_VALUE;

        while (true) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                break;
            }

            response = getHealth(Duration.ofNanos(Math.min(REQUEST_TIMEOUT.toNanos(), remaining)));
            responseAt = System.nanoTime();
            if (response.statusCode() == expectedStatus && responseAt <= deadline) {
                return response;
            }

            remaining = deadline - responseAt;
            if (remaining > 0) {
                TimeUnit.NANOSECONDS.sleep(Math.min(POLL_INTERVAL.toNanos(), remaining));
            }
        }

        assertThat(response)
                .as("health endpoint returns HTTP %s within %s", expectedStatus, timeout)
                .isNotNull();
        assertThat(responseAt)
                .as("health response arrives within %s", timeout)
                .isLessThanOrEqualTo(deadline);
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        return response;
    }

    private HttpResponse<String> getHealth() throws Exception {
        return getHealth(REQUEST_TIMEOUT);
    }

    private HttpResponse<String> getHealth(Duration requestTimeout) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/health"))
                .timeout(requestTimeout)
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertReady(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
    }

    private static void assertProblem(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(response.body()).contains("\"code\":\"SERVICE_UNAVAILABLE\"");
    }

    private static synchronized DedicatedPostgres postgres() {
        if (postgres == null) {
            postgres = DedicatedPostgres.start();
        }
        return postgres;
    }
}
