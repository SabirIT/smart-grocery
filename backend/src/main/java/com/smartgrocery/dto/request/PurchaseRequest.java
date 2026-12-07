package com.smartgrocery.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record PurchaseRequest(
        @NotNull(message = "Supplier ID is required")
        Long supplierId,

        @Size(max = 60, message = "Supplier invoice number must not exceed 60 characters")
        String supplierInvoiceNo,

        @NotNull(message = "Purchase date is required")
        LocalDate purchaseDate,

        @Size(max = 255, message = "Notes must not exceed 255 characters")
        String notes,

        Boolean confirmImmediately,

        @NotEmpty(message = "At least one purchase item is required")
        @Valid
        List<PurchaseItemRequest> items
) {
}
