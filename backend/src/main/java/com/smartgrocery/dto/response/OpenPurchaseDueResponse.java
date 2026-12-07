package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OpenPurchaseDueResponse(
        Long purchaseId,
        String purchaseNumber,
        String supplierInvoiceNo,
        LocalDate purchaseDate,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal dueAmount
) {
}
