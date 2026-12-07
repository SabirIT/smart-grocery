package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record SupplierDueSummaryResponse(
        Long supplierId,
        String supplierName,
        String contactNumber,
        BigDecimal totalConfirmedPurchases,
        BigDecimal totalPaidAmount,
        BigDecimal outstandingPayable,
        List<OpenPurchaseDueResponse> openPurchases
) {
}
