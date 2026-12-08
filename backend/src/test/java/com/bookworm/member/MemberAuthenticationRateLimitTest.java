package com.bookworm.member;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import org.springframework.context.ApplicationContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.util.concurrent.atomic.AtomicLong;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.authentication.rate-limit.cache-max-size=2"
        })
@AutoConfigureMockMvc
@Import(MemberAuthenticationRateLimitTest.RateLimitTestConfiguration.class)
class MemberAuthenticationRateLimitTest extends DatabaseBackedTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableTicker ticker;

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("the sixth failed sign-in from one peer is rate-limited and the window expires")
    void limitsFailedSignInsByDirectPeerAndExpiresTheWindow() throws Exception {
        String peerAddress = "192.0.2.71";

        for (int attempt = 0; attempt < 5; attempt++) {
            failedSignIn(peerAddress, "198.51.100." + (attempt + 1))
                    .andExpect(status().isUnauthorized())
                    .andExpect(problem(ErrorCode.INVALID_CREDENTIALS));
        }

        failedSignIn(peerAddress, "203.0.113.99")
                .andExpect(status().isTooManyRequests())
                .andExpect(problem(ErrorCode.TOO_MANY_REQUESTS))
                .andExpect(header().exists("Retry-After"));

        ticker.advance(Duration.ofMinutes(16));
        failedSignIn(peerAddress, "203.0.113.99")
                .andExpect(status().isUnauthorized())
                .andExpect(problem(ErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    @DisplayName("the sixth registration attempt is rate-limited with Retry-After")
    void limitsRegistrationAttempts() throws Exception {
        String peerAddress = "192.0.2.72";

        for (int attempt = 0; attempt < 5; attempt++) {
            invalidRegistration(peerAddress)
                    .andExpect(status().isBadRequest())
                    .andExpect(problem(ErrorCode.VALIDATION_FAILED));
        }

        invalidRegistration(peerAddress)
                .andExpect(status().isTooManyRequests())
                .andExpect(problem(ErrorCode.TOO_MANY_REQUESTS))
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    @DisplayName("the Caffeine cache retains no more peer windows than its configured maximum")
    void boundsTrackedPeerState() throws Exception {
        for (int peer = 1; peer <= 20; peer++) {
            failedSignIn("192.0.2." + peer, null)
                    .andExpect(status().isUnauthorized())
                    .andExpect(problem(ErrorCode.INVALID_CREDENTIALS));
        }

        Object cacheBean = applicationContext.getBean("authenticationAttemptCache");
        if (!(cacheBean instanceof com.github.benmanes.caffeine.cache.Cache<?, ?> cache)) {
            throw new AssertionError("authenticationAttemptCache must be a Caffeine cache");
        }
        cache.cleanUp();
        assertThat(cache.estimatedSize()).isLessThanOrEqualTo(2);
    }

    private org.springframework.test.web.servlet.ResultActions failedSignIn(
            String remoteAddress, String forwardedFor) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/auth/session")
                .with(CsrfCookie.valid())
                .with(peer(remoteAddress, forwardedFor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"unknown-member\",\"password\":\"valid-password-value\"}");
        return mockMvc.perform(request);
    }

    private org.springframework.test.web.servlet.ResultActions invalidRegistration(String remoteAddress)
            throws Exception {
        return mockMvc.perform(post("/api/v1/members")
                .with(CsrfCookie.valid())
                .with(peer(remoteAddress, null))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"bad username\",\"password\":\"valid-password-value\"}"));
    }

    private static RequestPostProcessor peer(String remoteAddress, String forwardedFor) {
        return request -> {
            request.setRemoteAddr(remoteAddress);
            if (forwardedFor != null) {
                request.addHeader("X-Forwarded-For", forwardedFor);
            }
            return request;
        };
    }

    @TestConfiguration
    static class RateLimitTestConfiguration {

        @Bean
        @Primary
        MutableTicker mutableTicker() {
            return new MutableTicker();
        }
    }

    static final class MutableTicker implements Ticker {

        private final AtomicLong nanos = new AtomicLong();

        @Override
        public long read() {
            return nanos.get();
        }

        void advance(Duration duration) {
            nanos.addAndGet(duration.toNanos());
        }

    }
}
