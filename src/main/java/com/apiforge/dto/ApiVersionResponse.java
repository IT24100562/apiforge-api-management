package com.apiforge.dto;

import java.time.LocalDateTime;

public record ApiVersionResponse(
        Long versionId,
        Long apiId,
        String version,
        String releaseNotes,
        String name,
        String description,
        String baseUrl,
        String endpoint,
        String httpMethod,
        LocalDateTime createdAt) {
}
