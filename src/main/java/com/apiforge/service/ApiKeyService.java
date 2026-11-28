package com.apiforge.service;

import com.apiforge.dto.ApiKeyCreateRequest;
import com.apiforge.dto.ApiKeyCreatedResponse;
import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiUser;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.repository.ApiUserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class ApiKeyService {

    private static final String DEVELOPER_ROLE = "DEVELOPER";
    private static final Duration MAXIMUM_VALIDITY = Duration.ofDays(90);

    private final ApiKeyRepository apiKeyRepository;
    private final ApiUserRepository userRepository;
    private final ApiKeyCryptography apiKeyCryptography;
    private final AuditLogService auditLogService;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository,
            ApiUserRepository userRepository,
            ApiKeyCryptography apiKeyCryptography,
            AuditLogService auditLogService) {
        this.apiKeyRepository = apiKeyRepository;
        this.userRepository = userRepository;
        this.apiKeyCryptography = apiKeyCryptography;
        this.auditLogService = auditLogService;
    }

    public ApiKeyCreatedResponse createForCurrentUser(ApiKeyCreateRequest request) {
        ApiUser owner = findCurrentUser();
        Instant now = Instant.now();
        if (request.expiresAt() == null || !request.expiresAt().isAfter(now)) {
            throw new InvalidRequestException("expiresAt must be in the future");
        }
        if (request.expiresAt().isAfter(now.plus(MAXIMUM_VALIDITY))) {
            throw new InvalidRequestException("API keys cannot be valid for more than 90 days");
        }

        ApiKeyCryptography.GeneratedKey generatedKey = apiKeyCryptography.generate();
        ApiKey apiKey = new ApiKey();
        apiKey.setKeyId(generatedKey.keyId());
        apiKey.setSecretHash(generatedKey.secretHash());
        apiKey.setName(request.name().trim());
        apiKey.setOwner(owner);
        apiKey.setExpiresAt(request.expiresAt());

        ApiKey saved = apiKeyRepository.save(apiKey);
        auditLogService.record("CREATE", "API_KEY", saved.getApiKeyId());
        return toCreatedResponse(saved, generatedKey.presentedKey());
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> listForCurrentUser() {
        ApiUser owner = findCurrentUser();
        return apiKeyRepository.findAllByOwner_UserIdOrderByCreatedAtDesc(owner.getUserId())
                .stream()
                .map(ApiKeyService::toResponse)
                .toList();
    }

    public void revokeForCurrentUser(Long apiKeyId) {
        ApiUser owner = findCurrentUser();
        revoke(apiKeyId, owner);
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> listForUser(Long userId) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return apiKeyRepository.findAllByOwner_UserIdOrderByCreatedAtDesc(owner.getUserId())
                .stream()
                .map(ApiKeyService::toResponse)
                .toList();
    }

    public void revokeForUser(Long userId, Long apiKeyId) {
        ApiUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        revoke(apiKeyId, owner);
    }

    private void revoke(Long apiKeyId, ApiUser owner) {
        ApiKey apiKey = apiKeyRepository
                .findByApiKeyIdAndOwner_UserId(apiKeyId, owner.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("API key not found"));
        if (apiKey.getRevokedAt() == null) {
            apiKey.setRevokedAt(Instant.now());
            auditLogService.record("REVOKE", "API_KEY", apiKey.getApiKeyId());
        }
    }

    private ApiUser findCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResourceNotFoundException("User not found");
        }
        return userRepository.findByEmailIgnoreCase(
                        authentication.getName().trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static ApiKeyCreatedResponse toCreatedResponse(ApiKey apiKey, String presentedKey) {
        return new ApiKeyCreatedResponse(
                apiKey.getApiKeyId(),
                apiKey.getKeyId(),
                apiKey.getName(),
                presentedKey,
                apiKey.getCreatedAt(),
                apiKey.getExpiresAt());
    }

    private static ApiKeyResponse toResponse(ApiKey apiKey) {
        return new ApiKeyResponse(
                apiKey.getApiKeyId(),
                apiKey.getKeyId(),
                apiKey.getName(),
                apiKey.getCreatedAt(),
                apiKey.getExpiresAt(),
                apiKey.getRevokedAt());
    }
}
