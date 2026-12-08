package com.bookworm.member.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.platform.validation.CodePointLength;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class MemberPasswordConfigurationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    @DisplayName("Argon2id hashes preserve the exact supplied password")
    void encodesAndMatchesPasswordWithoutWhitespaceNormalization() {
        PasswordEncoder encoder = new MemberPasswordConfiguration().memberPasswordEncoder();
        String password = "  CorrectHorse123  ";

        String encoded = encoder.encode(password);

        assertThat(encoded).startsWith("{argon2id}");
        assertThat(encoded).doesNotContain(password);
        assertThat(encoder.matches(password, encoded)).isTrue();
        assertThat(encoder.matches(password.trim(), encoded)).isFalse();
    }

    @Test
    @DisplayName("password length validation counts Unicode code points")
    void validatesUnicodeCodePointBoundaries() {
        assertThat(validator.validate(new PasswordFixture("😀".repeat(15)))).isEmpty();
        assertThat(validator.validate(new PasswordFixture("😀".repeat(128)))).isEmpty();
        assertThat(validator.validate(new PasswordFixture("x".repeat(14)))).hasSize(1);
        assertThat(validator.validate(new PasswordFixture("😀".repeat(129)))).hasSize(1);
    }

    private static final class PasswordFixture {

        @CodePointLength(min = 15, max = 128)
        private final String password;

        private PasswordFixture(String password) {
            this.password = password;
        }
    }
}
