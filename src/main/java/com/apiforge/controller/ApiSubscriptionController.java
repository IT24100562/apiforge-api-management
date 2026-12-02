package com.apiforge.controller;

import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.dto.ApiSubscriptionPageResponse;
import com.apiforge.dto.ApiSubscriptionPlanAssignmentRequest;
import com.apiforge.dto.ApiSubscriptionResponse;
import com.apiforge.dto.ApiSubscriptionReviewRequest;
import com.apiforge.entity.ApiSubscriptionStatus;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.service.ApiSubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearerAuth")
public class ApiSubscriptionController {

    private final ApiSubscriptionService subscriptionService;

    public ApiSubscriptionController(ApiSubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @PostMapping("/apis/{apiId}/subscriptions")
    @Operation(
            summary = "Request an API subscription",
            description = "Developer JWT only. Creates a PENDING subscription for the authenticated "
                    + "developer. Retired APIs and duplicate developer/API subscriptions are rejected.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "Subscription requested",
                    content = @Content(schema = @Schema(implementation = ApiSubscriptionResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "DEVELOPER role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "API not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "API is retired or subscription already exists",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiSubscriptionResponse> request(@PathVariable Long apiId) {
        ApiSubscriptionResponse created = subscriptionService.requestSubscription(apiId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/subscriptions/{subscriptionId}")
                .buildAndExpand(created.subscriptionId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/subscriptions")
    @Operation(
            summary = "List API subscriptions",
            description = "Developer JWTs receive only their own subscriptions. Admin JWTs receive all "
                    + "subscriptions. Results are ordered newest first; page sizes are 1–100.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Subscription page",
                    content = @Content(schema = @Schema(implementation = ApiSubscriptionPageResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Invalid status or pagination",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN or DEVELOPER role required")
    })
    public ApiSubscriptionPageResponse findAll(
            @RequestParam(required = false) ApiSubscriptionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validatePagination(page, size);
        return subscriptionService.findAll(
                status,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "createdAt")
                                .and(Sort.by(Sort.Direction.DESC, "subscriptionId"))));
    }

    @GetMapping("/subscriptions/{subscriptionId}")
    @Operation(
            summary = "Read an API subscription",
            description = "A developer can read only their own subscription; an admin can read any subscription.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Subscription",
                    content = @Content(schema = @Schema(implementation = ApiSubscriptionResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN or DEVELOPER role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "Subscription not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiSubscriptionResponse findById(@PathVariable Long subscriptionId) {
        return subscriptionService.findById(subscriptionId);
    }

    @DeleteMapping("/subscriptions/{subscriptionId}")
    @Operation(
            summary = "Cancel a pending API subscription",
            description = "Developer JWT only. Developers can cancel their own PENDING subscription.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "204", description = "Subscription cancelled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "DEVELOPER role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "Subscription not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "Subscription is not pending",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> cancel(@PathVariable Long subscriptionId) {
        subscriptionService.cancel(subscriptionId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/subscriptions/{subscriptionId}/review")
    @Operation(
            summary = "Review an API subscription",
            description = "Admin JWT only. Only PENDING subscriptions can be approved or rejected. "
                    + "A rejection requires a reason of at most 500 characters.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Subscription reviewed",
                    content = @Content(schema = @Schema(implementation = ApiSubscriptionResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Invalid decision or rejection reason",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "Subscription not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "Subscription is no longer pending",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiSubscriptionResponse review(
            @PathVariable Long subscriptionId,
            @Valid @RequestBody ApiSubscriptionReviewRequest request) {
        return subscriptionService.review(subscriptionId, request);
    }

    @PutMapping("/subscriptions/{subscriptionId}/plan")
    @Operation(
            summary = "Assign a plan to an API subscription",
            description = "Admin JWT only. Assigns an active plan to an APPROVED subscription. "
                    + "New approvals receive the active FREE plan automatically. The response includes "
                    + "a safe plan summary; assigned plans remain attached if later deactivated.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Plan assigned",
                    content = @Content(schema = @Schema(implementation = ApiSubscriptionResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "Missing or non-positive planId",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "JWT authentication required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "ADMIN role required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "Subscription or plan not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description = "Subscription is not approved or plan is inactive",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ApiSubscriptionResponse assignPlan(
            @PathVariable Long subscriptionId,
            @Valid @RequestBody ApiSubscriptionPlanAssignmentRequest request) {
        return subscriptionService.assignPlan(subscriptionId, request);
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException(
                    "page must be non-negative and size must be between 1 and 100");
        }
    }
}
