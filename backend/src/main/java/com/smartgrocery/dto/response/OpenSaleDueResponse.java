package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record OpenSaleDueResponse(
        Long saleId,
        String invoiceNumber,
        Instant saleDate,
        BigDecimal grandTotal,
        BigDecimal returnedAmount,
        BigDecimal paidAmount,
        BigDecimal dueAmount
) {
}
