package com.smartgrocery.dto.response;

import com.smartgrocery.enums.ReportType;

public record ReportTypeInfoResponse(
        ReportType type,
        String title,
        String description,
        boolean supportsDateRange,
        boolean supportsDaysParam
) {
}
