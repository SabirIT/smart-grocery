package com.smartgrocery.dto.response;

import java.time.Instant;
import java.util.Set;

public record UserResponse(
        Long id,
        String fullName,
        String username,
        String email,
        String phone,
        boolean active,
        Set<String> roles,
        Instant createdAt
) {
}
