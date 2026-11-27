package com.apiforge.dto;

import java.util.List;

public record ApiPageResponse(
        List<ApiResponse> content,
        long totalElements,
        int totalPages,
        int size,
        int number,
        boolean first,
        boolean last,
        boolean empty) {
}
