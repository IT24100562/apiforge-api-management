package com.apiforge.service;

import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiPlanCode;
import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.repository.ApiPlanRepository;
import com.apiforge.repository.ApiSubscriptionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ApiSubscriptionPlanBackfillService {

    private static final int BATCH_SIZE = 100;

    private final ApiSubscriptionRepository subscriptionRepository;
    private final ApiPlanRepository planRepository;
    private final AuditLogService auditLogService;

    public ApiSubscriptionPlanBackfillService(
            ApiSubscriptionRepository subscriptionRepository,
            ApiPlanRepository planRepository,
            AuditLogService auditLogService) {
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public int backfillNextBatch() {
        List<ApiSubscription> subscriptions =
                subscriptionRepository.findApprovedWithoutPlanForUpdate(
                        ApiSubscriptionStatus.APPROVED,
                        PageRequest.of(0, BATCH_SIZE));
        if (subscriptions.isEmpty()) {
            return 0;
        }

        ApiPlan freePlan = planRepository.findByCodeForUpdate(ApiPlanCode.FREE)
                .filter(ApiPlan::isActive)
                .orElseThrow(() -> new IllegalStateException(
                        "Subscription plan backfill requires an active FREE API plan"));

        for (ApiSubscription subscription : subscriptions) {
            if (subscription.getStatus() == ApiSubscriptionStatus.APPROVED
                    && subscription.getPlan() == null) {
                subscription.assignPlan(freePlan);
                auditLogService.recordAsSystem(
                        "BACKFILL_PLAN",
                        "API_SUBSCRIPTION_PLAN",
                        subscription.getSubscriptionId() + ":null->" + freePlan.getId());
            }
        }
        return subscriptions.size();
    }
}
