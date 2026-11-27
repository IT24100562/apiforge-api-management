package com.apiforge.dto;

import java.time.LocalDateTime;
import java.util.Set;

public record UserResponse(
        Long userId,
        String fullName,
        String email,
        boolean enabled,
        Set<String> roles,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
