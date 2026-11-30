package com.apiforge.service;

import com.apiforge.entity.ApiKeyRateLimitPolicy;
import com.apiforge.repository.ApiKeyRateLimitPolicyRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class ApiKeyRateLimitPolicyInitializer implements ApplicationRunner {

    private final ApiKeyRateLimitPolicyRepository policyRepository;

    public ApiKeyRateLimitPolicyInitializer(ApiKeyRateLimitPolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        policyRepository.insertMissingPolicies(
                ApiKeyRateLimitPolicy.DEFAULT_REQUEST_LIMIT,
                ApiKeyRateLimitPolicy.DEFAULT_WINDOW_SECONDS);
    }
}
