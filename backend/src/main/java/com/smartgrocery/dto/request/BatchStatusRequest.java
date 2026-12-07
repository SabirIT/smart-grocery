package com.smartgrocery.dto.request;

import jakarta.validation.constraints.NotNull;

public record BatchStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
