package com.apiforge.dto;

import java.time.Instant;

public record ApiKeyUsageSummaryResponse(
        Long apiKeyId,
        Instant from,
        Instant to,
        long requestCount,
        long successfulRequests,
        long clientErrorRequests,
        long serverErrorRequests,
        double averageDurationMs) {
}
