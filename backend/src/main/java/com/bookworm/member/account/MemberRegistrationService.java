package com.bookworm.member.account;

import com.bookworm.platform.error.ResourceConflictException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberRegistrationService {

    private static final String CUSTOMER_ROLE = "CUSTOMER";
    private static final String USERNAME_UNIQUE_CONSTRAINT = "uq_member_account_username";

    private final ObjectProvider<MemberAccountRepository> memberAccounts;
    private final ObjectProvider<MemberRoleRepository> memberRoles;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public MemberRegistrationService(
            ObjectProvider<MemberAccountRepository> memberAccounts,
            ObjectProvider<MemberRoleRepository> memberRoles,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.memberAccounts = memberAccounts;
        this.memberRoles = memberRoles;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public MemberProfileData register(RegisterMemberCommand command) {
        MemberAccountRepository accounts = memberAccounts.getObject();
        String username = command.username().toLowerCase(Locale.ROOT);
        if (accounts.existsByUsername(username)) {
            throw new ResourceConflictException();
        }

        MemberRole customerRole = memberRoles.getObject().findById(CUSTOMER_ROLE)
                .orElseThrow(() -> new IllegalStateException("The CUSTOMER role has not been seeded"));
        Instant now = clock.instant();
        MemberAccount member = new MemberAccount(
                UUID.randomUUID(),
                username,
                command.contactEmail(),
                passwordEncoder.encode(command.password()),
                MemberAccountStatus.ACTIVE,
                now,
                now);
        member.addRole(customerRole);

        MemberAccount saved;
        try {
            saved = accounts.saveAndFlush(member);
        } catch (DataIntegrityViolationException exception) {
            if (isUsernameConflict(exception)) {
                throw new ResourceConflictException();
            }
            throw exception;
        }
        return new MemberProfileData(saved.id(), saved.username(), saved.contactEmail());
    }

    private static boolean isUsernameConflict(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && USERNAME_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
