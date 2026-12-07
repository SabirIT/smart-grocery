package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardSummaryResponse(
        LocalDate fromDate,
        LocalDate toDate,
        long totalSalesCount,
        BigDecimal totalSalesRevenue,
        BigDecimal totalTaxCollected,
        BigDecimal totalReturnsAmount,
        BigDecimal netRevenue,
        BigDecimal estimatedCogs,
        BigDecimal grossProfit,
        long lowStockProductCount,
        long nearExpiryBatchCount,
        long expiredBatchCount,
        BigDecimal totalCustomerReceivables,
        BigDecimal totalSupplierPayables,
        List<TopProductMetricResponse> topSellingProducts
) {
}
