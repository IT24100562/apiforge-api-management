package com.apiforge.dto;

import java.time.Instant;

public record ApiKeyCreatedResponse(
        Long apiKeyId,
        String keyId,
        String name,
        String apiKey,
        Instant createdAt,
        Instant expiresAt) {

    @Override
    public String toString() {
        return "ApiKeyCreatedResponse[apiKeyId=" + apiKeyId
                + ", keyId=" + keyId
                + ", name=" + name
                + ", apiKey=<redacted>"
                + ", createdAt=" + createdAt
                + ", expiresAt=" + expiresAt + "]";
    }
}
