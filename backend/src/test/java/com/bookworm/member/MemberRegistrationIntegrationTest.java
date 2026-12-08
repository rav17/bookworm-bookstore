package com.bookworm.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.junit.jupiter.api.extension.ExtendWith;
@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class MemberRegistrationIntegrationTest extends DatabaseBackedTest {

    private static final String VALID_PASSWORD = "  CorrectHorse123  ";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("registration canonicalizes username and never returns or logs credential material")
    void registersCustomerWithoutExposingSecrets(CapturedOutput output) throws Exception {
        String username = "Member" + suffix();
        String password = VALID_PASSWORD;

        MvcResult result = register(username, password, "shared@example.test")
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.username").value(username.toLowerCase(Locale.ROOT)))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.roles").doesNotExist())
                .andExpect(jsonPath("$.authorities").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(password, "passwordHash");
        assertThat(output.getAll()).doesNotContain(password);
    }

    @Test
    @DisplayName("username uniqueness is case-insensitive")
    void rejectsCaseVariantDuplicateUsername() throws Exception {
        String username = "Case" + suffix();

        register(username, VALID_PASSWORD, null).andExpect(status().isCreated());
        register(username.toLowerCase(Locale.ROOT), VALID_PASSWORD, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_CONFLICT"));
    }

    @Test
    @DisplayName("concurrent case variants create one account and return a safe conflict")
    void concurrentDuplicateRegistrationReturnsConflict() throws Exception {
        String username = "Race" + suffix();
        ExecutorService requests = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = requests.submit(() -> registerAfterBarrier(
                    ready, start, username, VALID_PASSWORD));
            Future<Integer> second = requests.submit(() -> registerAfterBarrier(
                    ready, start, username.toLowerCase(Locale.ROOT), VALID_PASSWORD));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(first.get(30, TimeUnit.SECONDS)).isIn(201, 409);
            assertThat(second.get(30, TimeUnit.SECONDS)).isIn(201, 409);
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM member_account WHERE username = ?",
                            Integer.class,
                            username.toLowerCase(Locale.ROOT)))
                    .isEqualTo(1);
        } finally {
            start.countDown();
            requests.shutdownNow();
        }
    }

    @Test
    @DisplayName("contact email is optional and may be shared by different members")
    void allowsOptionalAndSharedContactEmail() throws Exception {
        register("member" + suffix(), VALID_PASSWORD, null).andExpect(status().isCreated());
        register("member" + suffix(), VALID_PASSWORD, "shared@example.test")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contactEmail").value("shared@example.test"));
        register("member" + suffix(), VALID_PASSWORD, "shared@example.test").andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "-invalid", "invalid-", "has space"})
    @DisplayName("malformed usernames are rejected")
    void rejectsMalformedUsernames(String username) throws Exception {
        register(username, VALID_PASSWORD, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("malformed contact email is rejected")
    void rejectsMalformedContactEmail() throws Exception {
        register("member" + suffix(), VALID_PASSWORD, "not-an-email")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("password boundaries count Unicode code points and preserve supplementary characters")
    void enforcesUnicodeCodePointPasswordBoundaries() throws Exception {
        register("member" + suffix(), "x".repeat(14), null).andExpect(status().isBadRequest());
        register("member" + suffix(), "\uD83D\uDE00".repeat(128), null).andExpect(status().isCreated());
        register("member" + suffix(), "x".repeat(129), null).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("public registration rejects client-controlled role, owner, status, and hash properties")
    void rejectsClientControlledAccountFields() throws Exception {
        String payload = """
                {
                  "username": "member%s",
                  "password": "%s",
                  "role": "ADMIN",
                  "authorities": ["member:admin"],
                  "memberId": "%s",
                  "status": "ACTIVE",
                  "passwordHash": "attacker-controlled"
                }
                """.formatted(suffix(), VALID_PASSWORD, UUID.randomUUID());

        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(uniquePeer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    private org.springframework.test.web.servlet.ResultActions register(
            String username, String password, String contactEmail) throws Exception {
        String emailProperty = contactEmail == null ? "" : ",\"contactEmail\":\"" + contactEmail + "\"";
        String payload = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"" + emailProperty + "}";

        return mockMvc.perform(post("/api/v1/members")
                .with(CsrfCookie.valid())
                .with(uniquePeer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload));
    }

    private int registerAfterBarrier(
            CountDownLatch ready, CountDownLatch start, String username, String password) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent registration barrier timed out");
        }
        return register(username, password, null).andReturn().getResponse().getStatus();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor uniquePeer() {
        return request -> {
            request.setRemoteAddr("198.51.100." + PEER_ADDRESSES.incrementAndGet());
            return request;
        };
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
