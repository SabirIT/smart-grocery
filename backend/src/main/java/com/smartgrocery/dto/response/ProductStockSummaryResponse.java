package com.smartgrocery.dto.response;

import com.smartgrocery.enums.ProductUnit;

import java.math.BigDecimal;

public record ProductStockSummaryResponse(
        Long productId,
        String productName,
        String brand,
        String barcode,
        Long categoryId,
        String categoryName,
        ProductUnit unit,
        Integer minStockThreshold,
        Integer totalAvailableQuantity,
        Integer expiredStockQuantity,
        Integer activeBatchCount,
        boolean lowStock,
        boolean outOfStock,
        BigDecimal stockValuationAtCost
) {
}
