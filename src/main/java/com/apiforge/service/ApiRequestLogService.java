package com.apiforge.service;

import com.apiforge.dto.ApiRequestLogResponse;
import com.apiforge.entity.ApiRequestLog;
import com.apiforge.repository.ApiRequestLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class ApiRequestLogService {

    private final ApiRequestLogRepository requestLogRepository;

    public ApiRequestLogService(ApiRequestLogRepository requestLogRepository) {
        this.requestLogRepository = requestLogRepository;
    }

    public void record(String username, String httpMethod, String path, int statusCode,
                       long durationMs, String clientIp) {
        requestLogRepository.save(new ApiRequestLog(
                username, httpMethod, path, statusCode, durationMs, clientIp));
    }

    @Transactional(readOnly = true)
    public Page<ApiRequestLogResponse> findAll(int page, int size) {
        return requestLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size))
                .map(log -> new ApiRequestLogResponse(
                        log.getLogId(),
                        log.getUsername(),
                        log.getHttpMethod(),
                        log.getPath(),
                        log.getStatusCode(),
                        log.getDurationMs(),
                        log.getClientIp(),
                        log.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public long countSince(LocalDateTime start) {
        return requestLogRepository.countByCreatedAtAfter(start);
    }

    @Transactional(readOnly = true)
    public long countFailuresSince(LocalDateTime start) {
        return requestLogRepository.countByCreatedAtAfterAndStatusCodeGreaterThanEqual(start, 400);
    }
}
