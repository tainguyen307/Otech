package com.vn.otech.profile.validation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vn.otech.profile.dto.ProfileUpdateRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

class ProfileUpdateRequestValidationTest {
    @Test
    void allowsProfileUpdatesWithoutChangingPassword() {
        assertValid(new ProfileUpdateRequest("Member", null, null, null, null, null));
    }

    @Test
    void validatesNewProfilePasswordWithTheStrongPasswordPolicy() {
        assertValid(new ProfileUpdateRequest("Member", null, null, "OldPassword1!", "NewPassword1!", "NewPassword1!"));
        assertInvalid(new ProfileUpdateRequest("Member", null, null, "OldPassword1!", "Password1", "Password1"));
    }

    private void assertInvalid(Object request) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertTrue(validator.validate(request).stream()
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("newPassword")));
        }
    }

    private void assertValid(Object request) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request).isEmpty());
        }
    }
}
