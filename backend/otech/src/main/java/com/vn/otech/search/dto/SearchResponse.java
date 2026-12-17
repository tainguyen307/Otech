package com.vn.otech.search.dto;

import com.vn.otech.post.dto.PostResponse;
import java.util.List;

public record SearchResponse(List<UserSearchResult> users, List<PostResponse> posts) {
}
