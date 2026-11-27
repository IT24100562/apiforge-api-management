package com.apiforge.dto;

import java.time.LocalDateTime;

public record AuditLogResponse(
        Long auditLogId,
        String actorEmail,
        String action,
        String entityType,
        String entityId,
        LocalDateTime createdAt) {
}
