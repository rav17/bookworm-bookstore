package com.bookworm.platform.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class DatabaseProbeTest {

    private static final String SECRET = "jdbc:postgresql://db.internal:5432/bookworm?password=hunter2";

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final DatabaseProbe probe = new DatabaseProbe(dataSource);

    private final Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        logs.start();
        rootLogger.addAppender(logs);
    }

    @AfterEach
    void releaseLogs() {
        rootLogger.detachAppender(logs);
    }

    @Test
    @DisplayName("a valid connection reports reachable, checked with a 2 second timeout, then closed")
    void validConnectionIsReachable() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(true);

        assertThat(probe.isReachable()).isTrue();

        verify(connection).isValid(2);
        verify(connection).close();
    }

    @Test
    @DisplayName("a connection that fails validation reports unreachable and is still closed")
    void invalidConnectionIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(false);

        assertThat(probe.isReachable()).isFalse();

        verify(connection).close();
    }

    @Test
    @DisplayName("failing to obtain a connection reports unreachable instead of throwing")
    void noConnectionIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException(SECRET));

        assertThat(probe.isReachable()).isFalse();
    }

    @Test
    @DisplayName("a runtime failure obtaining a connection reports unreachable instead of throwing")
    void runtimeFailureIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new IllegalStateException(SECRET));

        assertThat(probe.isReachable()).isFalse();
    }

    @Test
    @DisplayName("a connection that throws during validation reports unreachable and is still closed")
    void validationFailureIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenThrow(new SQLException(SECRET));

        assertThat(probe.isReachable()).isFalse();

        verify(connection).close();
    }

    @Test
    @DisplayName("a connection that cannot be closed reports unreachable instead of throwing")
    void closeFailureIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);
        doThrow(new SQLException(SECRET)).when(connection).close();

        assertThat(probe.isReachable()).isFalse();
    }

    @Test
    @DisplayName("driver error text, which can contain the connection URL, is never logged")
    void driverMessageIsNeverLogged() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException(SECRET));

        probe.isReachable();

        assertThat(logs.list).allSatisfy(event -> {
            assertThat(event.getFormattedMessage()).doesNotContain("hunter2");
            assertThat(event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy()))
                    .doesNotContain("hunter2");
        });
    }
}
