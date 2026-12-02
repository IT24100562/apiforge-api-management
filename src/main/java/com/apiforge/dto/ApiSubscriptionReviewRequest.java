package com.apiforge.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApiSubscriptionReviewRequest(
        @NotNull Decision status,
        @Size(max = 500) String rejectionReason) {

    public enum Decision {
        APPROVED,
        REJECTED
    }
}
