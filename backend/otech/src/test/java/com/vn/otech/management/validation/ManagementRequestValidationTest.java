package com.vn.otech.management.validation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vn.otech.management.dto.CreateManagerRequest;
import com.vn.otech.management.dto.ResetUserPasswordRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

class ManagementRequestValidationTest {
    @Test
    void resetPasswordRequiresAValidStrongPassword() {
        assertValid(new ResetUserPasswordRequest("NewPassword1!"));
        assertInvalid(new ResetUserPasswordRequest(" "));
        assertInvalid(new ResetUserPasswordRequest("password1!"));
        assertInvalid(new ResetUserPasswordRequest("Ab1!"));
        assertInvalid(new ResetUserPasswordRequest("Aa1!" + "é".repeat(36)));
    }

    @Test
    void managerCreationRequiresAValidStrongPassword() {
        assertValid(new CreateManagerRequest("Manager", "manager@example.com", "NewPassword1!"));
        assertInvalidField(
                new CreateManagerRequest("Manager", "manager@example.com", "Password1"), "password");
    }

    private void assertInvalid(Object request) {
        assertInvalidField(request, "newPassword");
    }

    private void assertInvalidField(Object request, String field) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertTrue(validator.validate(request).stream()
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals(field)));
        }
    }

    private void assertValid(Object request) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request).isEmpty());
        }
    }
}
