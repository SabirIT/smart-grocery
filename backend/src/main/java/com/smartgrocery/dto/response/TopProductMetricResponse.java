package com.smartgrocery.dto.response;

import java.math.BigDecimal;

public record TopProductMetricResponse(
        Long productId,
        String productName,
        String barcode,
        long quantitySold,
        BigDecimal revenueGenerated
) {
}
