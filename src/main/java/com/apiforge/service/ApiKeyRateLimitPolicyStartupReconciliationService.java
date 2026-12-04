package com.apiforge.service;

import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiKeyRateLimitPolicyStartupReconciliationService {

    private final ApiKeyRateLimitPolicyRepository policyRepository;
    private final ApiKeyRateLimitPolicyPublicationEventRepository eventRepository;

    public ApiKeyRateLimitPolicyStartupReconciliationService(
            ApiKeyRateLimitPolicyRepository policyRepository,
            ApiKeyRateLimitPolicyPublicationEventRepository eventRepository) {
        this.policyRepository = policyRepository;
        this.eventRepository = eventRepository;
    }

    @Transactional
    public void prepare() {
        policyRepository.insertMissingPolicies(
                ApiKeyRateLimitPolicy.DEFAULT_REQUEST_LIMIT,
                ApiKeyRateLimitPolicy.DEFAULT_WINDOW_SECONDS);
        eventRepository.enqueueMissingPolicySnapshots();
        eventRepository.enqueueMissingSubscriptionQuotaSnapshots();
        eventRepository.republishCurrentApiKeySnapshots();
        eventRepository.republishCurrentSubscriptionQuotaSnapshots();
    }
}
