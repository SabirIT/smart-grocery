package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseItemResponse(
        Long id,
        Long productBatchId,
        Long productId,
        String productName,
        String productBarcode,
        String lotNumber,
        LocalDate expiryDate,
        BigDecimal mrp,
        BigDecimal sellingPrice,
        Integer quantity,
        BigDecimal unitCost,
        BigDecimal lineTotal
) {
}
