package com.smartgrocery.dto.response;

public record AuthResponse(
        UserResponse user,
        String message
) {
}
