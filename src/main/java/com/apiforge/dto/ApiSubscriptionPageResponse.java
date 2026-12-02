package com.apiforge.dto;

import java.util.List;

public record ApiSubscriptionPageResponse(
        List<ApiSubscriptionResponse> content,
        long totalElements,
        int totalPages,
        int size,
        int number,
        boolean first,
        boolean last,
        boolean empty) {
}
