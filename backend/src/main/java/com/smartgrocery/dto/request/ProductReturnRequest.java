package com.smartgrocery.dto.request;

import com.smartgrocery.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ProductReturnRequest(
        @NotNull(message = "Sale ID is required")
        Long saleId,

        @NotBlank(message = "Return reason is required")
        @Size(min = 3, max = 255, message = "Return reason must be between 3 and 255 characters")
        String reason,

        Boolean issueCashRefund,

        PaymentMethod refundMethod,

        @Size(max = 100, message = "Refund reference must not exceed 100 characters")
        String refundReference,

        @NotEmpty(message = "At least one return item is required")
        @Valid
        List<ReturnItemRequest> items
) {
}
