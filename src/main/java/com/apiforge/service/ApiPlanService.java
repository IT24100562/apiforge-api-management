package com.apiforge.service;

import com.apiforge.dto.ApiPlanActivationRequest;
import com.apiforge.dto.ApiPlanCreateRequest;
import com.apiforge.dto.ApiPlanResponse;
import com.apiforge.dto.ApiPlanUpdateRequest;
import com.apiforge.entity.ApiPlan;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ApiPlanService {

    private static final String PLAN_ENTITY = "API_PLAN";

    private final ApiPlanRepository planRepository;
    private final AuditLogService auditLogService;

    public ApiPlanService(
            ApiPlanRepository planRepository,
            AuditLogService auditLogService) {
        this.planRepository = planRepository;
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
        plan.updateDetails(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.dailyRequestLimit());
        ApiPlan updated = planRepository.saveAndFlush(plan);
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
