package com.apiforge.dto;

import com.apiforge.entity.ApiSubscriptionStatus;

import java.time.LocalDateTime;

public record ApiSubscriptionResponse(
        Long subscriptionId,
        Long developerId,
        Long apiId,
        String apiName,
        ApiSubscriptionStatus status,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt,
        Long reviewedById,
        String rejectionReason,
        ApiPlanSummaryResponse plan) {
}
