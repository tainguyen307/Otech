package com.vn.otech.management.dto;

import com.vn.otech.auth.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

public record ResetUserPasswordRequest(
        @NotBlank @ValidPassword
        String newPassword) {
}
