package com.vn.otech.search.dto;

import java.util.UUID;

public record UserSearchResult(UUID id, String fullName, String avatarUrl, String bio) {
}
