package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ProductBatchResponse(
        Long id,
        Long productId,
        String productName,
        String brand,
        String barcode,
        String lotNumber,
        LocalDate manufacturingDate,
        LocalDate expiryDate,
        BigDecimal mrp,
        BigDecimal sellingPrice,
        BigDecimal purchaseCost,
        Integer receivedQuantity,
        Integer availableQuantity,
        Integer damagedQuantity,
        Integer expiredQuantity,
        Integer returnedQuantity,
        String qrToken,
        boolean active,
        boolean expired,
        boolean nearExpiry,
        Instant createdAt
) {
}
