package com.vn.otech.post.dto;

import java.util.List;
import java.util.UUID;

import com.vn.otech.entity.GroupPostStatus;

public record PostResponse(
        UUID id,
        UUID groupId,
        UUID authorId,
        String name,
        String handle,
        String time,
        String avatar,
        List<String> images,
        String content,
        String tag,
        GroupPostStatus status,
        long likes,
        long comments,
        long shares,
        boolean likedByCurrentUser) {
}
