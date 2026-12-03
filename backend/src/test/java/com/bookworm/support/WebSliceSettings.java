package com.bookworm.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.TestPropertySource;

/**
 * For web slice tests: they have no database, but the application still refuses to start without
 * the required datasource settings (RequiredSettingsEnvironmentPostProcessor). These values are
 * never used to connect; a slice context contains no DataSource.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:postgresql://slice-test.invalid:5432/unused",
    "spring.datasource.username=unused",
    "spring.datasource.password=unused-in-web-slice-tests"
})
public @interface WebSliceSettings {
}
