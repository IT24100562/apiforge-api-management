package com.apiforge.dto;

import java.time.LocalDateTime;

public record ApiResponse(
        Long apiId,
        String name,
        String description,
        String baseUrl,
        String endpoint,
        String httpMethod,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
