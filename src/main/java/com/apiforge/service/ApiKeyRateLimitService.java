package com.apiforge.service;

import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.dto.ApiKeyRateLimitUpdateRequest;
import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.security.ApiUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class ApiKeyRateLimitService {

    private final ApiKeyRateLimitPolicyRepository policyRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiUserRepository userRepository;
    private final AuditLogService auditLogService;

    public ApiKeyRateLimitService(
            ApiKeyRateLimitPolicyRepository policyRepository,
            ApiKeyRepository apiKeyRepository,
            ApiUserRepository userRepository,
            AuditLogService auditLogService) {
        this.policyRepository = policyRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public RateLimitDecision consume(Long apiKeyId) {
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(apiKeyId);
        if (!policy.isEnabled()) {
            return new RateLimitDecision(false, true, null);
        }

        Instant now = Instant.now();
        resetIfWindowExpired(policy, now);
        if (policy.getRequestsUsed() >= policy.getRequestLimit()) {
            ApiKeyRateLimitResponse quota = toResponse(policy, now);
            return new RateLimitDecision(true, false, quota);
        }

        policy.incrementRequestsUsed(now);
        return new RateLimitDecision(true, true, toResponse(policy, now));
    }

    @Transactional
    public ApiKeyRateLimitResponse getQuotaForCurrentDeveloper(Long apiKeyId) {
        Long developerId = findCurrentDeveloperId();
        ApiKey key = findKeyForOwner(apiKeyId, developerId);
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(key.getApiKeyId());
        return currentResponse(policy, Instant.now());
    }

    @Transactional
    public ApiKeyRateLimitResponse getPolicyForUser(Long userId, Long apiKeyId) {
        ApiKey key = findKeyForOwner(apiKeyId, userId);
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(key.getApiKeyId());
        return currentResponse(policy, Instant.now());
    }

    @Transactional
    public ApiKeyRateLimitResponse updatePolicyForUser(
            Long userId, Long apiKeyId, ApiKeyRateLimitUpdateRequest request) {
        ApiKey key = findKeyForOwner(apiKeyId, userId);
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(key.getApiKeyId());
        policy.updatePolicy(
                request.enabled(),
                request.requestLimit(),
                request.windowSeconds(),
                Instant.now());
        auditLogService.record("UPDATE_RATE_LIMIT", "API_KEY_RATE_LIMIT", apiKeyId);
        return toResponse(policy, Instant.now());
    }

    private ApiKeyRateLimitPolicy findPolicyForUpdate(Long apiKeyId) {
        return policyRepository.findByApiKeyIdForUpdate(apiKeyId)
                .orElseThrow(() -> new ApiKeyRateLimitStorageException(
                        "A rate-limit policy is unavailable"));
    }

    private ApiKey findKeyForOwner(Long apiKeyId, Long ownerId) {
        ApiKey key = apiKeyRepository.findById(apiKeyId)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found"));
        if (!ownerId.equals(key.getOwner().getUserId())) {
            throw new ResourceNotFoundException("API key not found");
        }
        return key;
    }

    private Long findCurrentDeveloperId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof ApiUserPrincipal principal)
                || principal.getUserId() == null
                || authentication.getName() == null
                || authentication.getAuthorities().stream()
                        .noneMatch(authority -> "ROLE_DEVELOPER".equals(authority.getAuthority()))) {
            throw new ResourceNotFoundException("API key not found");
        }
        ApiUser user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("API key not found"));
        if (!user.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new ResourceNotFoundException("API key not found");
        }
        return principal.getUserId();
    }

    private ApiKeyRateLimitResponse currentResponse(
            ApiKeyRateLimitPolicy policy, Instant now) {
        if (policy.isEnabled()) {
            resetIfWindowExpired(policy, now);
        }
        return toResponse(policy, now);
    }

    private void resetIfWindowExpired(ApiKeyRateLimitPolicy policy, Instant now) {
        Instant currentWindowStart = windowStart(now, policy.getWindowSeconds());
        if (!currentWindowStart.equals(policy.getWindowStart())) {
            policy.resetWindow(now);
        }
    }

    private ApiKeyRateLimitResponse toResponse(
            ApiKeyRateLimitPolicy policy, Instant now) {
        if (!policy.isEnabled()) {
            return new ApiKeyRateLimitResponse(
                    policy.getApiKey().getApiKeyId(),
                    false,
                    policy.getRequestLimit(),
                    policy.getWindowSeconds(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    policy.getUpdatedAt());
        }

        Instant windowEnd = policy.getWindowStart().plusSeconds(policy.getWindowSeconds());
        long resetAfterSeconds = ceilPositiveSeconds(Duration.between(now, windowEnd));
        long remaining = Math.max(0, policy.getRequestLimit() - policy.getRequestsUsed());
        return new ApiKeyRateLimitResponse(
                policy.getApiKey().getApiKeyId(),
                true,
                policy.getRequestLimit(),
                policy.getWindowSeconds(),
                policy.getRequestsUsed(),
                remaining,
                policy.getWindowStart(),
                windowEnd,
                resetAfterSeconds,
                policy.getUpdatedAt());
    }

    private static Instant windowStart(Instant now, int windowSeconds) {
        long startEpochSecond =
                Math.floorDiv(now.getEpochSecond(), windowSeconds) * windowSeconds;
        return Instant.ofEpochSecond(startEpochSecond);
    }

    private static long ceilPositiveSeconds(Duration duration) {
        if (duration.isNegative() || duration.isZero()) {
            return 1;
        }
        long seconds = duration.getSeconds();
        return Math.max(1, duration.getNano() == 0 ? seconds : seconds + 1);
    }

    public record RateLimitDecision(
            boolean enabled,
            boolean allowed,
            ApiKeyRateLimitResponse quota) {
    }
}
