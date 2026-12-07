package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record CustomerDueSummaryResponse(
        Long customerId,
        String customerName,
        String customerPhone,
        BigDecimal totalSalesAmount,
        BigDecimal totalReturnsAmount,
        BigDecimal netBilledAmount,
        BigDecimal totalPaidAmount,
        BigDecimal outstandingDue,
        List<OpenSaleDueResponse> openInvoices
) {
}
