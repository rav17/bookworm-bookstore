package com.bookworm.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestClassOrder;
import org.junit.jupiter.api.TestInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** S-7: exercises the real harness lifecycle, including Spring's cached datasource configuration. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestClassOrder(ClassOrderer.OrderAnnotation.class)
class PostgresHarnessSmokeTest {

    private static final Logger LOG = LoggerFactory.getLogger(PostgresHarnessSmokeTest.class);

    private final List<String> databaseNames = new ArrayList<>();
    private ApplicationContext firstContext;

    @Nested
    @Order(1)
    @TestInstance(TestInstance.Lifecycle.PER_METHOD)
    @SpringJUnitConfig(DatabaseConfiguration.class)
    class FirstDatabase extends DatabaseBackedTest {

        @Test
        void usesAnEmptyPostgres18Database(@Autowired JdbcTemplate jdbc, ApplicationContext context) {
            firstContext = context;
            verifyDatabase(jdbc);
        }
    }

    @Nested
    @Order(2)
    @TestInstance(TestInstance.Lifecycle.PER_METHOD)
    @SpringJUnitConfig(DatabaseConfiguration.class)
    class SecondDatabase extends DatabaseBackedTest {

        @Test
        void usesANewDatabaseAfterTheFirstIsDropped(@Autowired JdbcTemplate jdbc, ApplicationContext context) {
            assertThat(databaseNames).hasSize(1);
            assertThat(TestDatabases.exists(databaseNames.getFirst())).isFalse();
            assertThat(context).isNotSameAs(firstContext);
            verifyDatabase(jdbc);
            assertThat(databaseNames).doesNotHaveDuplicates();
        }
    }

    @AfterAll
    void bothClassesRanAndTheirDatabasesWereDropped() {
        if (databaseNames.size() != 2) {
            return; // A nested runtime-guard failure already explains why lifecycle checks cannot run.
        }
        assertThat(databaseNames).hasSize(2);
        for (String name : databaseNames) {
            assertThat(TestDatabases.exists(name)).as("database %s was dropped after its class", name).isFalse();
            LOG.info("S-7 database dropped after class: {}", name);
        }
    }

    private void verifyDatabase(JdbcTemplate jdbc) {
        String version = jdbc.queryForObject("select version()", String.class);
        assertThat(version).startsWith("PostgreSQL 18");
        String name = jdbc.queryForObject("select current_database()", String.class);
        assertThat(name).isEqualTo(DatabaseBackedTest.database().name());
        assertThat(jdbc.queryForObject(
                        "select count(*) from information_schema.tables where table_schema = 'public'", Integer.class))
                .isZero();
        databaseNames.add(name);
        LOG.info("S-7 PostgreSQL version: {}; database: {}", version, name);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class})
    static class DatabaseConfiguration {}
}
