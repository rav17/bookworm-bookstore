package com.bookworm.support;

import com.github.dockerjava.api.DockerClient;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A PostgreSQL container owned by one test, for cases that must break the database without
 * disturbing the shared one, such as pausing it to prove the health endpoint reports it down.
 */
public final class DedicatedPostgres implements AutoCloseable {

    private final PostgreSQLContainer container;

    private DedicatedPostgres(PostgreSQLContainer container) {
        this.container = container;
    }

    public static DedicatedPostgres start() {
        PostgreSQLContainer container = new PostgreSQLContainer(TestImages.POSTGRES);
        container.start();
        return new DedicatedPostgres(container);
    }

    public String jdbcUrl() {
        return container.getJdbcUrl();
    }

    public String username() {
        return container.getUsername();
    }

    public String password() {
        return container.getPassword();
    }

    /** Freezes the database so connections hang rather than being refused. */
    public void pause() {
        client().pauseContainerCmd(container.getContainerId()).exec();
    }

    public void unpause() {
        client().unpauseContainerCmd(container.getContainerId()).exec();
    }

    @Override
    public void close() {
        container.stop();
    }

    private static DockerClient client() {
        return DockerClientFactory.lazyClient();
    }
}
