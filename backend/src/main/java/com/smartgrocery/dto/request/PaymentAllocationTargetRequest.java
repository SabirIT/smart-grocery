package com.smartgrocery.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PaymentAllocationTargetRequest(
        @NotNull(message = "Target document ID is required")
        Long targetId,

        @NotNull(message = "Allocated amount is required")
        @DecimalMin(value = "0.01", message = "Allocated amount must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Allocated amount must have at most 10 integer digits and 2 decimals")
        BigDecimal amount
) {
}
