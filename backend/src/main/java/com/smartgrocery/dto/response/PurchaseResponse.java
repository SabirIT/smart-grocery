package com.smartgrocery.dto.response;

import com.smartgrocery.enums.PurchaseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseResponse(
        Long id,
        String purchaseNumber,
        Long supplierId,
        String supplierName,
        String supplierInvoiceNo,
        LocalDate purchaseDate,
        BigDecimal totalAmount,
        PurchaseStatus status,
        String notes,
        Long createdById,
        String createdByUsername,
        Instant createdAt,
        List<PurchaseItemResponse> items
) {
}
