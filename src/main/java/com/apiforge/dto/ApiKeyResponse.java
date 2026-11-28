package com.apiforge.dto;

import java.time.Instant;

public record ApiKeyResponse(
        Long apiKeyId,
        String keyId,
        String name,
        Instant createdAt,
        Instant expiresAt,
        Instant revokedAt) {
}
