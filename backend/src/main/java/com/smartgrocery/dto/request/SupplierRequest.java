package com.smartgrocery.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank(message = "Supplier name is required")
        @Size(min = 2, max = 120, message = "Supplier name must be between 2 and 120 characters")
        String name,

        @NotBlank(message = "Contact number is required")
        @Pattern(regexp = "^[0-9+\\-\\s]{7,20}$", message = "Contact number format is invalid")
        String contactNumber,

        @Email(message = "Must be a valid email address")
        @Size(max = 120, message = "Email must not exceed 120 characters")
        String email,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address
) {
}
