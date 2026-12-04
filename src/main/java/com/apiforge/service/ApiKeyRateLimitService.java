package com.apiforge.service;

import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.dto.ApiKeyRateLimitUpdateRequest;
import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.security.ApiUserPrincipal;
import jakarta.persistence.LockTimeoutException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
public class ApiKeyRateLimitService {

    private final ApiKeyRateLimitPolicyRepository policyRepository;
    private final ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeySubscriptionQuotaReader subscriptionQuotaReader;
    private final ApiUserRepository userRepository;
    private final AuditLogService auditLogService;
    private final ApiKeyRateLimitCounterStore counterStore;

    public ApiKeyRateLimitService(
            ApiKeyRateLimitPolicyRepository policyRepository,
            ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository,
            ApiKeyRepository apiKeyRepository,
            ApiKeySubscriptionQuotaReader subscriptionQuotaReader,
            ApiUserRepository userRepository,
            AuditLogService auditLogService,
            ApiKeyRateLimitCounterStore counterStore) {
        this.policyRepository = policyRepository;
        this.publicationEventRepository = publicationEventRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.subscriptionQuotaReader = subscriptionQuotaReader;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.counterStore = counterStore;
    }

    public RateLimitDecision consume(
            Long apiKeyId, Long developerId, Long expectedPolicyVersion) {
        requireAdmissionIdentity(apiKeyId, developerId, expectedPolicyVersion);
        ApiKeyRateLimitCounterStore.PolicyCounterSnapshot snapshot =
                counterStore.consumeWithActivePolicy(
                        apiKeyId, developerId, expectedPolicyVersion);
        if (!snapshot.enabled()) {
            return new RateLimitDecision(false, true, null, null, false, false);
        }
        ApiKeyRateLimitCounterStore.CounterSnapshot counter = snapshot.counter();
        return new RateLimitDecision(
                true,
                counter.allowed(),
                toResponse(
                        apiKeyId,
                        snapshot.requestLimit(),
                        snapshot.windowSeconds(),
                        counter),
                null,
                !counter.allowed(),
                false);
    }

    public RateLimitDecision consumeForApi(
            Long apiKeyId,
            Long developerId,
            Long apiId,
            Long expectedPolicyVersion) {
        requireAdmissionIdentity(apiKeyId, developerId, expectedPolicyVersion);
        Optional<ApiKeySubscriptionQuotaReader.SubscriptionQuotaPolicy> subscription =
                subscriptionQuotaReader.findApprovedQuota(developerId, apiId);
        if (subscription.isEmpty()) {
            return consume(apiKeyId, developerId, expectedPolicyVersion);
        }

        ApiKeySubscriptionQuotaReader.SubscriptionQuotaPolicy quotaPolicy =
                subscription.get();
        ApiKeyRateLimitCounterStore.CombinedCounterSnapshot counter =
                counterStore.consumeWithSubscriptionQuota(
                apiKeyId,
                developerId,
                expectedPolicyVersion,
                apiId,
                quotaPolicy.subscriptionId(),
                quotaPolicy.policyVersion(),
                quotaPolicy.dailyRequestLimit());
        ApiKeyRateLimitResponse perKeyQuota = counter.policyEnabled()
                ? toResponse(
                        apiKeyId,
                        counter.requestLimit(),
                        counter.windowSeconds(),
                        new ApiKeyRateLimitCounterStore.CounterSnapshot(
                        counter.perKeyAllowed(),
                        counter.requestsUsed(),
                        counter.windowStart(),
                        counter.windowEnd(),
                        counter.resetAfterSeconds()))
                : null;
        long dailyRemaining = Math.max(
                0, quotaPolicy.dailyRequestLimit() - counter.dailyRequestsUsed());
        SubscriptionQuota subscriptionQuota = new SubscriptionQuota(
                quotaPolicy.dailyRequestLimit(),
                counter.dailyRequestsUsed(),
                dailyRemaining,
                counter.dailyWindowStart(),
                counter.dailyWindowEnd(),
                counter.dailyResetAfterSeconds());
        return new RateLimitDecision(
                counter.policyEnabled(),
                counter.allowed(),
                perKeyQuota,
                subscriptionQuota,
                counter.policyEnabled() && !counter.perKeyAllowed(),
                !counter.dailyAllowed());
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
        publicationEventRepository.save(new ApiKeyRateLimitPolicyPublicationEvent(
                key.getApiKeyId(),
                key.getOwner().getUserId(),
                policy.getPolicyVersion(),
                policy.isEnabled(),
                policy.getRequestLimit(),
                policy.getWindowSeconds()));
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

    private void requireAdmissionIdentity(
            Long apiKeyId, Long developerId, Long expectedPolicyVersion) {
        if (apiKeyId == null
                || apiKeyId < 1
                || developerId == null
                || developerId < 1
                || expectedPolicyVersion == null
                || expectedPolicyVersion < 0) {
            throw new ApiKeyRateLimitStorageException(
                    "An API key rate-limit policy version is unavailable");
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

    private ApiKeyRateLimitResponse toResponse(
            Long apiKeyId,
            int requestLimit,
            int windowSeconds,
            ApiKeyRateLimitCounterStore.CounterSnapshot counter) {
        long remaining = Math.max(0, requestLimit - counter.requestsUsed());
        return new ApiKeyRateLimitResponse(
                apiKeyId,
                true,
                requestLimit,
                windowSeconds,
                counter.requestsUsed(),
                remaining,
                counter.windowStart(),
                counter.windowEnd(),
                counter.resetAfterSeconds(),
                null);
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
