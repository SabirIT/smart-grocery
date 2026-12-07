package com.smartgrocery.dto.response;

import com.smartgrocery.enums.StockMovementType;

import java.time.Instant;

public record StockMovementResponse(
        Long id,
        Long batchId,
        Long productId,
        String productName,
        String productBarcode,
        String lotNumber,
        StockMovementType movementType,
        Integer quantityDelta,
        Integer balanceAfter,
        String referenceType,
        Long referenceId,
        String remarks,
        Long performedById,
        String performedByUsername,
        Instant createdAt
) {
}
