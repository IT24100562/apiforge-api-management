package com.apiforge.controller;

import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.dto.ApiVersionCreateRequest;
import com.apiforge.dto.ApiVersionPageResponse;
import com.apiforge.dto.ApiVersionResponse;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.service.ApiVersionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/apis/{apiId}/versions")
@SecurityRequirement(name = "bearerAuth")
public class ApiVersionController {

    private final ApiVersionService apiVersionService;

    public ApiVersionController(ApiVersionService apiVersionService) {
        this.apiVersionService = apiVersionService;
    }

    @PostMapping
    @Operation(
            summary = "Create an API version",
            description = "ADMIN JWT only. Snapshot fields omitted from the request are copied from the parent API. "
                    + "Versions are immutable; creation is rejected for retired APIs and duplicate labels.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201", description = "Version created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Invalid version request",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "API not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "Duplicate version label or API is retired",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiVersionResponse> create(
            @PathVariable Long apiId,
            @Valid @RequestBody ApiVersionCreateRequest request) {
        ApiVersionResponse created = apiVersionService.create(apiId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{versionId}")
                .buildAndExpand(created.versionId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(
            summary = "List versions of an API",
            description = "ADMIN and DEVELOPER JWTs may read versions. Results are ordered newest first.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "Version page"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Invalid pagination values",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN or DEVELOPER role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "API not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiVersionPageResponse findAll(
            @PathVariable Long apiId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        validatePagination(page, size);
        return apiVersionService.findAll(
                apiId,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "createdAt")
                                .and(Sort.by(Sort.Direction.DESC, "versionId"))));
    }

    @GetMapping("/{versionId}")
    @Operation(
            summary = "Read an API version",
            description = "Returns a version only when it belongs to the API in the path.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "API version"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Invalid API or version identifier",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN or DEVELOPER role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "API or API version not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiVersionResponse findById(
            @PathVariable Long apiId,
            @PathVariable Long versionId) {
        return apiVersionService.findById(apiId, versionId);
    }

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must be non-negative");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size must be between 1 and 100");
        }
    }
}
