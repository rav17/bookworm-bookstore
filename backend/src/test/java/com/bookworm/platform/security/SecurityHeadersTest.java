package com.bookworm.platform.security;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.web.BoundedBodyConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({
    SecurityConfig.class,
    FixtureSecurityConfig.class,
    FixtureController.class,
    CorrelationIdConfig.class,
    BoundedBodyConfig.class
})
@TestPropertySource(properties = "app.http.max-body-bytes=25")
class SecurityHeadersTest {

    private static final String CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'";
    private static final Pattern VERSION_NUMBER = Pattern.compile("\\b\\d+\\.\\d+(?:\\.\\d+)?\\b");

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("success and not-found responses carry the agreed security headers")
    void successAndNotFoundResponsesAreHardened() throws Exception {
        MvcResult success = mockMvc.perform(get("/fixture/protected")).andReturn();
        assertThat(success.getResponse().getStatus()).isEqualTo(200);
        assertHardened(success.getResponse());

        MvcResult missing = mockMvc.perform(get("/fixture/missing")).andReturn();
        assertThat(missing.getResponse().getStatus()).isEqualTo(404);
        assertHardened(missing.getResponse());
    }

    @Test
    @DisplayName("authentication failures carry the agreed security headers")
    void unauthorizedResponseIsHardened() throws Exception {
        MvcResult unauthorized = mockMvc.perform(get("/fixture/protected")).andReturn();
        assertThat(unauthorized.getResponse().getStatus()).isEqualTo(401);
        assertHardened(unauthorized.getResponse());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a payload-too-large response carries the agreed security headers")
    void payloadTooLargeResponseIsHardened() throws Exception {
        MvcResult oversized = mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"abcd\",\"quantity\":1}"))
                .andExpect(problem(ErrorCode.PAYLOAD_TOO_LARGE))
                .andReturn();

        assertHardened(oversized.getResponse());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("HSTS is present only on a secure request")
    void hstsIsOnlyAddedToSecureRequests() throws Exception {
        MvcResult insecure = mockMvc.perform(get("/fixture/protected").secure(false)).andReturn();
        assertThat(insecure.getResponse().getHeader("Strict-Transport-Security")).isNull();

        MvcResult secure = mockMvc.perform(get("/fixture/protected").secure(true)).andReturn();
        assertThat(secure.getResponse().getHeader("Strict-Transport-Security")).contains("max-age=");
    }

    private static void assertHardened(MockHttpServletResponse response) {
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(CONTENT_SECURITY_POLICY);
        assertThat(response.getHeader("Server")).isNull();
        assertThat(response.getHeader("X-Powered-By")).isNull();

        List<String> values = response.getHeaderNames().stream()
                .flatMap(name -> response.getHeaders(name).stream())
                .toList();
        assertThat(values)
                .noneMatch(value -> value.toLowerCase(Locale.ROOT).contains("spring"))
                .noneMatch(value -> value.toLowerCase(Locale.ROOT).contains("tomcat"))
                .noneMatch(value -> VERSION_NUMBER.matcher(value).find());
    }
}
