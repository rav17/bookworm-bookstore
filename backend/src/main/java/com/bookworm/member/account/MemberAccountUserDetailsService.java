package com.bookworm.member.account;

import com.bookworm.platform.security.MemberPrincipal;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class MemberAccountUserDetailsService implements UserDetailsService {

    private final ObjectProvider<MemberAccountRepository> memberAccounts;
    private final String dummyEncodedPassword;

    public MemberAccountUserDetailsService(
            ObjectProvider<MemberAccountRepository> memberAccounts, PasswordEncoder passwordEncoder) {
        this.memberAccounts = memberAccounts;
        this.dummyEncodedPassword = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String canonicalUsername = canonicalize(username);
        MemberAccountRepository repository = memberAccounts.getIfAvailable();
        if (repository == null) {
            return dummyUser(canonicalUsername);
        }
        return repository.findForAuthenticationByUsername(canonicalUsername)
                .map(this::toUserDetails)
                .orElseGet(() -> dummyUser(canonicalUsername));
    }

    private UserDetails dummyUser(String username) {
        return User.withUsername(username)
                .password(dummyEncodedPassword)
                .authorities(Set.of())
                .build();
    }

    private UserDetails toUserDetails(MemberAccount member) {
        Set<String> authorities = member.roles().stream()
                .flatMap(role -> role.authorities().stream())
                .map(MemberAuthority::code)
                .collect(Collectors.toUnmodifiableSet());
        UserDetails credentials = User.withUsername(member.username())
                .password(member.passwordHash())
                .authorities(authorities.toArray(String[]::new))
                .disabled(member.status() == MemberAccountStatus.DISABLED)
                .build();
        return new MemberPrincipal(member.id(), credentials);
    }

    static String canonicalize(String username) {
        if (username == null) {
            return "";
        }
        return username.toLowerCase(Locale.ROOT);
    }
}
