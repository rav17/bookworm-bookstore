package com.bookworm.platform.security;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, FixtureSecurityConfig.class, FixtureController.class, CorrelationIdConfig.class})
@TestPropertySource(properties = "app.cors.allowed-origins=https://shop.example.com")
class CorsAllowedOriginTest {

    private static final String ALLOWED_ORIGIN = "https://shop.example.com";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a configured origin gets only the explicit CORS methods and headers")
    void configuredOriginGetsAllowListedPreflight() throws Exception {
        MvcResult result = mockMvc.perform(options("/fixture/protected")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type, X-XSRF-TOKEN, X-Correlation-Id"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isEqualTo(ALLOWED_ORIGIN);
        assertThat(result.getResponse().getHeader("Access-Control-Allow-Credentials")).isEqualTo("true");
        assertThat(headerValues(result, "Access-Control-Allow-Methods"))
                .containsExactlyInAnyOrder("get", "post", "put", "patch", "delete", "options");
        assertThat(headerValues(result, "Access-Control-Allow-Headers"))
                .containsExactlyInAnyOrder("content-type", "x-xsrf-token", "x-correlation-id");
        assertThat(headerValues(result, "Access-Control-Expose-Headers"))
                .containsExactly("x-correlation-id");
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a preflight from an unconfigured origin is rejected as a problem without CORS grants")
    void unconfiguredOriginIsRejected() throws Exception {
        MvcResult result = mockMvc.perform(options("/fixture/protected")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andReturn();

        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isNull();
        assertThat(result.getResponse().getHeader("Access-Control-Allow-Credentials")).isNull();
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a configured origin cannot request a method outside the allow-list")
    void disallowedMethodIsRejected() throws Exception {
        MvcResult result = mockMvc.perform(options("/fixture/protected")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "TRACE"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andReturn();

        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isNull();
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a configured origin cannot request a header outside the allow-list")
    void disallowedHeaderIsRejected() throws Exception {
        MvcResult result = mockMvc.perform(options("/fixture/protected")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andReturn();

        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isNull();
    }

    private static Set<String> headerValues(MvcResult result, String name) {
        return result.getResponse().getHeaders(name).stream()
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }
}
