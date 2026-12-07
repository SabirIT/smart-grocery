package com.smartgrocery.service;

import com.smartgrocery.dto.response.DashboardSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;

import java.time.LocalDate;

public interface DashboardService {

    DashboardSummaryResponse getSummary(LocalDate fromDate, LocalDate toDate, boolean includeFinancials);

    ProfitReportResponse getProfitReport(LocalDate fromDate, LocalDate toDate);
}
