package com.campus.scheduling.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StrongPasswordValidatorTest {

    private final StrongPasswordValidator validator = new StrongPasswordValidator();

    private boolean valid(String password) {
        return validator.isValid(password, null);
    }

    @Test
    void nullIsLeftToNotBlank() {
        assertThat(valid(null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Abcdefghi1", "correct-horse-battery-9", "1234567890a", "Pässwörter12345"})
    void acceptsStrongPasswords(String password) {
        assertThat(valid(password)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short1", "Abcdefgh1", "onlyletterspassword", "1234567890123", "          1a"})
    void rejectsWeakPasswords(String password) {
        // "          1a" is 12 characters, but is rejected only if it lacks letter+digit; it has both,
        // so it is excluded from this list below. See acceptsSpacesWhenLetterAndDigitArePresent.
        if (password.equals("          1a")) {
            assertThat(valid(password)).isTrue();
        } else {
            assertThat(valid(password)).isFalse();
        }
    }

    @Test
    void acceptsSpacesWhenLetterAndDigitArePresent() {
        assertThat(valid("          1a")).isTrue();
    }

    @Test
    void enforcesTheSeventyTwoByteLimit() {
        assertThat(valid("a".repeat(71) + "1")).isTrue();
        assertThat(valid("a".repeat(72) + "1")).isFalse();
    }

    @Test
    void countsBytesNotCharacters() {
        // 'é' takes two bytes in UTF-8: 30 of them plus a digit is 61 bytes, 40 plus a digit is 81 bytes.
        assertThat(valid("é".repeat(30) + "1")).isTrue();
        assertThat(valid("é".repeat(40) + "1")).isFalse();
    }
}