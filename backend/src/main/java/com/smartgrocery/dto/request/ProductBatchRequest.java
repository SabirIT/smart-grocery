package com.smartgrocery.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProductBatchRequest(
        @NotNull(message = "Product ID is required")
        Long productId,

        @NotBlank(message = "Lot number is required")
        @Size(min = 1, max = 64, message = "Lot number must be between 1 and 64 characters")
        String lotNumber,

        LocalDate manufacturingDate,

        @NotNull(message = "Expiry date is required")
        LocalDate expiryDate,

        @NotNull(message = "MRP is required")
        @DecimalMin(value = "0.00", message = "MRP cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "MRP must have at most 10 integer digits and 2 decimal places")
        BigDecimal mrp,

        @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Selling price must have at most 10 integer digits and 2 decimal places")
        BigDecimal sellingPrice,

        @NotNull(message = "Purchase cost is required")
        @DecimalMin(value = "0.00", message = "Purchase cost cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Purchase cost must have at most 10 integer digits and 2 decimal places")
        BigDecimal purchaseCost,

        @NotNull(message = "Received quantity is required")
        @Min(value = 1, message = "Received quantity must be at least 1")
        Integer receivedQuantity,

        @Size(max = 255, message = "Remarks must not exceed 255 characters")
        String remarks
) {
}
