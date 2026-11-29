package com.apiforge.dto;

import java.time.Instant;

public record ApiKeyUsageResponse(
        Long usageId,
        Long apiKeyId,
        String httpMethod,
        String path,
        int statusCode,
        long durationMs,
        Instant createdAt) {
}
