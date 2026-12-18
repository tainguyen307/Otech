package com.vn.otech.group.dto;

import java.util.UUID;

public record GroupMemberResponse(
        UUID userId,
        String fullName,
        String avatarUrl,
        String role) {
}
