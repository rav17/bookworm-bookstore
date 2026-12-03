package com.bookworm.support;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TestDatabasesTest {

    @ParameterizedTest(name = "[{index}] drop({0}) is refused")
    @NullAndEmptySource
    @ValueSource(strings = {
        "postgres",
        "test",
        "bw_0123456789abcde",
        "bw_0123456789abcdef0",
        "BW_0123456789ABCDEF",
        "bw_0123456789abcdeg",
        "bw_0123456789abcdef; DROP DATABASE postgres",
        "bw_0123456789abcdef\" WITH (FORCE)",
        " bw_0123456789abcdef",
    })
    @DisplayName("only names the harness generated can be dropped")
    void dropRefusesForeignNames(String name) {
        // The check runs before any container is started, so this needs no container runtime.
        assertThatThrownBy(() -> TestDatabases.drop(name)).isInstanceOf(IllegalArgumentException.class);
    }
}
