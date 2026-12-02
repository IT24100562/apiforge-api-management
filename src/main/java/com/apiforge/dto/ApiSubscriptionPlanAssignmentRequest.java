package com.apiforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ApiSubscriptionPlanAssignmentRequest(
        @NotNull
        @Positive
        @Schema(description = "ID of the active API plan to assign", example = "2")
        Long planId) {
}
