package com.apiforge.dto;

import com.apiforge.entity.ApiPlanCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ApiPlanCreateRequest(
        @NotNull
        @Schema(description = "Supported immutable plan code.", allowableValues = {
                "FREE", "BASIC", "PREMIUM"
        })
        ApiPlanCode code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @NotNull @Positive Long dailyRequestLimit) {
}
