package com.bookworm.member;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class MemberSessionIntegrationTest extends DatabaseBackedTest {

    private static final String PASSWORD = "  Member-Password-123  ";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @Test
    @DisplayName("a successful login rotates the session ID and persists authentication for the profile")
    void savesAuthenticatedContextAndRotatesSessionId(CapturedOutput output) throws Exception {
        String username = registerMember();
        MockHttpSession preAuthenticationSession = new MockHttpSession(null, "pre-" + UUID.randomUUID());
        String previousSessionId = preAuthenticationSession.getId();

        MvcResult login = signIn(username, PASSWORD, preAuthenticationSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(header().doesNotExist("Location"))
                .andReturn();

        MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(authenticatedSession).isNotNull();
        assertThat(authenticatedSession.getId()).isNotEqualTo(previousSessionId);
        assertThat(environment.getProperty("server.servlet.session.cookie.http-only", Boolean.class))
                .isTrue();
        assertThat(environment.getProperty("server.servlet.session.cookie.same-site"))
                .isEqualTo("lax");
        assertThat(environment.getProperty("server.servlet.session.cookie.secure", Boolean.class))
                .isTrue();

        MvcResult profile = mockMvc.perform(get("/api/v1/members/me").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andReturn();
        assertThat(profile.getResponse().getContentAsString())
                .doesNotContain(PASSWORD, "passwordHash", "JSESSIONID", previousSessionId);
        assertThat(login.getResponse().getContentAsString())
                .doesNotContain(PASSWORD, "passwordHash", "JSESSIONID", previousSessionId);
        assertThat(output.getAll()).doesNotContain(PASSWORD, previousSessionId);
    }

    @Test
    @DisplayName("unknown usernames and wrong passwords produce the same generic response")
    void hidesWhetherTheUsernameExists() throws Exception {
        String username = registerMember();

        String unknownUser = signIn("absent" + suffix(), PASSWORD, null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(header().doesNotExist("Location"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String wrongPassword = signIn(username, PASSWORD + "wrong", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(header().doesNotExist("Location"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(normalizeCorrelationId(unknownUser)).isEqualTo(normalizeCorrelationId(wrongPassword));
        assertThat(unknownUser).doesNotContain(username, PASSWORD);
        assertThat(wrongPassword).doesNotContain(username, PASSWORD);
    }

    @Test
    @DisplayName("a missing or mismatched CSRF token blocks login and logout")
    void requiresCsrfForAuthenticationAndLogout() throws Exception {
        String username = registerMember();

        mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionPayload(username, PASSWORD)))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));

        MockHttpSession authenticated = (MockHttpSession) signIn(username, PASSWORD, null)
                .andExpect(status().isOk())
                .andReturn()
                .getRequest()
                .getSession(false);

        mockMvc.perform(post("/api/v1/auth/logout").session(authenticated))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    @Test
    @DisplayName("logout invalidates the session and subsequent profile access is anonymous")
    void logoutInvalidatesAuthentication() throws Exception {
        String username = registerMember();
        MockHttpSession authenticated = (MockHttpSession) signIn(username, PASSWORD, null)
                .andExpect(status().isOk())
                .andReturn()
                .getRequest()
                .getSession(false);

        MvcResult logout = mockMvc.perform(post("/api/v1/auth/logout")
                        .session(authenticated)
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent())
                        .andExpect(header().doesNotExist("Location"))
                        .andReturn();
        assertThat(logout.getResponse().getHeaders("Set-Cookie"))
                .anySatisfy(cookie -> assertThat(cookie).contains("XSRF-TOKEN=", "Max-Age=0"));

        mockMvc.perform(get("/api/v1/members/me").session(authenticated))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    @DisplayName("an expired or otherwise invalidated server session cannot authenticate a member")
    void invalidatedSessionIsUnauthenticated() throws Exception {
        String username = registerMember();
        MockHttpSession authenticated = (MockHttpSession) signIn(username, PASSWORD, null)
                .andExpect(status().isOk())
                .andReturn()
                .getRequest()
                .getSession(false);

        authenticated.invalidate();

        mockMvc.perform(get("/api/v1/members/me").session(authenticated))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    @DisplayName("CSRF bootstrap issues only a readable token cookie and does not create an authenticated session")
    void csrfBootstrapDoesNotCreateSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
        assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .singleElement()
                .asString()
                .startsWith("XSRF-TOKEN=")
                .doesNotContain("HttpOnly");
    }

    private String registerMember() throws Exception {
        String username = "member" + suffix();
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated());
        return username;
    }

    private org.springframework.test.web.servlet.ResultActions signIn(
            String username, String password, MockHttpSession session) throws Exception {
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request = post("/api/v1/auth/session")
                .with(CsrfCookie.valid())
                .contentType(MediaType.APPLICATION_JSON)
                .content(sessionPayload(username, password));
        if (session != null) {
            request.session(session).with(mockRequest -> {
                mockRequest.setRequestedSessionIdValid(true);
                return mockRequest;
            });
        }
        return mockMvc.perform(request);
    }

    private static String sessionPayload(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private static String normalizeCorrelationId(String problem) {
        return problem.replaceAll("\"correlationId\":\"[^\"]*\"", "\"correlationId\":\"redacted\"");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
