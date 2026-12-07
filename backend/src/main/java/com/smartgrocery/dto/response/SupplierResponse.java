package com.smartgrocery.dto.response;

import java.time.Instant;

public record SupplierResponse(
        Long id,
        String name,
        String contactNumber,
        String email,
        String address,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
