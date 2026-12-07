package com.smartgrocery.dto.response;

import java.time.Instant;
import java.time.LocalDate;

public record CustomerResponse(
        Long id,
        String name,
        String phone,
        String address,
        LocalDate registrationDate,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
