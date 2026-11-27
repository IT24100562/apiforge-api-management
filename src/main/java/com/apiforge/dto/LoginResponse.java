package com.apiforge.dto;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds) {
}
