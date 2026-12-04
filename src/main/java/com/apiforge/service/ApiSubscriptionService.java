package com.apiforge.service;

import com.apiforge.dto.ApiPlanSummaryResponse;
import com.apiforge.dto.ApiSubscriptionPageResponse;
import com.apiforge.dto.ApiSubscriptionPlanAssignmentRequest;
import com.apiforge.dto.ApiSubscriptionReviewRequest;
import com.apiforge.dto.ApiSubscriptionResponse;
import com.apiforge.entity.Api;
import com.apiforge.entity.ApiLifecycleStatus;
import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiPlanCode;
import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiPlanRepository;
import com.apiforge.repository.ApiRepository;
import com.apiforge.repository.ApiSubscriptionRepository;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.security.ApiUserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class ApiSubscriptionService {

    private static final String DEVELOPER_ROLE = "ROLE_DEVELOPER";
    private static final String ADMIN_ROLE = "ROLE_ADMIN";
    private static final String SUBSCRIPTION_ENTITY = "API_SUBSCRIPTION";

    private final ApiSubscriptionRepository subscriptionRepository;
    private final ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository;
    private final ApiRepository apiRepository;
    private final ApiPlanRepository planRepository;
    private final ApiUserRepository userRepository;
    private final AuditLogService auditLogService;

    public ApiSubscriptionService(
            ApiSubscriptionRepository subscriptionRepository,
            ApiKeyRateLimitPolicyPublicationEventRepository publicationEventRepository,
            ApiRepository apiRepository,
            ApiPlanRepository planRepository,
            ApiUserRepository userRepository,
            AuditLogService auditLogService) {
        this.subscriptionRepository = subscriptionRepository;
        this.publicationEventRepository = publicationEventRepository;
        this.apiRepository = apiRepository;
        this.planRepository = planRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    public ApiSubscriptionResponse requestSubscription(Long apiId) {
        ApiUser developer = findCurrentUserWithRole(DEVELOPER_ROLE);
        Api api = apiRepository.findByIdForUpdate(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found: " + apiId));
        if (api.getLifecycleStatus() == ApiLifecycleStatus.RETIRED) {
            throw new ConflictException("Cannot subscribe to a retired API");
        }
        if (subscriptionRepository.existsByDeveloper_UserIdAndApi_ApiId(
                developer.getUserId(), apiId)) {
            throw new ConflictException("A subscription already exists for this API");
        }

        ApiSubscription saved = subscriptionRepository.save(
                new ApiSubscription(developer, api));
        auditLogService.record("REQUEST_SUBSCRIPTION", SUBSCRIPTION_ENTITY, saved.getSubscriptionId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ApiSubscriptionPageResponse findAll(
            ApiSubscriptionStatus status, Pageable pageable) {
        Long developerId = hasRole(ADMIN_ROLE)
                ? null
                : findCurrentUserWithRole(DEVELOPER_ROLE).getUserId();
        Page<ApiSubscriptionResponse> result = subscriptionRepository
                .searchSubscriptions(developerId, status, pageable)
                .map(ApiSubscriptionService::toResponse);
        return new ApiSubscriptionPageResponse(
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
    public ApiSubscriptionResponse findById(Long subscriptionId) {
        ApiSubscription subscription = subscriptionRepository
                .findWithRelationshipsBySubscriptionId(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));
        if (!hasRole(ADMIN_ROLE)) {
            ApiUser developer = findCurrentUserWithRole(DEVELOPER_ROLE);
            if (!developer.getUserId().equals(subscription.getDeveloper().getUserId())) {
                throw new ResourceNotFoundException("Subscription not found");
            }
        }
        return toResponse(subscription);
    }

    public void cancel(Long subscriptionId) {
        ApiUser developer = findCurrentUserWithRole(DEVELOPER_ROLE);
        ApiSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));
        if (!developer.getUserId().equals(subscription.getDeveloper().getUserId())) {
            throw new ResourceNotFoundException("Subscription not found");
        }
        if (subscription.getStatus() != ApiSubscriptionStatus.PENDING) {
            throw new ConflictException("Only pending subscriptions can be cancelled");
        }

        subscription.cancel();
        auditLogService.record("CANCEL_SUBSCRIPTION", SUBSCRIPTION_ENTITY, subscriptionId);
    }

    public ApiSubscriptionResponse review(
            Long subscriptionId, ApiSubscriptionReviewRequest request) {
        ApiUser reviewer = findCurrentUserWithRole(ADMIN_ROLE);
        ApiSubscriptionReviewRequest.Decision decision = request.status();
        ApiPlan freePlan = decision == ApiSubscriptionReviewRequest.Decision.APPROVED
                ? findActiveFreePlanForUpdate()
                : null;
        ApiSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));
        if (subscription.getStatus() != ApiSubscriptionStatus.PENDING) {
            throw new ConflictException("Only pending subscriptions can be reviewed");
        }

        String rejectionReason = normalizeRejectionReason(request);
        ApiSubscriptionStatus newStatus =
                ApiSubscriptionStatus.valueOf(request.status().name());
        if (freePlan != null) {
            subscription.assignPlan(freePlan);
        }
        subscription.review(newStatus, reviewer, LocalDateTime.now(), rejectionReason);
        if (freePlan != null) {
            publishQuotaSnapshot(subscription, freePlan);
            auditLogService.record(
                    "ASSIGN_PLAN",
                    "API_SUBSCRIPTION_PLAN",
                    subscriptionId + ":null->" + freePlan.getId());
        }
        auditLogService.record(
                newStatus == ApiSubscriptionStatus.APPROVED
                        ? "APPROVE_SUBSCRIPTION"
                        : "REJECT_SUBSCRIPTION",
                SUBSCRIPTION_ENTITY,
                subscriptionId);
        return toResponse(subscription);
    }

    public ApiSubscriptionResponse assignPlan(
            Long subscriptionId, ApiSubscriptionPlanAssignmentRequest request) {
        findCurrentUserWithRole(ADMIN_ROLE);
        ApiPlan plan = planRepository.findByIdForUpdate(request.planId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "API plan not found: " + request.planId()));
        if (!plan.isActive()) {
            throw new ConflictException("Inactive API plans cannot be assigned");
        }
        ApiSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));
        if (subscription.getStatus() != ApiSubscriptionStatus.APPROVED) {
            throw new ConflictException("Only approved subscriptions can be assigned a plan");
        }

        ApiPlan previousPlan = subscription.getPlan();
        if (previousPlan != null && previousPlan.getId().equals(plan.getId())) {
            return toResponse(subscription);
        }

        subscription.assignPlan(plan);
        publishQuotaSnapshot(subscription, plan);
        String previousPlanId = previousPlan == null ? "null" : previousPlan.getId().toString();
        auditLogService.record(
                previousPlan == null ? "ASSIGN_PLAN" : "CHANGE_PLAN",
                "API_SUBSCRIPTION_PLAN",
                subscriptionId + ":" + previousPlanId + "->" + plan.getId());
        return toResponse(subscription);
    }

    private void publishQuotaSnapshot(ApiSubscription subscription, ApiPlan plan) {
        long policyVersion = subscription.advanceQuotaPolicyVersion();
        publicationEventRepository.save(new ApiKeyRateLimitPolicyPublicationEvent(
                subscription.getSubscriptionId(),
                subscription.getDeveloper().getUserId(),
                subscription.getApi().getApiId(),
                policyVersion,
                plan.getDailyRequestLimit()));
    }

    private ApiPlan findActiveFreePlanForUpdate() {
        ApiPlan freePlan = planRepository.findByCodeForUpdate(ApiPlanCode.FREE)
                .orElseThrow(() -> new ConflictException(
                        "An active FREE API plan is required to approve subscriptions"));
        if (!freePlan.isActive()) {
            throw new ConflictException(
                    "An active FREE API plan is required to approve subscriptions");
        }
        return freePlan;
    }

    private static String normalizeRejectionReason(ApiSubscriptionReviewRequest request) {
        String reason = request.rejectionReason();
        if (request.status() == ApiSubscriptionReviewRequest.Decision.REJECTED) {
            if (reason == null || reason.isBlank()) {
                throw new InvalidRequestException(
                        "rejectionReason is required when rejecting a subscription");
            }
            return reason.trim();
        }
        if (reason != null && !reason.isBlank()) {
            throw new InvalidRequestException(
                    "rejectionReason may only be provided when rejecting a subscription");
        }
        return null;
    }

    private ApiUser findCurrentUserWithRole(String requiredRole) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof ApiUserPrincipal principal)
                || principal.getUserId() == null
                || authentication.getName() == null
                || authentication.getAuthorities().stream()
                        .noneMatch(authority -> requiredRole.equals(authority.getAuthority()))) {
            throw new AccessDeniedException("The required role is not available");
        }

        ApiUser user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!user.isEnabled()
                || !user.getEmail().equalsIgnoreCase(authentication.getName())
                || user.getRoles().stream()
                        .noneMatch(role -> requiredRole.substring("ROLE_".length())
                                .equals(role.getName()))) {
            throw new AccessDeniedException("The required role is not available");
        }
        return user;
    }

    private boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private static ApiSubscriptionResponse toResponse(ApiSubscription subscription) {
        return new ApiSubscriptionResponse(
                subscription.getSubscriptionId(),
                subscription.getDeveloper().getUserId(),
                subscription.getApi().getApiId(),
                subscription.getApi().getName(),
                subscription.getStatus(),
                subscription.getCreatedAt(),
                subscription.getReviewedAt(),
                subscription.getReviewedBy() == null
                        ? null
                        : subscription.getReviewedBy().getUserId(),
                subscription.getRejectionReason(),
                toPlanSummary(subscription.getPlan()));
    }

    private static ApiPlanSummaryResponse toPlanSummary(ApiPlan plan) {
        return plan == null
                ? null
                : new ApiPlanSummaryResponse(
                        plan.getId(),
                        plan.getCode(),
                        plan.getName(),
                        plan.getDailyRequestLimit(),
                        plan.isActive());
    }
}
