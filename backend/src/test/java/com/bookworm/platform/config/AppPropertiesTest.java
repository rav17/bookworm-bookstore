package com.bookworm.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.diagnostics.FailureAnalyzer;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.core.io.support.SpringFactoriesLoader.ArgumentResolver;

class AppPropertiesTest {

    private static final List<FailureAnalyzer> ANALYZERS = SpringFactoriesLoader.forDefaultResourceLocation(
                    AppPropertiesTest.class.getClassLoader())
            .load(
                    FailureAnalyzer.class,
                    ArgumentResolver.of(BeanFactory.class, new DefaultListableBeanFactory())
                            .and(Environment.class, new StandardEnvironment()));

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(PropertiesOnly.class);

    @Test
    void usesSafeDefaultsWhenNothingIsConfigured() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            AppProperties properties = context.getBean(AppProperties.class);
            assertThat(properties.cors().allowedOrigins()).isEmpty();
            assertThat(properties.http().maxBodyBytes()).isEqualTo(1_048_576L);
            assertThat(properties.health().cacheTtl()).isEqualTo(Duration.ofSeconds(2));
        });
    }

    @Test
    void acceptsValidOverrides() {
        runner.withPropertyValues(
                        "app.cors.allowed-origins=https://shop.example.com:8443,http://localhost:5173",
                        "app.http.max-body-bytes=2048",
                        "app.health.cache-ttl=PT10S")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AppProperties properties = context.getBean(AppProperties.class);
                    assertThat(properties.cors().allowedOrigins())
                            .containsExactly("https://shop.example.com:8443", "http://localhost:5173");
                    assertThat(properties.http().maxBodyBytes()).isEqualTo(2048L);
                    assertThat(properties.health().cacheTtl()).isEqualTo(Duration.ofSeconds(10));
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "ftp://x", "https://x/path", "https://x/", "shop.example.com", "https://*.example.com"})
    void rejectsCorsOriginsThatAreNotPlainHttpOrigins(String origin) {
        runner.withPropertyValues("app.cors.allowed-origins=" + origin)
                .run(context -> assertRejectedNaming(context, "app.cors.allowed-origins"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void rejectsNonPositiveBodyLimit(String value) {
        runner.withPropertyValues("app.http.max-body-bytes=" + value)
                .run(context -> assertRejectedNaming(context, "app.http.max-body-bytes"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT0S", "PT11S"})
    void rejectsHealthCacheTtlOutsideZeroToTenSeconds(String value) {
        runner.withPropertyValues("app.health.cache-ttl=" + value)
                .run(context -> assertRejectedNaming(context, "app.health.cache-ttl"));
    }

    /**
     * Asserts on the report Boot prints at start-up, which is what an operator reads. Boot names the
     * property in its Java form (app.health.cacheTtl), so keys are compared the way Spring binds
     * them: ignoring case and hyphens.
     */
    private static void assertRejectedNaming(AssertableApplicationContext context, String key) {
        assertThat(context).hasFailed();
        assertThat(relaxed(startupReport(context.getStartupFailure()))).contains("property: " + relaxed(key));
    }

    private static String relaxed(String text) {
        return text.toLowerCase(Locale.ROOT).replace("-", "");
    }

    private static String startupReport(Throwable failure) {
        return ANALYZERS.stream()
                .map(analyzer -> analyzer.analyze(failure))
                .filter(Objects::nonNull)
                .map(FailureAnalysis::getDescription)
                .findFirst()
                .orElse("(no failure analyzer produced a report)");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppProperties.class)
    static class PropertiesOnly {}
}
