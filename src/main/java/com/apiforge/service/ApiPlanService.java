package com.apiforge.service;

import com.apiforge.dto.ApiPlanActivationRequest;
import com.apiforge.dto.ApiPlanCreateRequest;
import com.apiforge.dto.ApiPlanResponse;
import com.apiforge.dto.ApiPlanUpdateRequest;
import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import com.apiforge.repository.ApiPlanRepository;
import com.apiforge.repository.ApiSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ApiPlanService {

    private static final String PLAN_ENTITY = "API_PLAN";

    private final ApiPlanRepository planRepository;
    private final ApiSubscriptionRepository subscriptionRepository;
    private final ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository;
    private final AuditLogService auditLogService;

    public ApiPlanService(
            ApiPlanRepository planRepository,
            ApiSubscriptionRepository subscriptionRepository,
            ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository,
            AuditLogService auditLogService) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.publicationEventRepository = publicationEventRepository;
        this.auditLogService = auditLogService;
    }

    public ApiPlanResponse create(ApiPlanCreateRequest request) {
        if (planRepository.existsByCode(request.code())) {
            throw new ConflictException("API plan code already exists: " + request.code());
        }

        ApiPlan plan = new ApiPlan(
                request.code(),
                request.name().trim(),
                normalizeDescription(request.description()),
                request.dailyRequestLimit());
        ApiPlan saved = planRepository.save(plan);
        auditLogService.record("CREATE_PLAN", PLAN_ENTITY, saved.getId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ApiPlanResponse> findAll() {
        return planRepository.findAllByOrderByIdAsc()
                .stream()
                .map(ApiPlanService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApiPlanResponse findById(Long planId) {
        return toResponse(findPlan(planId));
    }

    public ApiPlanResponse update(Long planId, ApiPlanUpdateRequest request) {
        ApiPlan plan = findPlanForUpdate(planId);
        boolean quotaChanged = plan.getDailyRequestLimit() != request.dailyRequestLimit();
        List<ApiSubscription> affectedSubscriptions = quotaChanged
                ? subscriptionRepository.findApprovedByPlanIdForUpdate(
                        ApiSubscriptionStatus.APPROVED, planId)
                : List.of();
        plan.updateDetails(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.dailyRequestLimit());
        ApiPlan updated = planRepository.saveAndFlush(plan);
        if (quotaChanged) {
            publicationEventRepository.saveAll(affectedSubscriptions.stream()
                    .map(subscription -> {
                        long policyVersion = subscription.advanceQuotaPolicyVersion();
                        return new ApiKeyRateLimitPolicyPublicationEvent(
                                subscription.getSubscriptionId(),
                                subscription.getDeveloper().getUserId(),
                                subscription.getApi().getApiId(),
                                policyVersion,
                                updated.getDailyRequestLimit());
                    })
                    .toList());
        }
        auditLogService.record("UPDATE_PLAN", PLAN_ENTITY, updated.getId());
        return toResponse(updated);
    }

    public ApiPlanResponse updateActivation(
            Long planId, ApiPlanActivationRequest request) {
        ApiPlan plan = findPlanForUpdate(planId);
        boolean changed = plan.setActive(request.active());
        if (changed) {
            plan = planRepository.saveAndFlush(plan);
            auditLogService.record(
                    request.active() ? "ACTIVATE_PLAN" : "DEACTIVATE_PLAN",
                    PLAN_ENTITY,
                    plan.getId());
        }
        return toResponse(plan);
    }

    private ApiPlan findPlan(Long planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("API plan not found: " + planId));
    }

    private ApiPlan findPlanForUpdate(Long planId) {
        return planRepository.findByIdForUpdate(planId)
                .orElseThrow(() -> new ResourceNotFoundException("API plan not found: " + planId));
    }

    private static String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    private static ApiPlanResponse toResponse(ApiPlan plan) {
        return new ApiPlanResponse(
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getDescription(),
                plan.getDailyRequestLimit(),
                plan.isActive(),
                plan.getCreatedAt(),
                plan.getUpdatedAt());
    }
}
