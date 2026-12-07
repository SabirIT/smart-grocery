package com.smartgrocery.service;

import com.smartgrocery.dto.response.ReportTypeInfoResponse;
import com.smartgrocery.enums.ReportType;

import java.time.LocalDate;
import java.util.List;

public interface ReportService {

    List<ReportTypeInfoResponse> listAvailableReportTypes();

    byte[] generatePdfReport(ReportType reportType, LocalDate fromDate, LocalDate toDate, Integer days);
}
