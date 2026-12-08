package com.bookworm.platform.security;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ProblemWriter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.session.SessionFixationProtectionStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.filter.CorsFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Deny by default: only explicitly allowlisted operations are public (plus GET /docs/** under the
 * local profile). Member authentication uses the account module's persisted UserDetails lookup.
 */
@Configuration
@Import(CorsConfig.class)
public class SecurityConfig {

    // Swagger UI injects one style block; allow only its verified hash in this docs-only chain.
    private static final String DOCS_CONTENT_SECURITY_POLICY = "default-src 'none'; script-src 'self'; "
            + "style-src 'self'; style-src-elem 'self' 'sha256-RL3ie0nH+Lzz2YNqQN83mnU0J1ot4QL7b99vMdIX99w='; "
            + "img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'";

    @Bean
    @ConditionalOnBean(UserDetailsService.class)
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    @ConditionalOnMissingBean(UserDetailsService.class)
    UserDetailsService denyAllUserDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("No member account service is configured");
        };
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new SessionFixationProtectionStrategy();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /**
     * Exists only under the local profile and claims GET /docs/** ahead of the main chain, so a run
     * without the profile has no docs path in any permit list. Any other method on /docs/** is not
     * matched here and is denied by the main chain.
     */
    @Bean
    @Profile("local")
    @Order(1)
    SecurityFilterChain docsSecurityFilterChain(HttpSecurity http) {
        http.securityMatcher(PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/docs/**"))
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .headers(headers -> headers.contentSecurityPolicy(
                        policy -> policy.policyDirectives(DOCS_CONTENT_SECURITY_POLICY)))
                .requestCache(RequestCacheConfigurer::disable);
        return http.build();
    }

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JsonMapper jsonMapper,
            CorsConfigurationSource corsConfigurationSource,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository) {
        ProblemWriter problems = new ProblemWriter(jsonMapper);
        CorsFilter corsFilter = new CorsFilter(corsConfigurationSource);
        corsFilter.setCorsProcessor(new DefaultCorsProcessor() {
            @Override
            protected void rejectRequest(ServerHttpResponse response) throws IOException {
                // The caller below writes the shared problem format instead of Spring's plain-text response.
            }

            @Override
            public boolean processRequest(
                    CorsConfiguration configuration, HttpServletRequest request, HttpServletResponse response)
                    throws IOException {
                boolean accepted = super.processRequest(configuration, request, response);
                if (!accepted) {
                    problems.write(ErrorCode.ACCESS_DENIED, request, response);
                }
                return accepted;
            }
        });
        http.authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/health")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/categories",
                                "/api/v1/publishers",
                                "/api/v1/books",
                                "/api/v1/books/{bookId}",
                                "/api/v1/books/{bookId}/related",
                                "/api/v1/books/{bookId}/reviews",
                                "/api/v1/home")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/csrf")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/cart")
                        .permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/cart/items/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/cart/items/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/members", "/api/v1/auth/session")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                // The security chain runs before Spring MVC, so it cannot use the exception advice.
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(new ProblemAuthenticationEntryPoint(problems))
                        .accessDeniedHandler(new ProblemAccessDeniedHandler(problems)))
                // Use the explicitly constructed filter below; the default CorsConfigurer would add a
                // second CorsFilter with Spring's plain-text rejection response.
                .cors(AbstractHttpConfigurer::disable)
                // Cookie-based token for a browser app: the token lives in a cookie the script reads and echoes
                // back in a header, so a rejected call never needs a server-side session to hold it.
                .addFilterBefore(corsFilter, CsrfFilter.class)
                .csrf(csrf -> {
                    csrf.spa();
                    csrf.csrfTokenRepository(csrfTokenRepository);
                })
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                        .requireExplicitSave(true))
                // The defaults would add a /logout endpoint that redirects; sign-in, sessions and sign-out
                // arrive with the account feature, so none of them exists yet.
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // A JSON API has no redirect-after-login. Removing the request-cache configurer would not help: the
                // exception handling then falls back to a session-backed cache and saves the turned-away request
                // in a new session (and a JSESSIONID cookie), so the cache has to be replaced by one that stores nothing.
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .headers(headers -> headers.contentSecurityPolicy(
                        policy -> policy.policyDirectives(ProblemWriter.API_CONTENT_SECURITY_POLICY)));
        return http.build();
    }

    @Bean
    WebSecurityCustomizer problemForRejectedRequests(JsonMapper jsonMapper) {
        ProblemWriter problems = new ProblemWriter(jsonMapper);
        return web -> web.requestRejectedHandler(new ProblemRequestRejectedHandler(problems));
    }

}
