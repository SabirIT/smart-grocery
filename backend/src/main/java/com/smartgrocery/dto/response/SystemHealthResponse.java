package com.smartgrocery.dto.response;

import java.time.Instant;

public record SystemHealthResponse(
        String application,
        String status,
        String database,
        Instant timestamp
) {
}
