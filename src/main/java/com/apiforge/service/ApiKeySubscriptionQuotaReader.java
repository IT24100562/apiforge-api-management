package com.apiforge.service;

import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.repository.ApiSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ApiKeySubscriptionQuotaReader {

    private final ApiSubscriptionRepository subscriptionRepository;

    public ApiKeySubscriptionQuotaReader(ApiSubscriptionRepository subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    @Transactional(readOnly = true)
    public Optional<SubscriptionQuotaPolicy> findApprovedQuota(
            Long developerId, Long apiId) {
        ApiSubscription subscription = subscriptionRepository
                .findWithPlanByDeveloper_UserIdAndApi_ApiIdAndStatus(
                        developerId, apiId, ApiSubscriptionStatus.APPROVED)
                .orElse(null);
        if (subscription == null) {
            return Optional.empty();
        }

        ApiPlan plan = subscription.getPlan();
        if (plan == null || plan.getDailyRequestLimit() <= 0) {
            throw new ApiKeyRateLimitStorageException(
                    "An approved API subscription has no valid assigned plan");
        }
        return Optional.of(new SubscriptionQuotaPolicy(
                subscription.getSubscriptionId(),
                subscription.getQuotaPolicyVersion(),
                plan.getDailyRequestLimit()));
    }

    public record SubscriptionQuotaPolicy(
            Long subscriptionId,
            long policyVersion,
            long dailyRequestLimit) {
    }
}
