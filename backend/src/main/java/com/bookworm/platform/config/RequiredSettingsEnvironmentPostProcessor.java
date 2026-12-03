package com.bookworm.platform.config;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.util.StringUtils;

/**
 * Refuses to start when a required database setting is missing or blank, and names it (FR-003).
 *
 * <p>Boot's binder leaves an unresolvable {@code ${BOOKWORM_DB_URL}} in place as literal text, so
 * without this check the failure surfaces much later as a connection-pool complaint that names
 * nothing. Names are taken from the configured expression, never from a resolved value, so no
 * secret can appear in the message.
 */
public final class RequiredSettingsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final List<String> REQUIRED_KEYS =
            List.of("spring.datasource.url", "spring.datasource.username", "spring.datasource.password");

    /** A value that is exactly one placeholder with no default, such as ${BOOKWORM_DB_URL}. */
    private static final Pattern REQUIRED_PLACEHOLDER = Pattern.compile("^\\$\\{([^}:]+)}$");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<String> missing = REQUIRED_KEYS.stream()
                .map(key -> missingSetting(environment, key))
                .flatMap(Optional::stream)
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Required settings are missing or blank: " + String.join(", ", missing)
                    + ". Provide them as environment variables; values are never printed.");
        }
    }

    /** Runs after configuration files are loaded, so the placeholders in application.yml are visible. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private static Optional<String> missingSetting(ConfigurableEnvironment environment, String key) {
        String configured = configuredValue(environment, key);
        if (configured == null) {
            return Optional.of(key);
        }
        Matcher placeholder = REQUIRED_PLACEHOLDER.matcher(configured);
        boolean isPlaceholder = placeholder.matches();
        String resolved = environment.resolvePlaceholders(configured);
        boolean unresolved = isPlaceholder && resolved.equals(configured);
        if (unresolved || !StringUtils.hasText(resolved)) {
            return Optional.of(isPlaceholder ? placeholder.group(1) : key);
        }
        return Optional.empty();
    }

    /** The winning, unresolved value: sources are ordered by precedence. */
    private static String configuredValue(ConfigurableEnvironment environment, String key) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            Object value = source.getProperty(key);
            if (value != null) {
                return value.toString();
            }
        }
        return null;
    }
}
