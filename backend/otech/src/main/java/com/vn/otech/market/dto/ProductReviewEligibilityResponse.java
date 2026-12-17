package com.vn.otech.market.dto;

import java.util.UUID;

public record ProductReviewEligibilityResponse(
        boolean eligible,
        boolean alreadyReviewed,
        UUID conversationId) {
}
