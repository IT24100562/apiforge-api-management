package com.apiforge.service;

import com.apiforge.dto.ApiCreateRequest;
import com.apiforge.dto.ApiLifecycleUpdateRequest;
import com.apiforge.dto.ApiResponse;
import com.apiforge.dto.ApiUpdateRequest;
import com.apiforge.entity.Api;
import com.apiforge.entity.ApiLifecycleStatus;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiRepository;
import com.apiforge.repository.ApiSubscriptionRepository;
import com.apiforge.repository.ApiVersionRepository;
import com.apiforge.security.ApiKeyAuthenticationToken;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
public class ApiService {

    private final ApiRepository apiRepository;
    private final ApiVersionRepository apiVersionRepository;
    private final ApiSubscriptionRepository subscriptionRepository;
    private final AuditLogService auditLogService;

    public ApiService(
            ApiRepository apiRepository,
            ApiVersionRepository apiVersionRepository,
            ApiSubscriptionRepository subscriptionRepository,
            AuditLogService auditLogService) {
        this.apiRepository = apiRepository;
        this.apiVersionRepository = apiVersionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<ApiResponse> findAll(
            Pageable pageable, String search, String httpMethod, String status) {
        Long apiKeyOwnerId = getAuthenticatedApiKeyOwnerId();
        if (apiKeyOwnerId != null) {
            return apiRepository.searchSubscribedApis(
                            search,
                            httpMethod,
                            status,
                            apiKeyOwnerId,
                            ApiSubscriptionStatus.APPROVED,
                            pageable)
                    .map(ApiService::toResponse);
        }
        return apiRepository.searchApis(search, httpMethod, status, pageable)
                .map(ApiService::toResponse);
    }

    @Transactional(readOnly = true)
    public ApiResponse findById(Long apiId) {
        Api api = findEntityById(apiId);
        Long apiKeyOwnerId = getAuthenticatedApiKeyOwnerId();
        if (apiKeyOwnerId != null
                && !subscriptionRepository.existsByDeveloper_UserIdAndApi_ApiIdAndStatus(
                        apiKeyOwnerId, apiId, ApiSubscriptionStatus.APPROVED)) {
            throw new AccessDeniedException("An approved subscription is required to read this API");
        }
        return toResponse(api);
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

    public ApiResponse updateLifecycle(Long apiId, ApiLifecycleUpdateRequest request) {
        Api api = apiRepository.findByIdForUpdate(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
        ApiLifecycleStatus previousStatus = api.getLifecycleStatus();
        ApiLifecycleStatus newStatus = request.status();

        if (!isValidLifecycleTransition(previousStatus, newStatus)) {
            throw new ConflictException(
                    "Lifecycle transition from " + previousStatus + " to " + newStatus + " is not allowed");
        }

        api.setLifecycleStatus(newStatus);
        Api saved = apiRepository.save(api);
        auditLogService.record(
                "LIFECYCLE_" + previousStatus + "_TO_" + newStatus,
                "API",
                saved.getApiId());
        return toResponse(saved);
    }

    public void delete(Long apiId) {
        Api api = apiRepository.findByIdForUpdate(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
        if (apiVersionRepository.existsByApi_ApiId(apiId)) {
            throw new ConflictException("API cannot be deleted while versions exist");
        }
        if (subscriptionRepository.existsByApi_ApiId(apiId)) {
            throw new ConflictException("API cannot be deleted while subscription history exists");
        }
        apiRepository.delete(api);
        auditLogService.record("DELETE", "API", apiId);
    }

    private Long getAuthenticatedApiKeyOwnerId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof ApiKeyAuthenticationToken apiKeyAuthentication)
                || !authentication.isAuthenticated()) {
            return null;
        }
        Long ownerId = apiKeyAuthentication.getOwnerId();
        if (ownerId == null) {
            throw new AccessDeniedException("API key owner is unavailable");
        }
        return ownerId;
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

    private boolean isValidLifecycleTransition(
            ApiLifecycleStatus currentStatus, ApiLifecycleStatus requestedStatus) {
        return switch (currentStatus) {
            case DRAFT -> requestedStatus == ApiLifecycleStatus.PUBLISHED;
            case PUBLISHED -> requestedStatus == ApiLifecycleStatus.DEPRECATED;
            case DEPRECATED -> requestedStatus == ApiLifecycleStatus.RETIRED;
            case RETIRED -> false;
        };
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
                api.getLifecycleStatus(),
                api.getCreatedAt(),
                api.getUpdatedAt());
    }
}
