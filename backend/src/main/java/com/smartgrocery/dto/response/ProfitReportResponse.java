package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ProfitReportResponse(
        LocalDate fromDate,
        LocalDate toDate,
        long totalSalesCount,
        BigDecimal grossSales,
        BigDecimal totalDiscounts,
        BigDecimal totalTaxCollected,
        BigDecimal totalReturnsAmount,
        BigDecimal netRevenue,
        BigDecimal estimatedCogs,
        BigDecimal grossProfit,
        List<DailyProfitPointResponse> dailyBreakdown
) {
}
