package com.vn.otech.market.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.vn.otech.entity.ProductCondition;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductSearchRequest {
    @Size(max = 120) String search;
    UUID categoryId;
    BigDecimal minPrice;
    BigDecimal maxPrice;
    ProductCondition condition;
    @Size(max = 120) String location;
    Boolean statusIncludeSold;
    @Size(max = 20) String sort = "newest";
    @Size(max = 256) String cursor;
    @Min(1) @Max(48) Integer limit;
}
