package com.apiforge.service;

import com.apiforge.dto.ApiVersionCreateRequest;
import com.apiforge.dto.ApiVersionPageResponse;
import com.apiforge.dto.ApiVersionResponse;
import com.apiforge.entity.Api;
import com.apiforge.entity.ApiLifecycleStatus;
import com.apiforge.entity.ApiVersion;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiRepository;
import com.apiforge.repository.ApiVersionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
public class ApiVersionService {

    private final ApiRepository apiRepository;
    private final ApiVersionRepository apiVersionRepository;
    private final AuditLogService auditLogService;

    public ApiVersionService(
            ApiRepository apiRepository,
            ApiVersionRepository apiVersionRepository,
            AuditLogService auditLogService) {
        this.apiRepository = apiRepository;
        this.apiVersionRepository = apiVersionRepository;
        this.auditLogService = auditLogService;
    }

    public ApiVersionResponse create(Long apiId, ApiVersionCreateRequest request) {
        Api api = apiRepository.findByIdForUpdate(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
        if (api.getLifecycleStatus() == ApiLifecycleStatus.RETIRED) {
            throw new ConflictException("Cannot create a version for a retired API");
        }

        String versionLabel = request.version().trim();
        if (apiVersionRepository.existsByApi_ApiIdAndVersion(apiId, versionLabel)) {
            throw new ConflictException("API version already exists: " + versionLabel);
        }

        String httpMethod = request.httpMethod() == null
                ? api.getHttpMethod()
                : request.httpMethod().toUpperCase(Locale.ROOT);
        ApiVersion version = new ApiVersion(
                api,
                versionLabel,
                request.releaseNotes(),
                request.name() == null ? api.getName() : request.name(),
                request.description() == null ? api.getDescription() : request.description(),
                request.baseUrl() == null ? api.getBaseUrl() : request.baseUrl(),
                request.endpoint() == null ? api.getEndpoint() : request.endpoint(),
                httpMethod);

        ApiVersion saved = apiVersionRepository.save(version);
        auditLogService.record(
                "CREATE_VERSION",
                "API_VERSION",
                apiId + ":" + saved.getVersionId() + ":" + saved.getVersion());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ApiVersionPageResponse findAll(Long apiId, Pageable pageable) {
        requireApi(apiId);
        Page<ApiVersionResponse> result = apiVersionRepository.findAllByApi_ApiId(apiId, pageable)
                .map(ApiVersionService::toResponse);
        return new ApiVersionPageResponse(
                result.getContent(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getSize(),
                result.getNumber(),
                result.isFirst(),
                result.isLast(),
                result.isEmpty());
    }

    @Transactional(readOnly = true)
    public ApiVersionResponse findById(Long apiId, Long versionId) {
        requireApi(apiId);
        ApiVersion version = apiVersionRepository.findByVersionIdAndApi_ApiId(versionId, apiId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "API version not found: " + versionId));
        return toResponse(version);
    }

    private Api requireApi(Long apiId) {
        return apiRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
    }

    private static ApiVersionResponse toResponse(ApiVersion version) {
        return new ApiVersionResponse(
                version.getVersionId(),
                version.getApi().getApiId(),
                version.getVersion(),
                version.getReleaseNotes(),
                version.getName(),
                version.getDescription(),
                version.getBaseUrl(),
                version.getEndpoint(),
                version.getHttpMethod(),
                version.getCreatedAt());
    }
}
