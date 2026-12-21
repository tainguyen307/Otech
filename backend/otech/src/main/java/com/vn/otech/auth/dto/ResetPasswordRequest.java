package com.vn.otech.auth.dto;

import com.vn.otech.auth.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ResetPasswordRequest(
        @NotBlank @Pattern(regexp = "\\d{6}", message = "Reset code must contain 6 digits") String token,
        @NotBlank @ValidPassword
        String newPassword) {
}