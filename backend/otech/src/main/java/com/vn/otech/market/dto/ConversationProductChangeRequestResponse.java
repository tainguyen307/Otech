package com.vn.otech.market.dto;

import com.vn.otech.market.entity.ConversationProductChangeRequestStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record ConversationProductChangeRequestResponse(
        UUID id,
        ConversationProductChangeRequestStatus status,
        ProductSummary currentProduct,
        ProductSummary requestedProduct,
        UUID requestedBy,
        LocalDateTime createdAt,
        LocalDateTime respondedAt) {
    public record ProductSummary(UUID id, String title, String imageUrl) {
    }
}
