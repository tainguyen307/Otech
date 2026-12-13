package com.vn.otech.management.dto;

import com.vn.otech.auth.validation.PasswordLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ResetUserPasswordRequest(
        @NotBlank
        @PasswordLength
        @Pattern(
                regexp = "^(?=.*\\p{Ll})(?=.*\\p{Lu})(?=.*\\p{Nd})(?=.*[^\\p{L}\\p{N}\\s]).+$",
                message = "Password must contain an uppercase letter, a lowercase letter, a digit, and a special character")
        String newPassword) {
}
