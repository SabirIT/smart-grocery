package com.smartgrocery.dto.response;

import com.smartgrocery.enums.ProductUnit;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        Long categoryId,
        String categoryName,
        String name,
        String brand,
        String barcode,
        String description,
        ProductUnit unit,
        BigDecimal taxRate,
        Integer minStockThreshold,
        String imagePath,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
