package com.smartgrocery.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record StoreSettingRequest(
        @NotBlank(message = "Store name is required")
        @Size(min = 2, max = 120, message = "Store name must be between 2 and 120 characters")
        String storeName,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        @Size(max = 20, message = "Phone must not exceed 20 characters")
        String phone,

        @Size(max = 20, message = "GSTIN must not exceed 20 characters")
        String gstin,

        @NotNull(message = "Near expiry days threshold is required")
        @Min(value = 1, message = "Near expiry days must be at least 1")
        @Max(value = 365, message = "Near expiry days must not exceed 365")
        Integer nearExpiryDays,

        @NotNull(message = "Default tax percent is required")
        @DecimalMin(value = "0.00", message = "Default tax percent cannot be negative")
        @DecimalMax(value = "100.00", message = "Default tax percent cannot exceed 100")
        @Digits(integer = 3, fraction = 2, message = "Default tax percent must have at most 3 integer digits and 2 decimals")
        BigDecimal defaultTaxPercent
) {
}
