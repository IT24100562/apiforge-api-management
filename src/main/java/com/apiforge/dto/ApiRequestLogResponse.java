package com.apiforge.dto;

import java.time.LocalDateTime;

public record ApiRequestLogResponse(
        Long logId,
        String username,
        String httpMethod,
        String path,
        int statusCode,
        long durationMs,
        String clientIp,
        LocalDateTime createdAt) {
}
