package com.apiforge.controller;

import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.dto.ApiPlanActivationRequest;
import com.apiforge.dto.ApiPlanCreateRequest;
import com.apiforge.dto.ApiPlanResponse;
import com.apiforge.dto.ApiPlanUpdateRequest;
import com.apiforge.service.ApiPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/plans")
@SecurityRequirement(name = "bearerAuth")
public class ApiPlanController {

    private final ApiPlanService planService;

    public ApiPlanController(ApiPlanService planService) {
        this.planService = planService;
    }

    @PostMapping
    @Operation(
            summary = "Create an API plan",
            description = "Admin JWT only. Supported codes are FREE, BASIC, and PREMIUM. "
                    + "New plans are active by default.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "Plan created",
                    content = @Content(schema = @Schema(implementation = ApiPlanResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "Invalid plan data",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description = "Plan code already exists",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiPlanResponse> create(
            @Valid @RequestBody ApiPlanCreateRequest request) {
        ApiPlanResponse created = planService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{planId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(
            summary = "List API plans",
            description = "Admin JWT only. Returns all defined plans ordered by ID.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "API plans",
                    content = @Content(array = @ArraySchema(
                            schema = @Schema(implementation = ApiPlanResponse.class)))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required")
    })
    public List<ApiPlanResponse> findAll() {
        return planService.findAll();
    }

    @GetMapping("/{planId}")
    @Operation(
            summary = "Read an API plan",
            description = "Admin JWT only.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "API plan",
                    content = @Content(schema = @Schema(implementation = ApiPlanResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "API plan not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiPlanResponse findById(@PathVariable Long planId) {
        return planService.findById(planId);
    }

    @PutMapping("/{planId}")
    @Operation(
            summary = "Update an API plan",
            description = "Admin JWT only. The plan code is immutable. Changing the daily request "
                    + "limit advances the internal policy version.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Plan updated",
                    content = @Content(schema = @Schema(implementation = ApiPlanResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "Invalid plan data",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "API plan not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiPlanResponse update(
            @PathVariable Long planId,
            @Valid @RequestBody ApiPlanUpdateRequest request) {
        return planService.update(planId, request);
    }

    @PatchMapping("/{planId}/activation")
    @Operation(
            summary = "Activate or deactivate an API plan",
            description = "Admin JWT only. The active value is required.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Plan activation updated",
                    content = @Content(schema = @Schema(implementation = ApiPlanResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "Missing active value",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "API plan not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiPlanResponse updateActivation(
            @PathVariable Long planId,
            @Valid @RequestBody ApiPlanActivationRequest request) {
        return planService.updateActivation(planId, request);
    }
}
