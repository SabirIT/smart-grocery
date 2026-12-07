package com.smartgrocery.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseItemRequest(
        Long existingBatchId,

        Long productId,

        @Size(max = 64, message = "Lot number must not exceed 64 characters")
        String lotNumber,

        LocalDate manufacturingDate,

        LocalDate expiryDate,

        @DecimalMin(value = "0.00", message = "MRP cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "MRP must have at most 10 integer digits and 2 decimals")
        BigDecimal mrp,

        @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Selling price must have at most 10 integer digits and 2 decimals")
        BigDecimal sellingPrice,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @NotNull(message = "Unit cost is required")
        @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Unit cost must have at most 10 integer digits and 2 decimals")
        BigDecimal unitCost
) {
}
