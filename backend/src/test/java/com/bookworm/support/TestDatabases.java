package com.bookworm.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.regex.Pattern;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One disposable PostgreSQL container per test run, from which each test class gets its own empty
 * database (FR-008). The container is started on first use and stopped when the JVM exits.
 */
public final class TestDatabases {

    private static final int POSTGRES_PORT = 5432;

    // Database names cannot be bound as parameters, so only names this class generated are accepted.
    private static final Pattern GENERATED_NAME = Pattern.compile("bw_[0-9a-f]{16}");

    private static PostgreSQLContainer shared;

    /** Connection details for one generated database. */
    public record Database(String name, String jdbcUrl, String username, String password) {}

    private TestDatabases() {}

    public static Database createFreshDatabase() {
        PostgreSQLContainer container = container();
        String name = "bw_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        executeAsAdmin(container, "CREATE DATABASE " + name);
        String url = "jdbc:postgresql://" + container.getHost() + ":" + container.getMappedPort(POSTGRES_PORT) + "/" + name;
        return new Database(name, url, container.getUsername(), container.getPassword());
    }

    /** Drops a generated database, disconnecting any client still holding it open. */
    public static void drop(String name) {
        requireGenerated(name);
        executeAsAdmin(container(), "DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
    }

    public static boolean exists(String name) {
        PostgreSQLContainer container = container();
        try (Connection connection = adminConnection(container);
                PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not query the test PostgreSQL container", e);
        }
    }

    private static synchronized PostgreSQLContainer container() {
        if (shared == null) {
            PostgreSQLContainer started = new PostgreSQLContainer(TestImages.POSTGRES);
            started.start();
            Runtime.getRuntime().addShutdownHook(new Thread(started::stop));
            shared = started;
        }
        return shared;
    }

    private static void requireGenerated(String name) {
        if (name == null || !GENERATED_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Not a generated test database name");
        }
    }

    private static Connection adminConnection(PostgreSQLContainer container) throws SQLException {
        return DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(), container.getPassword());
    }

    private static void executeAsAdmin(PostgreSQLContainer container, String sql) {
        try (Connection connection = adminConnection(container);
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not run a statement on the test PostgreSQL container", e);
        }
    }
}
