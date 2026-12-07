package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyProfitPointResponse(
        LocalDate date,
        long salesCount,
        BigDecimal grossSales,
        BigDecimal returnsAmount,
        BigDecimal netRevenue,
        BigDecimal estimatedCogs,
        BigDecimal grossProfit
) {
}
