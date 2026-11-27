package com.apiforge.controller;

import com.apiforge.dto.ApiRequestLogResponse;
import com.apiforge.dto.AuditLogResponse;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.service.ApiRequestLogService;
import com.apiforge.service.AuditLogService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/logs")
public class LogsController {

    private final ApiRequestLogService requestLogService;
    private final AuditLogService auditLogService;

    public LogsController(ApiRequestLogService requestLogService, AuditLogService auditLogService) {
        this.requestLogService = requestLogService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/requests")
    public Page<ApiRequestLogResponse> getRequestLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validatePagination(page, size);
        return requestLogService.findAll(page, size);
    }

    @GetMapping("/audit")
    public Page<AuditLogResponse> getAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validatePagination(page, size);
        return auditLogService.findAll(page, size);
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException("page must be non-negative and size must be between 1 and 100");
        }
    }
}
