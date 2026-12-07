package com.smartgrocery.dto.request;

import jakarta.validation.constraints.NotNull;

public record CustomerStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
