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

public record ProductRequest(
        @NotNull(message = "Category ID is required")
        Long categoryId,

        @NotBlank(message = "Product name is required")
        @Size(min = 2, max = 150, message = "Product name must be between 2 and 150 characters")
        String name,

        @NotBlank(message = "Brand is required")
        @Size(min = 1, max = 100, message = "Brand must be between 1 and 100 characters")
        String brand,

        @NotBlank(message = "Barcode is required")
        @Pattern(regexp = "^[a-zA-Z0-9._-]{4,64}$", message = "Barcode must be 4-64 alphanumeric characters, dots, underscores, or hyphens")
        String barcode,

        @Size(max = 2000, message = "Description must not exceed 2000 characters")
        String description,

        @NotNull(message = "Product unit is required")
        ProductUnit unit,

        @DecimalMin(value = "0.00", message = "Tax rate cannot be negative")
        @DecimalMax(value = "100.00", message = "Tax rate cannot exceed 100%")
        @Digits(integer = 3, fraction = 2, message = "Tax rate must have at most 3 integer digits and 2 decimal places")
        BigDecimal taxRate,

        @Min(value = 0, message = "Minimum stock threshold cannot be negative")
        Integer minStockThreshold,

        @Size(max = 255, message = "Image path must not exceed 255 characters")
        String imagePath
) {
}
