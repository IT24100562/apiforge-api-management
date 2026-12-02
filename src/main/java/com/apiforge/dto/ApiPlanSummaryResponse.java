package com.apiforge.dto;

import com.apiforge.entity.ApiPlanCode;

public record ApiPlanSummaryResponse(
        Long id,
        ApiPlanCode code,
        String name,
        long dailyRequestLimit,
        boolean active) {
}
