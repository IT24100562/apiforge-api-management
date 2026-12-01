package com.apiforge.dto;

import com.apiforge.entity.ApiLifecycleStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ApiLifecycleUpdateRequest(
        @NotNull
        @Schema(description = "Requested lifecycle state. Only the next valid state is accepted.")
        ApiLifecycleStatus status) {
}
