package com.apiforge.service;

import com.apiforge.dto.ApiKeyCreateRequest;
import com.apiforge.dto.ApiKeyCreatedResponse;
import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.dto.ApiKeyUsageResponse;
import com.apiforge.dto.ApiKeyUsageSummaryResponse;
import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiKeyUsage;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import com.apiforge.repository.ApiKeyUsageRepository;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.security.ApiUserPrincipal;
import com.apiforge.service.ApiKeyRateLimitPolicyOutboxService.ClaimedEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class ApiKeyService {

    private static final String DEVELOPER_ROLE = "DEVELOPER";
    private static final Duration MAXIMUM_VALIDITY = Duration.ofDays(90);
    private static final Duration MAXIMUM_ANALYTICS_RANGE = Duration.ofDays(90);
    private static final Duration DEFAULT_ANALYTICS_RANGE = Duration.ofDays(30);
    private static final List<String> USAGE_SORT_FIELDS = List.of(
            "usageId", "httpMethod", "path", "statusCode", "durationMs", "createdAt");

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyRateLimitPolicyRepository rateLimitPolicyRepository;
    private final ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository;
    private final ApiKeyUsageRepository apiKeyUsageRepository;
    private final ApiUserRepository userRepository;
    private final ApiKeyCryptography apiKeyCryptography;
    private final AuditLogService auditLogService;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository,
            ApiKeyRateLimitPolicyRepository rateLimitPolicyRepository,
            ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository,
            ApiKeyUsageRepository apiKeyUsageRepository,
            ApiUserRepository userRepository,
            ApiKeyCryptography apiKeyCryptography,
            AuditLogService auditLogService) {
        this.apiKeyRepository = apiKeyRepository;
        this.rateLimitPolicyRepository = rateLimitPolicyRepository;
        this.publicationEventRepository = publicationEventRepository;
        this.apiKeyUsageRepository = apiKeyUsageRepository;
        this.userRepository = userRepository;
        this.apiKeyCryptography = apiKeyCryptography;
        this.auditLogService = auditLogService;
    }

    public PreparedApiKey prepareCreateForCurrentUser(ApiKeyCreateRequest request) {
        ApiUser owner = findCurrentUser();
        Instant now = Instant.now();
        if (request.expiresAt() == null || !request.expiresAt().isAfter(now)) {
            throw new InvalidRequestException("expiresAt must be in the future");
        }
        if (request.expiresAt().isAfter(now.plus(MAXIMUM_VALIDITY))) {
            throw new InvalidRequestException("API keys cannot be valid for more than 90 days");
        }

        ApiKeyCryptography.GeneratedKey generatedKey = apiKeyCryptography.generate();
        ApiKey apiKey = new ApiKey();
        apiKey.setKeyId(generatedKey.keyId());
        apiKey.setSecretHash(generatedKey.secretHash());
        apiKey.setName(request.name().trim());
        apiKey.setOwner(owner);
        apiKey.setExpiresAt(request.expiresAt());

        ApiKey saved = apiKeyRepository.save(apiKey);
        ApiKeyRateLimitPolicy policy = new ApiKeyRateLimitPolicy(
                saved,
                true,
                ApiKeyRateLimitPolicy.DEFAULT_REQUEST_LIMIT,
                ApiKeyRateLimitPolicy.DEFAULT_WINDOW_SECONDS,
                0,
                Instant.now());
        rateLimitPolicyRepository.save(policy);
        ApiKeyRateLimitPolicyPublicationEvent publicationEvent =
                publicationEventRepository.saveAndFlush(new ApiKeyRateLimitPolicyPublicationEvent(
                saved.getApiKeyId(),
                owner.getUserId(),
                policy.getPolicyVersion(),
                policy.isEnabled(),
                policy.getRequestLimit(),
                policy.getWindowSeconds()));
        auditLogService.record("CREATE", "API_KEY", saved.getApiKeyId());
        return new PreparedApiKey(
                toCreatedResponse(saved, generatedKey.presentedKey()),
                new ClaimedEvent(
                        publicationEvent.getEventId(),
                        publicationEvent.getAggregateType(),
                        publicationEvent.getAggregateId(),
                        publicationEvent.getPolicyVersion(),
                        publicationEvent.getSnapshotPayload(),
                        publicationEvent.getPayloadHash(),
                        publicationEvent.hasValidPayloadHash(),
                        0,
                        "initial-activation"));
    }

    public record PreparedApiKey(
            ApiKeyCreatedResponse response,
            ClaimedEvent initialPolicyEvent) {
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> listForCurrentUser() {
        ApiUser owner = findCurrentUser();
        return findKeysForOwner(owner.getUserId())
                .stream()
                .map(ApiKeyService::toResponse)
                .toList();
    }

    public void revokeForCurrentUser(Long apiKeyId) {
        ApiUser owner = findCurrentUser();
        revoke(apiKeyId, owner);
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> listForUser(Long userId) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return findKeysForOwner(owner.getUserId())
                .stream()
                .map(ApiKeyService::toResponse)
                .toList();
    }

    public void revokeForUser(Long userId, Long apiKeyId) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        revoke(apiKeyId, owner);
    }

    public void recordUsage(
            Long apiKeyId,
            String httpMethod,
            String path,
            int statusCode,
            long durationMs,
            Instant createdAt) {
        ApiKey apiKey = apiKeyRepository.getReferenceById(apiKeyId);
        apiKeyUsageRepository.save(new ApiKeyUsage(
                apiKey, httpMethod, path, statusCode, durationMs, createdAt));
    }

    @Transactional(readOnly = true)
    public Page<ApiKeyUsageResponse> findUsageForCurrentUser(
            Long apiKeyId, int page, int size, String sort, Instant from, Instant to) {
        ApiUser owner = findCurrentUser();
        return findUsageForOwner(apiKeyId, owner, page, size, sort, from, to);
    }

    @Transactional(readOnly = true)
    public Page<ApiKeyUsageResponse> findUsageForUser(
            Long userId, Long apiKeyId, int page, int size, String sort, Instant from, Instant to) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return findUsageForOwner(apiKeyId, owner, page, size, sort, from, to);
    }

    @Transactional(readOnly = true)
    public ApiKeyUsageSummaryResponse summarizeUsageForCurrentUser(
            Long apiKeyId, Instant from, Instant to) {
        ApiUser owner = findCurrentUser();
        return summarizeUsageForOwner(apiKeyId, owner, from, to);
    }

    @Transactional(readOnly = true)
    public ApiKeyUsageSummaryResponse summarizeUsageForUser(
            Long userId, Long apiKeyId, Instant from, Instant to) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return summarizeUsageForOwner(apiKeyId, owner, from, to);
    }

    private void revoke(Long apiKeyId, ApiUser owner) {
        ApiKey apiKey = findKeyForOwner(apiKeyId, owner);
        if (apiKey.getRevokedAt() == null) {
            apiKey.setRevokedAt(Instant.now());
            auditLogService.record("REVOKE", "API_KEY", apiKey.getApiKeyId());
        }
    }

    private Page<ApiKeyUsageResponse> findUsageForOwner(
            Long apiKeyId, ApiUser owner, int page, int size, String sort, Instant from, Instant to) {
        findKeyForOwner(apiKeyId, owner);
        validatePagination(page, size);
        Pageable pageable = PageRequest.of(page, size, parseUsageSort(sort));
        Page<ApiKeyUsage> usagePage;
        if (from == null && to == null) {
            usagePage = apiKeyUsageRepository.findAllByApiKey_ApiKeyIdAndApiKey_Owner_UserId(
                    apiKeyId, owner.getUserId(), pageable);
        } else {
            DateRange range = validateRequestedRange(from, to);
            usagePage = apiKeyUsageRepository
                    .findAllByApiKey_ApiKeyIdAndApiKey_Owner_UserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                            apiKeyId, owner.getUserId(), range.from(), range.to(), pageable);
        }
        return usagePage.map(ApiKeyService::toUsageResponse);
    }

    private ApiKeyUsageSummaryResponse summarizeUsageForOwner(
            Long apiKeyId, ApiUser owner, Instant from, Instant to) {
        findKeyForOwner(apiKeyId, owner);
        DateRange range = resolveSummaryRange(from, to);
        ApiKeyUsageRepository.SummaryProjection summary = apiKeyUsageRepository.summarize(
                apiKeyId, owner.getUserId(), range.from(), range.to());
        return new ApiKeyUsageSummaryResponse(
                apiKeyId,
                range.from(),
                range.to(),
                summary.getRequestCount(),
                summary.getSuccessfulRequests(),
                summary.getClientErrorRequests(),
                summary.getServerErrorRequests(),
                summary.getAverageDurationMs());
    }

    private ApiKey findKeyForOwner(Long apiKeyId, ApiUser owner) {
        ApiKey apiKey = apiKeyRepository.findById(apiKeyId)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found"));
        if (!owner.getUserId().equals(apiKey.getOwner().getUserId())) {
            throw new ResourceNotFoundException("API key not found");
        }
        return apiKey;
    }

    private List<ApiKey> findKeysForOwner(Long ownerId) {
        return apiKeyRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId)
                .stream()
                .filter(apiKey -> ownerId.equals(apiKey.getOwner().getUserId()))
                .toList();
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException(
                    "page must be non-negative and size must be between 1 and 100");
        }
    }

    private static Sort parseUsageSort(String sort) {
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new InvalidRequestException("sort must use the format field,direction");
        }
        String field = parts[0].trim();
        String direction = parts[1].trim();
        if (!USAGE_SORT_FIELDS.contains(field)) {
            throw new InvalidRequestException("sort field is not supported");
        }
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new InvalidRequestException("sort direction must be asc or desc");
        }
        Sort.Direction sortDirection = Sort.Direction.fromString(direction);
        Sort sortByField = Sort.by(sortDirection, field);
        return "usageId".equals(field)
                ? sortByField
                : sortByField.and(Sort.by(Sort.Direction.ASC, "usageId"));
    }

    private static DateRange resolveSummaryRange(Instant from, Instant to) {
        Instant now = Instant.now();
        if (from == null && to == null) {
            return new DateRange(now.minus(DEFAULT_ANALYTICS_RANGE), now);
        }
        return validateRequestedRange(from, to);
    }

    private static DateRange validateRequestedRange(Instant from, Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new InvalidRequestException("from and to must be provided as an increasing range");
        }
        Instant now = Instant.now();
        if (to.isAfter(now)) {
            throw new InvalidRequestException("to must not be in the future");
        }
        Duration requestedRange;
        try {
            requestedRange = Duration.between(from, to);
        } catch (ArithmeticException exception) {
            throw new InvalidRequestException("Usage date ranges cannot exceed 90 days");
        }
        if (requestedRange.compareTo(MAXIMUM_ANALYTICS_RANGE) > 0) {
            throw new InvalidRequestException("Usage date ranges cannot exceed 90 days");
        }
        return new DateRange(from, to);
    }

    private record DateRange(Instant from, Instant to) {
    }

    private ApiUser findCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof ApiUserPrincipal principal)
                || principal.getUserId() == null
                || authentication.getName() == null) {
            throw new ResourceNotFoundException("User not found");
        }
        ApiUser user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!user.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new ResourceNotFoundException("User not found");
        }
        return user;
    }

    private static ApiKeyCreatedResponse toCreatedResponse(ApiKey apiKey, String presentedKey) {
        return new ApiKeyCreatedResponse(
                apiKey.getApiKeyId(),
                apiKey.getKeyId(),
                apiKey.getName(),
                presentedKey,
                apiKey.getCreatedAt(),
                apiKey.getExpiresAt());
    }

    private static ApiKeyResponse toResponse(ApiKey apiKey) {
        return new ApiKeyResponse(
                apiKey.getApiKeyId(),
                apiKey.getKeyId(),
                apiKey.getName(),
                apiKey.getCreatedAt(),
                apiKey.getExpiresAt(),
                apiKey.getRevokedAt());
    }

    private static ApiKeyUsageResponse toUsageResponse(ApiKeyUsage usage) {
        return new ApiKeyUsageResponse(
                usage.getUsageId(),
                usage.getApiKey().getApiKeyId(),
                usage.getHttpMethod(),
                usage.getPath(),
                usage.getStatusCode(),
                usage.getDurationMs(),
                usage.getCreatedAt());
    }
}
