package com.apiforge.service;

import com.apiforge.dto.ApiCreateRequest;
import com.apiforge.dto.ApiResponse;
import com.apiforge.dto.ApiUpdateRequest;
import com.apiforge.entity.Api;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
public class ApiService {

    private final ApiRepository apiRepository;
    private final AuditLogService auditLogService;

    public ApiService(ApiRepository apiRepository, AuditLogService auditLogService) {
        this.apiRepository = apiRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<ApiResponse> findAll(
            Pageable pageable, String search, String httpMethod, String status) {
        return apiRepository.searchApis(search, httpMethod, status, pageable)
                .map(ApiService::toResponse);
    }

    @Transactional(readOnly = true)
    public ApiResponse findById(Long apiId) {
        return toResponse(findEntityById(apiId));
    }

    public ApiResponse create(ApiCreateRequest request) {
        Api api = new Api();
        apply(api, request.name(), request.description(), request.baseUrl(), request.endpoint(),
                request.httpMethod(), request.status() == null ? "ACTIVE" : request.status());
        Api saved = apiRepository.save(api);
        auditLogService.record("CREATE", "API", saved.getApiId());
        return toResponse(saved);
    }

    public ApiResponse update(Long apiId, ApiUpdateRequest request) {
        Api api = findEntityById(apiId);
        apply(api, request.name(), request.description(), request.baseUrl(), request.endpoint(),
                request.httpMethod(), request.status());
        Api saved = apiRepository.save(api);
        auditLogService.record("UPDATE", "API", saved.getApiId());
        return toResponse(saved);
    }

    public void delete(Long apiId) {
        Api api = findEntityById(apiId);
        apiRepository.delete(api);
        auditLogService.record("DELETE", "API", apiId);
    }

    private Api findEntityById(Long apiId) {
        return apiRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
    }

    private void apply(Api api, String name, String description, String baseUrl, String endpoint,
                       String httpMethod, String status) {
        api.setName(name);
        api.setDescription(description);
        api.setBaseUrl(baseUrl);
        api.setEndpoint(endpoint);
        api.setHttpMethod(httpMethod.toUpperCase(Locale.ROOT));
        api.setStatus(status == null ? "ACTIVE" : status.toUpperCase(Locale.ROOT));
    }

    private static ApiResponse toResponse(Api api) {
        return new ApiResponse(
                api.getApiId(),
                api.getName(),
                api.getDescription(),
                api.getBaseUrl(),
                api.getEndpoint(),
                api.getHttpMethod(),
                api.getStatus(),
                api.getCreatedAt(),
                api.getUpdatedAt());
    }
}
