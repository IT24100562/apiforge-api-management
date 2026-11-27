package com.apiforge.dto;

import java.time.LocalDateTime;

public record DashboardResponse(
        long totalApis,
        long activeApis,
        long totalUsers,
        long enabledUsers,
        long requestsLast24Hours,
        long failedRequestsLast24Hours,
        LocalDateTime generatedAt) {
}
