package com.bookworm.platform.security;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Boot's default user, with a password it prints to the log at start-up, is a back door in any
 * service that forgets to define its own user store (FR-012, FR-017, R-06). The foundation defines
 * a deny-all user service, so neither the user nor the log line may exist.
 */
@WebSliceSettings
// A property no other test shares gives this class its own context, so its start-up output is captured here
// instead of by whichever earlier test happened to build an identical, cached context.
@TestPropertySource(properties = "bookworm.test.context=no-generated-password")
@ExtendWith(OutputCaptureExtension.class)
@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, FixtureSecurityConfig.class, FixtureController.class, CorrelationIdConfig.class})
class NoGeneratedPasswordTest {

    private static final String GENERATED_PASSWORD_LOG = "Using generated security password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("starting the application context logs no generated security password")
    void startUpLogsNoGeneratedPassword(CapturedOutput output) {
        boolean generatedPasswordWasLogged = output.getAll().contains(GENERATED_PASSWORD_LOG);
        assertThat(generatedPasswordWasLogged).isFalse();
    }

    @Test
    @DisplayName("control: Boot's default does log a generated password when no user service is defined")
    void defaultBehaviourWouldLogOne(CapturedOutput output) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(captured, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            System.setErr(capture);
            try {
                new WebApplicationContextRunner()
                        .withConfiguration(AutoConfigurations.of(
                                SecurityAutoConfiguration.class,
                                ServletWebSecurityAutoConfiguration.class,
                                UserDetailsServiceAutoConfiguration.class))
                        .run(started -> assertThat(started)
                                .hasNotFailed()
                                .hasSingleBean(InMemoryUserDetailsManager.class));
            } finally {
                System.setOut(originalOut);
                System.setErr(originalErr);
            }

            boolean generatedPasswordWasLogged =
                    captured.toString(StandardCharsets.UTF_8).contains(GENERATED_PASSWORD_LOG);
            assertThat(generatedPasswordWasLogged).isTrue();

            boolean generatedPasswordReachedConsole = output.getAll().contains(GENERATED_PASSWORD_LOG);
            assertThat(generatedPasswordReachedConsole).isFalse();
        }
    }

    @Test
    @DisplayName("no in-memory user store is registered and the username 'user' is unknown")
    void noInMemoryUsers() {
        assertThat(context.getBeansOfType(InMemoryUserDetailsManager.class)).isEmpty();

        UserDetailsService users = context.getBean(UserDetailsService.class);
        assertThatThrownBy(() -> users.loadUserByUsername("user")).isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    @DisplayName("a form login attempt as 'user' is a 401 problem, not a redirect or a login page")
    void formLoginAttemptIsRejected() throws Exception {
        mockMvc.perform(post("/login")
                        .with(CsrfCookie.valid())
                        .param("username", "user")
                        .param("password", "any-password"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    @DisplayName("HTTP Basic credentials are ignored: there is no basic login to guess against")
    void basicCredentialsAreRejected() throws Exception {
        mockMvc.perform(get("/fixture/protected").with(httpBasic("user", "any-password")))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                .andExpect(header().doesNotExist("WWW-Authenticate"));
    }
}
