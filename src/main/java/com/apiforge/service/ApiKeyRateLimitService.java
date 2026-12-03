package com.apiforge.service;

import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.dto.ApiKeyRateLimitUpdateRequest;
import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.repository.ApiSubscriptionRepository;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.security.ApiUserPrincipal;
import jakarta.persistence.LockTimeoutException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class ApiKeyRateLimitService {

    private final ApiKeyRateLimitPolicyRepository policyRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiSubscriptionRepository subscriptionRepository;
    private final ApiUserRepository userRepository;
    private final AuditLogService auditLogService;
    private final ApiKeyRateLimitCounterStore counterStore;

    public ApiKeyRateLimitService(
            ApiKeyRateLimitPolicyRepository policyRepository,
            ApiKeyRepository apiKeyRepository,
            ApiSubscriptionRepository subscriptionRepository,
            ApiUserRepository userRepository,
            AuditLogService auditLogService,
            ApiKeyRateLimitCounterStore counterStore) {
        this.policyRepository = policyRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.counterStore = counterStore;
    }

    @Transactional
    public RateLimitDecision consume(Long apiKeyId) {
        return consumePerKey(apiKeyId);
    }

    @Transactional
    public RateLimitDecision consumeForApi(Long apiKeyId, Long developerId, Long apiId) {
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(apiKeyId);
        ApiSubscription subscription = subscriptionRepository
                .findWithPlanByDeveloper_UserIdAndApi_ApiIdAndStatus(
                        developerId, apiId, ApiSubscriptionStatus.APPROVED)
                .orElse(null);
        if (subscription == null) {
            return consumePerKey(policy, apiKeyId);
        }

        ApiPlan plan = subscription.getPlan();
        if (plan == null || plan.getDailyRequestLimit() <= 0) {
            throw new ApiKeyRateLimitStorageException(
                    "An approved API subscription has no valid assigned plan");
        }

        ApiKeyRateLimitCounterStore.CombinedCounterSnapshot counter =
                counterStore.consumeWithSubscriptionQuota(
                apiKeyId,
                policy.getPolicyVersion(),
                policy.getRequestLimit(),
                policy.getWindowSeconds(),
                policy.isEnabled(),
                subscription.getSubscriptionId(),
                plan.getDailyRequestLimit());
        ApiKeyRateLimitResponse perKeyQuota = policy.isEnabled()
                ? toResponse(policy, new ApiKeyRateLimitCounterStore.CounterSnapshot(
                        counter.perKeyAllowed(),
                        counter.requestsUsed(),
                        counter.windowStart(),
                        counter.windowEnd(),
                        counter.resetAfterSeconds()))
                : null;
        long dailyRemaining = Math.max(
                0, plan.getDailyRequestLimit() - counter.dailyRequestsUsed());
        SubscriptionQuota subscriptionQuota = new SubscriptionQuota(
                plan.getDailyRequestLimit(),
                counter.dailyRequestsUsed(),
                dailyRemaining,
                counter.dailyWindowStart(),
                counter.dailyWindowEnd(),
                counter.dailyResetAfterSeconds());
        return new RateLimitDecision(
                policy.isEnabled(),
                counter.allowed(),
                perKeyQuota,
                subscriptionQuota,
                policy.isEnabled() && !counter.perKeyAllowed(),
                !counter.dailyAllowed());
    }

    private RateLimitDecision consumePerKey(Long apiKeyId) {
        ApiKeyRateLimitPolicy policy = findPolicyForUpdate(apiKeyId);
        return consumePerKey(policy, apiKeyId);
    }

    private RateLimitDecision consumePerKey(ApiKeyRateLimitPolicy policy, Long apiKeyId) {
        if (!policy.isEnabled()) {
            return new RateLimitDecision(false, true, null, null, false, false);
        }

        ApiKeyRateLimitCounterStore.CounterSnapshot counter = counterStore.consume(
                apiKeyId,
                policy.getPolicyVersion(),
                policy.getRequestLimit(),
                policy.getWindowSeconds());
        return new RateLimitDecision(
                true,
                counter.allowed(),
                toResponse(policy, counter),
                null,
                !counter.allowed(),
                false);
    }

    @Transactional(readOnly = true)
    public ApiKeyRateLimitResponse getQuotaForCurrentDeveloper(Long apiKeyId) {
        Long developerId = findCurrentDeveloperId();
        ApiKey key = findKeyForOwner(apiKeyId, developerId);
        ApiKeyRateLimitPolicy policy = findPolicy(key.getApiKeyId());
        return currentResponse(policy);
    }

    @Transactional(readOnly = true)
    public ApiKeyRateLimitResponse getPolicyForUser(Long userId, Long apiKeyId) {
        ApiKey key = findKeyForOwner(apiKeyId, userId);
        ApiKeyRateLimitPolicy policy = findPolicy(key.getApiKeyId());
        return currentResponse(policy);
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
        return currentResponse(policy);
    }

    private ApiKeyRateLimitPolicy findPolicy(Long apiKeyId) {
        return policyRepository.findByApiKeyId(apiKeyId)
                .orElseThrow(() -> new ApiKeyRateLimitStorageException(
                        "A rate-limit policy is unavailable"));
    }

    private ApiKeyRateLimitPolicy findPolicyForUpdate(Long apiKeyId) {
        try {
            return policyRepository.findByApiKeyIdForUpdate(apiKeyId)
                    .orElseThrow(() -> new ApiKeyRateLimitStorageException(
                            "A rate-limit policy is unavailable"));
        } catch (CannotAcquireLockException | LockTimeoutException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "A rate-limit policy lock timed out", exception);
        }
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

    private ApiKeyRateLimitResponse currentResponse(ApiKeyRateLimitPolicy policy) {
        if (!policy.isEnabled()) {
            return toResponse(policy, null);
        }
        ApiKeyRateLimitCounterStore.CounterSnapshot counter = counterStore.current(
                policy.getApiKey().getApiKeyId(),
                policy.getPolicyVersion(),
                policy.getRequestLimit(),
                policy.getWindowSeconds());
        return toResponse(policy, counter);
    }

    private ApiKeyRateLimitResponse toResponse(
            ApiKeyRateLimitPolicy policy,
            ApiKeyRateLimitCounterStore.CounterSnapshot counter) {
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

        long remaining = Math.max(0, policy.getRequestLimit() - counter.requestsUsed());
        return new ApiKeyRateLimitResponse(
                policy.getApiKey().getApiKeyId(),
                true,
                policy.getRequestLimit(),
                policy.getWindowSeconds(),
                counter.requestsUsed(),
                remaining,
                counter.windowStart(),
                counter.windowEnd(),
                counter.resetAfterSeconds(),
                policy.getUpdatedAt());
    }

    public record RateLimitDecision(
            boolean enabled,
            boolean allowed,
            ApiKeyRateLimitResponse quota,
            SubscriptionQuota subscriptionQuota,
            boolean perKeyLimitExceeded,
            boolean subscriptionLimitExceeded) {
    }

    public record SubscriptionQuota(
            long requestLimit,
            long requestsUsed,
            long remainingRequests,
            Instant windowStart,
            Instant windowEnd,
            long resetAfterSeconds) {
    }
}
