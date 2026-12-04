package com.apiforge.controller;

import com.apiforge.dto.ApiKeyCreateRequest;
import com.apiforge.dto.ApiKeyCreatedResponse;
import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.dto.ApiKeyUsageResponse;
import com.apiforge.dto.ApiKeyUsageSummaryResponse;
import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.service.ApiKeyCreationService;
import com.apiforge.service.ApiKeyService;
import com.apiforge.service.ApiKeyRateLimitService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final ApiKeyCreationService apiKeyCreationService;
    private final ApiKeyRateLimitService rateLimitService;

    public ApiKeyController(
            ApiKeyService apiKeyService,
            ApiKeyCreationService apiKeyCreationService,
            ApiKeyRateLimitService rateLimitService) {
        this.apiKeyService = apiKeyService;
        this.apiKeyCreationService = apiKeyCreationService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping
    public ResponseEntity<ApiKeyCreatedResponse> create(
            @Valid @RequestBody ApiKeyCreateRequest request) {
        return ResponseEntity.status(201)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(apiKeyCreationService.createForCurrentUser(request));
    }

    @GetMapping
    public List<ApiKeyResponse> listMine() {
        return apiKeyService.listForCurrentUser();
    }

    @DeleteMapping("/{apiKeyId}")
    public ResponseEntity<Void> revokeMine(@PathVariable Long apiKeyId) {
        apiKeyService.revokeForCurrentUser(apiKeyId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{apiKeyId}/usage")
    public Page<ApiKeyUsageResponse> getUsage(
            @PathVariable Long apiKeyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return apiKeyService.findUsageForCurrentUser(apiKeyId, page, size, sort, from, to);
    }

    @GetMapping("/{apiKeyId}/usage/summary")
    public ApiKeyUsageSummaryResponse getUsageSummary(
            @PathVariable Long apiKeyId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return apiKeyService.summarizeUsageForCurrentUser(apiKeyId, from, to);
    }

    @GetMapping("/{apiKeyId}/quota")
    @Operation(
            summary = "Read an API key's current quota",
            description = "Returns the authenticated Developer's current policy and fixed-window quota.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current quota"),
            @ApiResponse(responseCode = "403", description = "A Developer JWT is required"),
            @ApiResponse(responseCode = "404", description = "API key not found for the current user"),
            @ApiResponse(responseCode = "503", description = "Rate-limit storage is unavailable")
    })
    public ApiKeyRateLimitResponse getQuota(@PathVariable Long apiKeyId) {
        return rateLimitService.getQuotaForCurrentDeveloper(apiKeyId);
    }
}
