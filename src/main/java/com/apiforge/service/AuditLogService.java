package com.apiforge.service;

import com.apiforge.dto.AuditLogResponse;
import com.apiforge.entity.AuditLog;
import com.apiforge.repository.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(String action, String entityType, Object entityId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String actorEmail = authentication != null && authentication.isAuthenticated()
                ? authentication.getName()
                : "SYSTEM";
        record(actorEmail, action, entityType, entityId);
    }

    public void recordAsSystem(String action, String entityType, Object entityId) {
        record("SYSTEM", action, entityType, entityId);
    }

    private void record(String actorEmail, String action, String entityType, Object entityId) {
        auditLogRepository.save(new AuditLog(
                actorEmail,
                action,
                entityType,
                entityId == null ? null : entityId.toString()));
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> findAll(int page, int size) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size))
                .map(log -> new AuditLogResponse(
                        log.getAuditLogId(),
                        log.getActorEmail(),
                        log.getAction(),
                        log.getEntityType(),
                        log.getEntityId(),
                        log.getCreatedAt()));
    }
}
