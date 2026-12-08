package com.bookworm.support.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.health.HealthController;
import com.bookworm.platform.health.HealthService;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.WebSliceSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * The fixtures expose a crashing endpoint and a protected one, so they must only exist in tests
 * that ask for them. This slice scans for every controller and imports nothing from the fixtures.
 */
@WebSliceSettings
@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, CorrelationIdConfig.class})
class FixturesAreNotScannedTest {

    @MockitoBean
    private HealthService healthService;

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("component scanning does not register the fixture controller or its security configuration")
    void fixturesAreOptIn() {
        assertThat(context.getBeanNamesForType(FixtureController.class)).isEmpty();
        assertThat(context.getBeanNamesForType(FixtureSecurityConfig.class)).isEmpty();
    }
}
