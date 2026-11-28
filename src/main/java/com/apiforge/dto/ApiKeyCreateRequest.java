package com.apiforge.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record ApiKeyCreateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Future Instant expiresAt) {
}
