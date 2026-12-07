package com.smartgrocery.dto.response;

import com.smartgrocery.enums.ReturnStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductReturnResponse(
        Long id,
        String returnNumber,
        Long saleId,
        String invoiceNumber,
        Long customerId,
        String customerName,
        Long processedById,
        String processedByUsername,
        BigDecimal totalRefundAmount,
        String reason,
        ReturnStatus status,
        Instant returnDate,
        List<ReturnItemResponse> items
) {
}
