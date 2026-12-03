package com.bookworm.platform.web;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.filter.OncePerRequestFilter;

@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({
    SecurityConfig.class,
    FixtureSecurityConfig.class,
    FixtureController.class,
    CorrelationIdConfig.class,
    BoundedBodyConfig.class,
    BoundedBodyFilterTest.RequestModeConfiguration.class
})
@TestPropertySource(properties = "app.http.max-body-bytes=25")
class BoundedBodyFilterTest {

    private static final long LIMIT = 25L;
    private static final String EXACT_LIMIT_BODY = "{\"name\":\"a\",\"quantity\":1}";
    private static final String OVERSIZED_BODY = "{\"name\":\"abcd\",\"quantity\":1}";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a declared oversize JSON body is rejected before the request stream is read")
    void declaredOversizeBodyIsRejectedWithoutReading() throws Exception {
        MvcResult result = mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.valid())
                        .header(ContentLengthTestFilter.MODE_HEADER, ContentLengthTestFilter.FORBID_READ)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(OVERSIZED_BODY))
                .andExpect(problem(ErrorCode.PAYLOAD_TOO_LARGE))
                .andReturn();

        assertThat(result.getRequest().getAttribute(ContentLengthTestFilter.MODE_ATTRIBUTE))
                .isEqualTo(ContentLengthTestFilter.FORBID_READ);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a streamed JSON body that crosses the limit becomes a 413 problem")
    void streamedOversizeBodyIsRejected() throws Exception {
        MvcResult result = mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.valid())
                        .header(ContentLengthTestFilter.MODE_HEADER, ContentLengthTestFilter.HIDE_LENGTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(OVERSIZED_BODY))
                .andExpect(problem(ErrorCode.PAYLOAD_TOO_LARGE))
                .andReturn();

        assertThat(result.getRequest().getAttribute(ContentLengthTestFilter.MODE_ATTRIBUTE))
                .isEqualTo(ContentLengthTestFilter.HIDE_LENGTH);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("a JSON body exactly at the configured limit is accepted")
    void bodyAtLimitIsAccepted() throws Exception {
        assertThat(EXACT_LIMIT_BODY.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize((int) LIMIT);

        mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EXACT_LIMIT_BODY))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isEqualTo(200))
                .andExpect(jsonPath("$.name").value("a"))
                .andExpect(jsonPath("$.quantity").value(1));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RequestModeConfiguration {

        @Bean
        FilterRegistrationBean<ContentLengthTestFilter> contentLengthTestFilterRegistration() {
            FilterRegistrationBean<ContentLengthTestFilter> registration =
                    new FilterRegistrationBean<>(new ContentLengthTestFilter());
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 5);
            return registration;
        }
    }

    private static final class ContentLengthTestFilter extends OncePerRequestFilter {

        static final String MODE_HEADER = "X-Test-Body-Mode";
        static final String MODE_ATTRIBUTE = ContentLengthTestFilter.class.getName() + ".mode";
        static final String FORBID_READ = "forbid-read";
        static final String HIDE_LENGTH = "hide-length";

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String mode = request.getHeader(MODE_HEADER);
            request.setAttribute(MODE_ATTRIBUTE, mode);
            if (FORBID_READ.equals(mode)) {
                chain.doFilter(new HttpServletRequestWrapper(request) {
                    @Override
                    public ServletInputStream getInputStream() throws IOException {
                        throw new IOException("declared oversized body must not be read");
                    }
                }, response);
                return;
            }
            if (HIDE_LENGTH.equals(mode)) {
                chain.doFilter(new HttpServletRequestWrapper(request) {
                    @Override
                    public int getContentLength() {
                        return -1;
                    }

                    @Override
                    public long getContentLengthLong() {
                        return -1;
                    }

                    @Override
                    public String getHeader(String name) {
                        return "Content-Length".equalsIgnoreCase(name) ? null : super.getHeader(name);
                    }

                    @Override
                    public Enumeration<String> getHeaders(String name) {
                        return "Content-Length".equalsIgnoreCase(name)
                                ? Collections.emptyEnumeration()
                                : super.getHeaders(name);
                    }
                }, response);
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
