package com.smartgrocery.dto.response;

import com.smartgrocery.enums.SaleStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long id,
        String invoiceNumber,
        String idempotencyKey,
        Long customerId,
        String customerName,
        String customerPhone,
        Long cashierId,
        String cashierUsername,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal grandTotal,
        BigDecimal paidAmount,
        BigDecimal dueAmount,
        SaleStatus saleStatus,
        Instant saleDate,
        List<SaleItemResponse> items
) {
}
