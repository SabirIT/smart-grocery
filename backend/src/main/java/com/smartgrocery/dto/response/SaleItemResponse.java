package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SaleItemResponse(
        Long id,
        Long productBatchId,
        Long productId,
        String productName,
        String productBarcode,
        String lotNumber,
        LocalDate expiryDate,
        Integer quantity,
        BigDecimal unitMrp,
        BigDecimal unitSellingPrice,
        BigDecimal taxRateSnapshot,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal lineTotal
) {
}
