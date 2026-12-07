package com.smartgrocery.dto.request;

import jakarta.validation.constraints.NotNull;

public record CategoryStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
