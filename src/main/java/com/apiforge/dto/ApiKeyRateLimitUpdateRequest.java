package com.apiforge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;

public record ApiKeyRateLimitUpdateRequest(
        @NotNull @Schema(description = "Explicitly enable or disable enforcement for this key.")
        Boolean enabled,
        @NotNull @Min(1) @Max(10_000)
        @Schema(description = "Maximum admitted requests per fixed window.", minimum = "1",
                maximum = "10000", example = "60")
        Integer requestLimit,
        @NotNull @Min(1) @Max(3_600)
        @Schema(description = "Fixed-window length in seconds.", minimum = "1",
                maximum = "3600", example = "60")
        Integer windowSeconds) {
}
