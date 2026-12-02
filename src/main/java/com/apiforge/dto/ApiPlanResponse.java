package com.apiforge.dto;

import com.apiforge.entity.ApiPlanCode;

import java.time.LocalDateTime;

public record ApiPlanResponse(
        Long id,
        ApiPlanCode code,
        String name,
        String description,
        long dailyRequestLimit,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
