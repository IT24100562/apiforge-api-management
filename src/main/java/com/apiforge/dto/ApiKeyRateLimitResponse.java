package com.apiforge.dto;

import java.time.Instant;

public record ApiKeyRateLimitResponse(
        Long apiKeyId,
        boolean enabled,
        int requestLimit,
        int windowSeconds,
        Long requestsUsed,
        Long remainingRequests,
        Instant windowStart,
        Instant windowEnd,
        Long resetAfterSeconds,
        Instant updatedAt) {
}
