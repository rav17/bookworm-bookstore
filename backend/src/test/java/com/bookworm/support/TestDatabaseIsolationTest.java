package com.bookworm.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestClassOrder;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestClassOrder(ClassOrderer.OrderAnnotation.class)
class TestDatabaseIsolationTest {

    private static final String PROBE_TABLE = "isolation_probe";
    private static final List<String> DATABASE_NAMES = new ArrayList<>();

    @BeforeAll
    void clearCollectedDatabaseNames() {
        DATABASE_NAMES.clear();
    }

    @Nested
    @Order(1)
    @TestInstance(TestInstance.Lifecycle.PER_METHOD)
    @SpringJUnitConfig(DatabaseConfiguration.class)
    class FirstDatabase extends DatabaseBackedTest {

        @Test
        void startsEmptyAndCanWriteItsOwnProbeTable(@Autowired JdbcTemplate jdbc) {
            assertThat(publicTableCount(jdbc)).isZero();
            String name = currentDatabaseName(jdbc);
            assertThat(name).isEqualTo(database().name());

            createProbeTable(jdbc, "first");
            DATABASE_NAMES.add(name);
            assertThat(probeValue(jdbc)).isEqualTo("first");
        }
    }

    @Nested
    @Order(2)
    @TestInstance(TestInstance.Lifecycle.PER_METHOD)
    @SpringJUnitConfig(DatabaseConfiguration.class)
    class SecondDatabase extends DatabaseBackedTest {

        @Test
        void startsEmptyAndCannotSeeTheFirstClassesTable(@Autowired JdbcTemplate jdbc) {
            assertThat(DATABASE_NAMES).hasSize(1);
            String firstDatabaseName = DATABASE_NAMES.get(0);
            assertThat(TestDatabases.exists(firstDatabaseName)).isFalse();
            String currentDatabaseName = currentDatabaseName(jdbc);
            assertThat(currentDatabaseName).isNotEqualTo(firstDatabaseName);
            assertThat(currentDatabaseName).isEqualTo(database().name());
            assertThat(publicTableCount(jdbc)).isZero();

            createProbeTable(jdbc, "second");
            DATABASE_NAMES.add(currentDatabaseName);
            assertThat(probeValue(jdbc)).isEqualTo("second");
        }
    }

    @AfterAll
    void bothDatabasesWereDroppedAfterTheirClasses() {
        if (DATABASE_NAMES.size() != 2) {
            return; // A nested runtime-guard failure already explains why lifecycle checks cannot run.
        }
        assertThat(DATABASE_NAMES).hasSize(2).doesNotHaveDuplicates();
        for (String name : DATABASE_NAMES) {
            assertThat(TestDatabases.exists(name)).as("database %s was dropped after its class", name).isFalse();
        }
    }

    private static int publicTableCount(JdbcTemplate jdbc) {
        return jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_schema = 'public'", Integer.class);
    }

    private static String currentDatabaseName(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select current_database()", String.class);
    }

    private static void createProbeTable(JdbcTemplate jdbc, String value) {
        jdbc.execute("create table " + PROBE_TABLE + " (id integer primary key, source text not null)");
        jdbc.update("insert into " + PROBE_TABLE + " (id, source) values (1, ?)", value);
    }

    private static String probeValue(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select source from " + PROBE_TABLE + " where id = 1", String.class);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class})
    static class DatabaseConfiguration {}
}
