package com.apiforge.dto;

import com.apiforge.entity.ApiLifecycleStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public record ApiResponse(
        Long apiId,
        String name,
        String description,
        String baseUrl,
        String endpoint,
        String httpMethod,
        String status,
        @Schema(description = "Lifecycle state; changed only through the lifecycle endpoint")
        ApiLifecycleStatus lifecycleStatus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
