package com.bookworm.support.fixtures;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Switches on method security for {@link FixtureController#adminResource()}. It defines no chain,
 * no user and no UserDetailsService: the fixtures sit behind the production deny-by-default chain,
 * and the context keeps the single deny-all user service. Tests authenticate with
 * {@code @WithMockUser}. {@code @TestConfiguration} keeps it out of component scanning; tests
 * opt in with {@code @Import}.
 */
@TestConfiguration(proxyBeanMethods = false)
@EnableMethodSecurity
public class FixtureSecurityConfig {
}
