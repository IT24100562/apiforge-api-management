package com.apiforge.controller;

import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.dto.ApiKeyUsageResponse;
import com.apiforge.dto.ApiKeyUsageSummaryResponse;
import com.apiforge.service.ApiKeyService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/users/{userId}/api-keys")
public class UserApiKeyController {

    private final ApiKeyService apiKeyService;

    public UserApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @GetMapping
    public List<ApiKeyResponse> listForUser(@PathVariable Long userId) {
        return apiKeyService.listForUser(userId);
    }

    @DeleteMapping("/{apiKeyId}")
    public ResponseEntity<Void> revokeForUser(
            @PathVariable Long userId, @PathVariable Long apiKeyId) {
        apiKeyService.revokeForUser(userId, apiKeyId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{apiKeyId}/usage")
    public Page<ApiKeyUsageResponse> getUsageForUser(
            @PathVariable Long userId,
            @PathVariable Long apiKeyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return apiKeyService.findUsageForUser(
                userId, apiKeyId, page, size, sort, from, to);
    }

    @GetMapping("/{apiKeyId}/usage/summary")
    public ApiKeyUsageSummaryResponse getUsageSummaryForUser(
            @PathVariable Long userId,
            @PathVariable Long apiKeyId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return apiKeyService.summarizeUsageForUser(userId, apiKeyId, from, to);
    }
}
