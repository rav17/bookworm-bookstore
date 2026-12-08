package com.bookworm.member;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
@Import(MemberAccessControlTest.ProbeConfiguration.class)
class MemberAccessControlTest extends DatabaseBackedTest {

    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SecuredProbe securedProbe;

    @Test
    @DisplayName("only the explicit health, CSRF, registration, and login operations are public")
    void enforcesExplicitPublicAllowlist() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/csrf")).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(uniquePeer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"guest" + UUID.randomUUID().toString().replace("-", "").substring(0, 10)
                                + "\",\"password\":\"Valid-Password-12345\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .with(uniquePeer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"unknown-member\",\"password\":\"Valid-Password-12345\"}"))
                .andExpect(problem(ErrorCode.INVALID_CREDENTIALS));
        mockMvc.perform(get("/api/v1/members/me")).andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(get("/api/v1/members/me/addresses")).andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
        mockMvc.perform(get("/actuator/health")).andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));
    }

    @Test
    @WithMockUser(username = "missing-member", authorities = {"address:manage"})
    @DisplayName("profile access requires member:read even when the caller is authenticated")
    void deniesProfileCallerWithoutReadAuthority() throws Exception {
        mockMvc.perform(get("/api/v1/members/me")).andExpect(problem(ErrorCode.ACCESS_DENIED));
    }

    @Test
    @WithMockUser(username = "member", authorities = {"member:read"})
    @DisplayName("member:admin operations reject a customer and accept the reserved administrator authority")
    void protectsAdministrativePolicyProbe() {
        assertThatThrownBy(securedProbe::adminOnly).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @WithMockUser(username = "administrator", authorities = {"member:admin"})
    void admitsAdministratorToPolicyProbe() {
        assertThat(securedProbe.adminOnly()).isEqualTo("admin");
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor uniquePeer() {
        return request -> {
            request.setRemoteAddr("192.0.2." + PEER_ADDRESSES.incrementAndGet());
            return request;
        };
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {

        @Bean
        SecuredProbe securedProbe() {
            return new SecuredProbe();
        }
    }

    static class SecuredProbe {

        @PreAuthorize("hasAuthority('member:admin')")
        public String adminOnly() {
            return "admin";
        }
    }
}
