package com.bookworm.platform.security;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Deny by default (FR-012, FR-013, SC-003): who gets 401, who gets 403, and that an anonymous caller
 * never gets a session.
 *
 * <p>MockMvc never emits a Set-Cookie for a session, so a cookie-only check would pass vacuously;
 * the anonymous cases assert the request's session directly instead. The authenticated cases do not:
 * spring-security-test's {@code TestSecurityContextRepository} stores the mock user in a session by
 * itself, so a session there would say nothing about the application. CSRF is exercised through the
 * real cookie double-submit pair ({@link CsrfCookie}), never through spring-security-test's
 * {@code csrf()}, which would replace the application's token repository in the shared context.
 */
@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, FixtureSecurityConfig.class, FixtureController.class, CorrelationIdConfig.class})
class SecurityDenyByDefaultTest {

    private static final String VALID_BODY = "{\"name\":\"widget\",\"quantity\":2}";

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/nope", "/fixture/protected", "/actuator/health"})
    @DisplayName("an anonymous call to any non-public path is a 401 problem with no login challenge and no redirect")
    void anonymousIsAuthenticationRequired(String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(header().doesNotExist("Location"))
                .andReturn();

        assertThat(result.getRequest().getSession(false)).as("session after anonymous GET").isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/v1/categories",
        "/api/v1/publishers",
        "/api/v1/books",
        "/api/v1/books/40000000-0000-0000-0000-000000000001",
        "/api/v1/books/40000000-0000-0000-0000-000000000001/reviews",
        "/api/v1/books/40000000-0000-0000-0000-000000000001/related",
        "/api/v1/home"
    })
    @DisplayName("only the exact catalogue read operations are public")
    void catalogueReadsArePublicWithoutCreatingASession(String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path)).andReturn();

        assertThat(result.getResponse().getStatus()).as(path).isNotIn(401, 403);
        assertThat(result.getRequest().getSession(false)).as("session after anonymous catalogue GET")
                .isNull();
    }

    @Test
    @DisplayName("the cart read is public and does not create an anonymous session")
    void guestCartReadIsPublicWithoutCreatingASession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/cart")).andReturn();

        assertThat(result.getResponse().getStatus()).isNotEqualTo(401);
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    @DisplayName("guest cart item writes are public when the CSRF cookie/header pair is valid")
    void guestCartMutationIsPublicWithValidCsrf() throws Exception {
        String path = "/api/v1/cart/items/60000000-0000-0000-0000-000000000001";
        MvcResult result = mockMvc.perform(put(path)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isNotEqualTo(401);
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    @DisplayName("coupon preview remains member-only")
    void couponPreviewRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/v1/cart/coupon")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"demo\"}"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    @DisplayName("a similarly named but unlisted catalogue path remains protected")
    void unlistedCataloguePathRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/books-admin"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    @DisplayName("a caller without the role gets a 403 ACCESS_DENIED problem")
    @WithMockUser(roles = "USER")
    void authenticatedWithoutRoleIsAccessDenied() throws Exception {
        mockMvc.perform(get("/fixture/admin"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    @Test
    @DisplayName("the roles gate is real: the same fixture admits ROLE_ADMIN and the protected fixture admits a user")
    @WithMockUser(roles = "ADMIN")
    void adminIsAdmitted() throws Exception {
        mockMvc.perform(get("/fixture/admin")).andExpect(status().isOk());
        mockMvc.perform(get("/fixture/protected")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("an authenticated call to an unknown path is a 404 NOT_FOUND problem")
    @WithMockUser(roles = "USER")
    void authenticatedUnknownPathIsNotFound() throws Exception {
        mockMvc.perform(get("/nope")).andExpect(problem(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("an anonymous state-changing call without a CSRF token is 401, not 403, and creates no session")
    void anonymousPostWithoutTokenIsAuthenticationRequired() throws Exception {
        MvcResult result = mockMvc.perform(post("/fixture/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                .andReturn();

        assertThat(result.getRequest().getSession(false)).as("session after anonymous POST").isNull();
    }

    @Test
    @DisplayName("an authenticated state-changing call without a CSRF token is a 403 ACCESS_DENIED problem")
    @WithMockUser(roles = "USER")
    void authenticatedPostWithoutTokenIsAccessDenied() throws Exception {
        mockMvc.perform(post("/fixture/echo").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    @Test
    @DisplayName("the same authenticated call with a matching cookie and header succeeds, so the 403 above is about the token")
    @WithMockUser(roles = "USER")
    void authenticatedPostWithTokenSucceeds() throws Exception {
        mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("a header that does not match the cookie is a 403: a forged token proves nothing")
    @WithMockUser(roles = "USER")
    void mismatchedTokenIsAccessDenied() throws Exception {
        mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.mismatched())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    @Test
    @DisplayName("the cookie alone is a 403: a cross-site form can make the browser send the cookie, not the header")
    @WithMockUser(roles = "USER")
    void cookieWithoutHeaderIsAccessDenied() throws Exception {
        mockMvc.perform(post("/fixture/echo")
                        .with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    @Test
    @DisplayName("an anonymous call hands out a readable XSRF-TOKEN cookie and never a session")
    void anonymousCallGetsCsrfCookieNotSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/fixture/protected")).andReturn();

        assertThat(result.getRequest().getSession(false)).as("session after anonymous GET").isNull();
        assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .as("the only cookie is the CSRF token, readable by the SPA (no HttpOnly)")
                .singleElement()
                .asString()
                .startsWith(CsrfCookie.COOKIE + "=")
                .doesNotContain("HttpOnly");
    }

    @Test
    @DisplayName("there is no logout endpoint to redirect from: a logout POST with a valid token is a plain 401")
    void logoutIsNotAnEndpoint() throws Exception {
        mockMvc.perform(post("/logout").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                .andExpect(header().doesNotExist("Location"));
    }
}
