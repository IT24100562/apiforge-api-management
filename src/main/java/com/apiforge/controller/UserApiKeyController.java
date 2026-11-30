package com.apiforge.controller;

import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.dto.ApiKeyRateLimitUpdateRequest;
import com.apiforge.dto.ApiKeyUsageResponse;
import com.apiforge.dto.ApiKeyUsageSummaryResponse;
import com.apiforge.service.ApiKeyService;
import com.apiforge.service.ApiKeyRateLimitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/users/{userId}/api-keys")
public class UserApiKeyController {

    private final ApiKeyService apiKeyService;
    private final ApiKeyRateLimitService rateLimitService;

    public UserApiKeyController(
            ApiKeyService apiKeyService, ApiKeyRateLimitService rateLimitService) {
        this.apiKeyService = apiKeyService;
        this.rateLimitService = rateLimitService;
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

    @GetMapping("/{apiKeyId}/rate-limit")
    @Operation(
            summary = "Read an API key's rate-limit policy",
            description = "Returns the policy and current quota for the key owned by the specified user.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Policy and current quota"),
            @ApiResponse(responseCode = "403", description = "Admin access is required"),
            @ApiResponse(responseCode = "404", description = "API key not found for the specified user"),
            @ApiResponse(responseCode = "503", description = "Rate-limit storage is unavailable")
    })
    public ApiKeyRateLimitResponse getRateLimitPolicy(
            @PathVariable Long userId, @PathVariable Long apiKeyId) {
        return rateLimitService.getPolicyForUser(userId, apiKeyId);
    }

    @PutMapping("/{apiKeyId}/rate-limit")
    @Operation(
            summary = "Update an API key's rate-limit policy",
            description = "Admin-only. Changing the policy resets usage in the current UTC-aligned fixed window.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated policy and current quota"),
            @ApiResponse(responseCode = "400", description = "Invalid policy bounds or missing fields"),
            @ApiResponse(responseCode = "403", description = "Admin access is required"),
            @ApiResponse(responseCode = "404", description = "API key not found for the specified user"),
            @ApiResponse(responseCode = "503", description = "Rate-limit storage is unavailable")
    })
    public ApiKeyRateLimitResponse updateRateLimitPolicy(
            @PathVariable Long userId,
            @PathVariable Long apiKeyId,
            @Valid @RequestBody ApiKeyRateLimitUpdateRequest request) {
        return rateLimitService.updatePolicyForUser(userId, apiKeyId, request);
    }
}
