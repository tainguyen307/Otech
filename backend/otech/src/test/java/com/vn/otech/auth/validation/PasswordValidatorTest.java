package com.vn.otech.auth.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordValidatorTest {
    private final PasswordValidator validator = new PasswordValidator();

    @Test
    void acceptsStrongPasswordAtTheUtf8ByteLimit() {
        assertTrue(validator.isValid("Aa1!" + "é".repeat(34), null));
    }

    @Test
    void acceptsEightUnicodeCodePoints() {
        assertTrue(validator.isValid("Aa1!" + "😀".repeat(4), null));
    }

    @Test
    void rejectsPasswordsBelowTheCodePointMinimum() {
        assertFalse(validator.isValid("Aa1!abc", null));
    }

    @Test
    void rejectsPasswordsAboveTheUtf8ByteLimit() {
        assertFalse(validator.isValid("Aa1!" + "é".repeat(35), null));
    }

    @Test
    void rejectsPasswordsMissingARequiredCharacterClass() {
        assertFalse(validator.isValid("password1!", null));
        assertFalse(validator.isValid("PASSWORD1!", null));
        assertFalse(validator.isValid("Password!", null));
        assertFalse(validator.isValid("Password1", null));
    }

    @Test
    void acceptsNullForOptionalFieldsButRejectsBlankValues() {
        assertTrue(validator.isValid(null, null));
        assertFalse(validator.isValid("", null));
        assertFalse(validator.isValid(" ", null));
    }
}
