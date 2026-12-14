package com.vn.otech.market.repository;

import com.vn.otech.entity.ProductCondition;
import java.math.BigDecimal;
import java.util.UUID;

public record ProductSearchFilter(
        String search,
        UUID categoryId,
        UUID sellerId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        ProductCondition condition,
        String location,
        Boolean statusIncludeSold,
        String sort,
        String cursor,
        int limit,
        boolean featured) {
}
