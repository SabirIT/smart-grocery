package com.smartgrocery.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record StoreSettingResponse(
        Long id,
        String storeName,
        String address,
        String phone,
        String gstin,
        Integer nearExpiryDays,
        BigDecimal defaultTaxPercent,
        Instant updatedAt
) {
}
