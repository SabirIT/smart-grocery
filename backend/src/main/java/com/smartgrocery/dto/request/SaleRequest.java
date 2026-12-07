package com.smartgrocery.dto.request;

import com.smartgrocery.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record SaleRequest(
        @NotBlank(message = "Idempotency key is required")
        @Pattern(
                regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "Idempotency key must be a valid UUID"
        )
        String idempotencyKey,

        Long customerId,

        @DecimalMin(value = "0.00", message = "Discount amount cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Discount must have at most 10 integer digits and 2 decimals")
        BigDecimal discountAmount,

        @DecimalMin(value = "0.00", message = "Paid amount cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Paid amount must have at most 10 integer digits and 2 decimals")
        BigDecimal paidAmount,

        PaymentMethod paymentMethod,

        @Size(max = 100, message = "Payment reference must not exceed 100 characters")
        String paymentReference,

        @NotEmpty(message = "At least one sale item is required")
        @Valid
        List<SaleItemRequest> items
) {
}
