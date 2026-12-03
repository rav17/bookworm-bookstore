package com.bookworm.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class RequiredSettingsEnvironmentPostProcessorTest {

    private static final String SECRET = "pw-sentinel-5b1e9c";

    private final RequiredSettingsEnvironmentPostProcessor processor = new RequiredSettingsEnvironmentPostProcessor();

    @Test
    void acceptsSettingsSuppliedThroughTheEnvironment() {
        StandardEnvironment environment = environment(
                Map.of("BOOKWORM_DB_URL", "jdbc:postgresql://db/bookworm", "BOOKWORM_DB_USER", "app", "BOOKWORM_DB_PASSWORD", SECRET));

        assertThatCode(() -> run(environment)).doesNotThrowAnyException();
    }

    @Test
    void namesTheVariableThatIsMissing() {
        StandardEnvironment environment = environment(Map.of("BOOKWORM_DB_USER", "app", "BOOKWORM_DB_PASSWORD", SECRET));

        assertThatThrownBy(() -> run(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOKWORM_DB_URL")
                .hasMessageNotContaining("BOOKWORM_DB_USER")
                .hasMessageNotContaining("BOOKWORM_DB_PASSWORD");
    }

    @Test
    void namesEveryMissingVariableInOneMessage() {
        StandardEnvironment environment = environment(Map.of());

        assertThatThrownBy(() -> run(environment))
                .hasMessageContaining("BOOKWORM_DB_URL")
                .hasMessageContaining("BOOKWORM_DB_USER")
                .hasMessageContaining("BOOKWORM_DB_PASSWORD");
    }

    @Test
    void treatsABlankVariableAsMissing() {
        StandardEnvironment environment = environment(
                Map.of("BOOKWORM_DB_URL", "  ", "BOOKWORM_DB_USER", "app", "BOOKWORM_DB_PASSWORD", SECRET));

        assertThatThrownBy(() -> run(environment)).hasMessageContaining("BOOKWORM_DB_URL");
    }

    @Test
    void acceptsDirectOverridesWithoutAnyVariable() {
        StandardEnvironment environment = environment(Map.of());
        environment.getPropertySources().addFirst(new MapPropertySource("application-local", Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost/bookworm",
                "spring.datasource.username", "app",
                "spring.datasource.password", SECRET)));

        assertThatCode(() -> run(environment)).doesNotThrowAnyException();
    }

    @Test
    void namesThePropertyWhenNothingConfiguresIt() {
        StandardEnvironment environment = new StandardEnvironment();

        assertThatThrownBy(() -> run(environment)).hasMessageContaining("spring.datasource.url");
    }

    @Test
    void doesNotMistakeASecretThatLooksLikeAPlaceholderForAMissingOne() {
        StandardEnvironment environment = environment(Map.of(
                "BOOKWORM_DB_URL", "jdbc:postgresql://db/bookworm", "BOOKWORM_DB_USER", "app", "BOOKWORM_DB_PASSWORD", "p${x}w"));

        assertThatCode(() -> run(environment)).doesNotThrowAnyException();
    }

    @Test
    void neverPrintsAValue() {
        StandardEnvironment environment = environment(
                Map.of("BOOKWORM_DB_URL", "jdbc:postgresql://" + SECRET + "/db", "BOOKWORM_DB_USER", SECRET));

        assertThatThrownBy(() -> run(environment))
                .hasMessageContaining("BOOKWORM_DB_PASSWORD")
                .hasMessageNotContaining(SECRET);
    }

    private void run(StandardEnvironment environment) {
        processor.postProcessEnvironment(environment, new SpringApplication());
    }

    /** An environment shaped like the application's: process variables plus the placeholders in application.yml. */
    private static StandardEnvironment environment(Map<String, Object> variables) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new HashMap<>(variables)));
        Map<String, Object> applicationYml = new LinkedHashMap<>();
        applicationYml.put("spring.datasource.url", "${BOOKWORM_DB_URL}");
        applicationYml.put("spring.datasource.username", "${BOOKWORM_DB_USER}");
        applicationYml.put("spring.datasource.password", "${BOOKWORM_DB_PASSWORD}");
        environment.getPropertySources().addLast(new MapPropertySource("application.yml", applicationYml));
        return environment;
    }
}
