package com.apiforge.dto;

import jakarta.validation.constraints.NotNull;

public record ApiPlanActivationRequest(@NotNull Boolean active) {
}
