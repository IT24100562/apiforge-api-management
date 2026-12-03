package com.apiforge.controller;

import com.apiforge.dto.ApiCreateRequest;
import com.apiforge.dto.ApiLifecycleUpdateRequest;
import com.apiforge.dto.ApiPageResponse;
import com.apiforge.dto.ApiResponse;
import com.apiforge.dto.ApiUpdateRequest;
import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.service.ApiService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/apis")
public class ApiController {

    private static final Set<String> SUPPORTED_HTTP_METHODS = Set.of(
            "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD");
    private static final Set<String> SUPPORTED_STATUSES = Set.of("ACTIVE");
    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "id", "apiId", "name", "description", "baseUrl", "endpoint",
            "httpMethod", "status", "createdAt", "updatedAt");
    private static final String ID_FIELD = "apiId";

    private final ApiService apiService;

    public ApiController(ApiService apiService) {
        this.apiService = apiService;
    }

    @GetMapping
    @Operation(
            summary = "List API catalog entries",
            description = "JWT users retain catalog access. API keys receive only catalog entries for "
                    + "which their owner has an APPROVED subscription. API-key requests use only the "
                    + "per-key fixed-window rate limit; the subscription daily quota applies to detail reads.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Catalog page. Per-key rate-limit headers are present when that policy is enabled.",
                    headers = {
                            @Header(name = "RateLimit-Limit", description = "Configured requests per fixed window"),
                            @Header(name = "RateLimit-Remaining", description = "Admitted requests remaining in this window"),
                            @Header(name = "RateLimit-Reset", description = "Seconds until the fixed window resets")
                    }),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "429",
                    description = "API-key per-key request limit exceeded",
                    headers = {
                            @Header(name = "Retry-After", description = "Seconds until requests can be admitted again"),
                            @Header(name = "RateLimit-Limit", description = "Configured requests per fixed window"),
                            @Header(name = "RateLimit-Remaining", description = "Zero while the limit is exceeded"),
                            @Header(name = "RateLimit-Reset", description = "Seconds until the fixed window resets")
                    },
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "503",
                    description = "Rate-limit storage is unavailable; the request is not allowed through",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "apiKeyAuth")
    })
    public ApiPageResponse findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) String status) {
        if (page < 0) {
            throw new InvalidRequestException("page must be non-negative");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size must be between 1 and 100");
        }

        String normalizedHttpMethod = normalizeHttpMethod(httpMethod);
        String normalizedStatus = normalizeStatus(status);
        Page<ApiResponse> result = apiService.findAll(
                PageRequest.of(page, size, parseSort(sort)),
                normalizeSearch(search),
                normalizedHttpMethod,
                normalizedStatus);
        return new ApiPageResponse(
                result.getContent(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getSize(),
                result.getNumber(),
                result.isFirst(),
                result.isLast(),
                result.isEmpty());
    }

    private String normalizeSearch(String search) {
        return search == null || search.isBlank() ? null : search.trim();
    }

    private String normalizeHttpMethod(String httpMethod) {
        if (httpMethod == null || httpMethod.isBlank()) {
            return null;
        }

        String normalizedMethod = httpMethod.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_HTTP_METHODS.contains(normalizedMethod)) {
            throw new InvalidRequestException("httpMethod must be a supported HTTP method");
        }
        return normalizedMethod;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }

        String normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_STATUSES.contains(normalizedStatus)) {
            throw new InvalidRequestException("status must be a supported API status");
        }
        return normalizedStatus;
    }

    @GetMapping("/{apiId}")
    @Operation(
            summary = "Read an API catalog entry",
            description = "JWT users retain catalog access. API keys require an APPROVED subscription "
                    + "for the requested API. API-key requests are subject to the per-key fixed-window limit "
                    + "when that policy is enabled and to the subscription's shared daily quota when an approved "
                    + "subscription with an assigned plan applies. The daily quota is shared across the Developer's "
                    + "keys and resets at UTC midnight. This meters APIForge catalog access, not upstream execution.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Catalog entry. RateLimit-* headers are returned only when the API key's "
                            + "per-key policy is enabled. Subscription-RateLimit-* headers are returned when an "
                            + "approved subscription with an assigned plan applies.",
                    headers = {
                            @Header(name = "RateLimit-Limit", description = "Configured requests per fixed window; returned only when the per-key policy is enabled"),
                            @Header(name = "RateLimit-Remaining", description = "Admitted requests remaining in this window; returned only when the per-key policy is enabled"),
                            @Header(name = "RateLimit-Reset", description = "Seconds until the fixed window resets; returned only when the per-key policy is enabled"),
                            @Header(name = "Subscription-RateLimit-Limit", description = "Assigned plan's daily request limit; returned when subscription quota enforcement applies"),
                            @Header(name = "Subscription-RateLimit-Remaining", description = "Daily requests remaining for this Developer/API subscription; returned when subscription quota enforcement applies"),
                            @Header(name = "Subscription-RateLimit-Reset", description = "Seconds until the UTC daily quota reset; returned when subscription quota enforcement applies")
                    }),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "429",
                    description = "Either the per-key fixed-window limit or the subscription daily quota was exceeded. "
                            + "RateLimit-* headers are omitted when the per-key policy is disabled. "
                            + "Subscription-RateLimit-* headers are included when subscription quota enforcement applies. "
                            + "If both limits are exceeded, Retry-After uses the later reset.",
                    headers = {
                            @Header(name = "Retry-After", description = "Seconds until requests can be admitted again"),
                            @Header(name = "RateLimit-Limit", description = "Configured requests per fixed window; omitted when the per-key policy is disabled"),
                            @Header(name = "RateLimit-Remaining", description = "Zero when the per-key limit is exceeded; omitted when the per-key policy is disabled"),
                            @Header(name = "RateLimit-Reset", description = "Seconds until the fixed window resets; omitted when the per-key policy is disabled"),
                            @Header(name = "Subscription-RateLimit-Limit", description = "Assigned plan's daily request limit; included when subscription quota enforcement applies"),
                            @Header(name = "Subscription-RateLimit-Remaining", description = "Zero when the daily quota is exhausted; included when subscription quota enforcement applies"),
                            @Header(name = "Subscription-RateLimit-Reset", description = "Seconds until the UTC daily quota reset; included when subscription quota enforcement applies")
                    },
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "503",
                    description = "Rate-limit or subscription quota storage is unavailable; the request is not allowed through",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "apiKeyAuth")
    })
    public ApiResponse findById(@PathVariable Long apiId) {
        return apiService.findById(apiId);
    }

    @PostMapping
    public ResponseEntity<ApiResponse> create(@Valid @RequestBody ApiCreateRequest request) {
        ApiResponse created = apiService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{apiId}")
                .buildAndExpand(created.apiId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{apiId}")
    public ApiResponse update(@PathVariable Long apiId,
                              @Valid @RequestBody ApiUpdateRequest request) {
        return apiService.update(apiId, request);
    }

    @PatchMapping("/{apiId}/lifecycle")
    @Operation(
            summary = "Advance an API lifecycle state",
            description = "ADMIN JWT only. Allowed transitions are DRAFT → PUBLISHED → DEPRECATED → RETIRED. "
                    + "Each request must advance exactly one state; lifecycle status cannot be set with API create/update.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "Lifecycle state updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Missing or invalid lifecycle status",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "API not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "Invalid lifecycle transition",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiResponse updateLifecycle(
            @PathVariable Long apiId,
            @Valid @RequestBody ApiLifecycleUpdateRequest request) {
        return apiService.updateLifecycle(apiId, request);
    }

    @DeleteMapping("/{apiId}")
    public ResponseEntity<Void> delete(@PathVariable Long apiId) {
        apiService.delete(apiId);
        return ResponseEntity.noContent().build();
    }

    private Sort parseSort(String sort) {
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new InvalidRequestException("sort must use the format field,direction");
        }

        String requestedField = parts[0].trim();
        String direction = parts[1].trim();
        if (!SORTABLE_FIELDS.contains(requestedField)) {
            throw new InvalidRequestException("sort field is not supported");
        }
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new InvalidRequestException("sort direction must be asc or desc");
        }

        Sort requestedSort = Sort.by(
                Sort.Direction.fromString(direction),
                requestedField.equals("id") ? ID_FIELD : requestedField);
        if (!requestedField.equals("id") && !requestedField.equals(ID_FIELD)) {
            requestedSort = requestedSort.and(Sort.by(Sort.Direction.ASC, ID_FIELD));
        }
        return requestedSort;
    }
}
