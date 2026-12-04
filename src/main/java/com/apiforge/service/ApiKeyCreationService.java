package com.apiforge.service;

import com.apiforge.config.ApiApplicationReadiness;
import com.apiforge.dto.ApiKeyCreateRequest;
import com.apiforge.dto.ApiKeyCreatedResponse;
import org.springframework.stereotype.Service;

@Service
public class ApiKeyCreationService {

    private final ApiKeyService apiKeyService;
    private final ApiKeyRateLimitPolicyActivationStore activationStore;
    private final ApiApplicationReadiness readiness;

    public ApiKeyCreationService(
            ApiKeyService apiKeyService,
            ApiKeyRateLimitPolicyActivationStore activationStore,
            ApiApplicationReadiness readiness) {
        this.apiKeyService = apiKeyService;
        this.activationStore = activationStore;
        this.readiness = readiness;
    }

    public ApiKeyCreatedResponse createForCurrentUser(ApiKeyCreateRequest request) {
        if (!readiness.isReady()) {
            throw new ApiKeyRateLimitStorageException(
                    "Rate-limit enforcement is temporarily unavailable");
        }

        ApiKeyService.PreparedApiKey prepared =
                apiKeyService.prepareCreateForCurrentUser(request);
        try {
            if (!activationStore.activate(prepared.initialPolicyEvent())) {
                throw new ApiKeyRateLimitStorageException(
                        "Rate-limit enforcement is temporarily unavailable");
            }
        } catch (ApiKeyRateLimitPolicyActivationException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Rate-limit enforcement is temporarily unavailable", exception);
        }
        return prepared.response();
    }
}
