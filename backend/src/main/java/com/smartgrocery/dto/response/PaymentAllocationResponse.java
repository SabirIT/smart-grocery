package com.smartgrocery.dto.response;

import java.math.BigDecimal;

public record PaymentAllocationResponse(
        Long id,
        Long saleId,
        String invoiceNumber,
        Long purchaseId,
        String purchaseNumber,
        BigDecimal allocatedAmount
) {
}
