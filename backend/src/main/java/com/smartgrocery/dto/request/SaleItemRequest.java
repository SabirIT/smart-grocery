package com.smartgrocery.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SaleItemRequest(
        Long productId,

        @Size(max = 64, message = "Barcode must not exceed 64 characters")
        String barcode,

        @Size(max = 36, message = "QR token must not exceed 36 characters")
        String qrToken,

        Long batchId,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @DecimalMin(value = "0.00", message = "Discount amount cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Discount must have at most 10 integer digits and 2 decimals")
        BigDecimal discountAmount
) {
}
