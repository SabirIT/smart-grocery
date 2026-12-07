package com.smartgrocery.dto.request;

import com.smartgrocery.enums.ReturnCondition;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReturnItemRequest(
        @NotNull(message = "Sale item ID is required")
        Long saleItemId,

        @NotNull(message = "Return quantity is required")
        @Min(value = 1, message = "Return quantity must be at least 1")
        Integer quantity,

        @NotNull(message = "Item condition is required")
        ReturnCondition condition
) {
}
