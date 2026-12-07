package com.smartgrocery.dto.request;

import com.smartgrocery.enums.StockAdjustmentType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StockAdjustmentRequest(
        @NotNull(message = "Batch ID is required")
        Long batchId,

        @NotNull(message = "Adjustment type is required")
        StockAdjustmentType adjustmentType,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @NotBlank(message = "Remarks are required for stock adjustments")
        @Size(min = 3, max = 255, message = "Remarks must be between 3 and 255 characters")
        String remarks
) {
}
