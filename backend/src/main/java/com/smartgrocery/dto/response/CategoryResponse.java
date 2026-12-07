package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record CategoryResponse(
        Long id,
        String name,
        String description,
        BigDecimal defaultTaxRate,
        boolean active,
        Instant createdAt
) {
}
