package com.bookworm.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The invariants of the foundation security chain that hold before and after the problem-rendering
 * entry points arrive. SecurityDenyByDefaultTest later pins the exact 401/403 bodies.
 */
@WebSliceSettings
@WebMvcTest(controllers = SecurityConfigTest.ProbeController.class)
@Import({SecurityConfig.class, SecurityConfigTest.ProbeController.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/health")
        String health() {
            return "ok";
        }

        @GetMapping("/api/v1/other")
        String other() {
            return "other";
        }
    }

    @Test
    @DisplayName("the health probe is reachable without credentials")
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("only GET is public on the health path, even with a valid CSRF token")
    void onlyGetIsPublic() throws Exception {
        mockMvc.perform(post("/api/v1/health").with(CsrfCookie.valid())).andExpect(deniedBySecurity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/other", "/api/v1/health/", "/nope"})
    @DisplayName("every other path is denied, with no redirect and no browser login challenge")
    void everythingElseIsDenied(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(deniedBySecurity())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(header().doesNotExist("Location"));
    }

    // 401 or 403 only: a 404 or 405 would mean the request got past security and reached MVC.
    private static ResultMatcher deniedBySecurity() {
        return result -> assertThat(result.getResponse().getStatus()).isIn(401, 403);
    }

    @Test
    @DisplayName("exactly one UserDetailsService exists and it knows no one")
    void noLocalUsers() {
        assertThat(context.getBeansOfType(UserDetailsService.class)).hasSize(1);

        UserDetailsService users = context.getBean(UserDetailsService.class);
        assertThatThrownBy(() -> users.loadUserByUsername("user")).isInstanceOf(UsernameNotFoundException.class);
    }
}
