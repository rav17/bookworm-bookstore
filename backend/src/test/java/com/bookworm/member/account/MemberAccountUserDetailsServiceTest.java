package com.bookworm.member.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.platform.security.MemberPrincipal;
import com.bookworm.support.DatabaseBackedTest;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
class MemberAccountUserDetailsServiceTest extends DatabaseBackedTest {

    @Autowired
    private MemberAccountRepository memberAccounts;

    @Autowired
    private MemberRoleRepository memberRoles;

    @Autowired
    private MemberAccountUserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("username lookup is canonicalized and loads only persisted role authorities")
    void loadsAuthoritiesFromTheCustomerRole() {
        String username = "member" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        var now = Clock.systemUTC().instant();
        MemberAccount account = new MemberAccount(
                UUID.randomUUID(),
                username,
                null,
                passwordEncoder.encode("  CorrectHorse123  "),
                MemberAccountStatus.ACTIVE,
                now,
                now);
        account.addRole(memberRoles.findById("CUSTOMER").orElseThrow());
        memberAccounts.saveAndFlush(account);

        UserDetails details = userDetailsService.loadUserByUsername(username.toUpperCase(Locale.ROOT));

        assertThat(details).isInstanceOfSatisfying(
                MemberPrincipal.class,
                principal -> assertThat(principal.memberId()).isEqualTo(account.id()));
        assertThat(details.getUsername()).isEqualTo(username);
        assertThat(details.getPassword()).startsWith("{argon2id}");
        assertThat(details.getAuthorities())
                .extracting("authority")
                .containsExactlyInAnyOrder("member:read", "address:manage");
    }

    @Test
    @DisplayName("unknown usernames receive an Argon2id dummy hash without account authorities")
    void usesDummyHashForUnknownUsername() {
        UserDetails details = userDetailsService.loadUserByUsername("absent" + UUID.randomUUID());

        assertThat(details.getPassword()).startsWith("{argon2id}");
        assertThat(passwordEncoder.matches("  CorrectHorse123  ", details.getPassword())).isFalse();
        assertThat(details.getAuthorities()).isEmpty();
    }
}
