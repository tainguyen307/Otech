package com.vn.otech.profile.dto;

import com.vn.otech.auth.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @NotBlank @Size(max = 255) String fullName,
        @Size(max = 2000) String bio,
        @Size(max = 2000) String contactInfo,
        String oldPassword,
        @ValidPassword String newPassword,
        String confirmPassword) {
}