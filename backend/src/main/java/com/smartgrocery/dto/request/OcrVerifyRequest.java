package com.smartgrocery.dto.request;

import com.smartgrocery.enums.ProductUnit;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OcrVerifyRequest(
        Long existingProductId,

        Long categoryId,

        @Size(min = 2, max = 150, message = "Product name must be between 2 and 150 characters")
        String productName,

        @Size(min = 1, max = 100, message = "Brand must be between 1 and 100 characters")
        String brand,

        @Pattern(regexp = "^$|^[a-zA-Z0-9._-]{4,64}$", message = "Barcode must be 4-64 alphanumeric characters, dots, underscores, or hyphens")
        String barcode,

        @Size(max = 2000, message = "Description must not exceed 2000 characters")
        String description,

        ProductUnit unit,

        @DecimalMin(value = "0.00", message = "Tax rate cannot be negative")
        @DecimalMax(value = "100.00", message = "Tax rate cannot exceed 100%")
        @Digits(integer = 3, fraction = 2, message = "Tax rate must have at most 3 integer digits and 2 decimal places")
        BigDecimal taxRate,

        @Min(value = 0, message = "Minimum stock threshold cannot be negative")
        Integer minStockThreshold,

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
