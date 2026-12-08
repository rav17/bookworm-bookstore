package com.bookworm.member.account;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.platform.error.ResourceConflictException;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class MemberRegistrationServiceTest {

    @Test
    @DisplayName("a username unique-constraint race becomes a resource conflict")
    void mapsOnlyUsernameUniqueConstraintToConflict() {
        DataIntegrityViolationException duplicateUsername = violation(
                "uq_member_account_username");
        MemberRegistrationService service = serviceFailingOnInsert(duplicateUsername);

        assertThatThrownBy(() -> service.register(
                        new RegisterMemberCommand("member", "valid-password", null)))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    @DisplayName("unrelated integrity failures retain the sanitized unexpected-error handling")
    void propagatesUnrelatedIntegrityFailure() {
        DataIntegrityViolationException unrelated = violation("ck_member_account_status");
        MemberRegistrationService service = serviceFailingOnInsert(unrelated);

        assertThatThrownBy(() -> service.register(
                        new RegisterMemberCommand("member", "valid-password", null)))
                .isSameAs(unrelated);
    }

    private static MemberRegistrationService serviceFailingOnInsert(DataIntegrityViolationException failure) {
        MemberAccountRepository accounts = mock(MemberAccountRepository.class);
        when(accounts.existsByUsername("member")).thenReturn(false);
        when(accounts.saveAndFlush(any(MemberAccount.class))).thenThrow(failure);

        MemberRoleRepository roles = mock(MemberRoleRepository.class);
        when(roles.findById("CUSTOMER")).thenReturn(Optional.of(new MemberRole()));

        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("memberAccountRepository", accounts);
        beanFactory.registerSingleton("memberRoleRepository", roles);
        ObjectProvider<MemberAccountRepository> accountProvider =
                beanFactory.getBeanProvider(MemberAccountRepository.class);
        ObjectProvider<MemberRoleRepository> roleProvider = beanFactory.getBeanProvider(MemberRoleRepository.class);

        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("encoded");
        return new MemberRegistrationService(
                accountProvider,
                roleProvider,
                passwordEncoder,
                Clock.systemUTC());
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        ConstraintViolationException cause = new ConstraintViolationException(
                "database rejected the insert", new SQLException("database error"), constraintName);
        return new DataIntegrityViolationException("insert failed", cause);
    }
}
