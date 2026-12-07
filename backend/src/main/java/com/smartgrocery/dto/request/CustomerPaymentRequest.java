package com.smartgrocery.dto.request;

import com.smartgrocery.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record CustomerPaymentRequest(
        @NotNull(message = "Customer ID is required")
        Long customerId,

        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Payment amount must have at most 10 integer digits and 2 decimals")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        @Size(max = 100, message = "Transaction reference must not exceed 100 characters")
        String transactionReference,

        @Size(max = 255, message = "Notes must not exceed 255 characters")
        String notes,

        @Valid
        List<PaymentAllocationTargetRequest> allocations
) {
}
