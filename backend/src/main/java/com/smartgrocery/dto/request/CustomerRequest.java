package com.smartgrocery.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CustomerRequest(
        @NotBlank(message = "Customer name is required")
        @Size(min = 2, max = 120, message = "Customer name must be between 2 and 120 characters")
        String name,

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[0-9+\\-\\s]{7,20}$", message = "Phone number format is invalid")
        String phone,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        LocalDate registrationDate
) {
}
