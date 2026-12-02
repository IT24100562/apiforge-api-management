package com.apiforge.controller;

import com.apiforge.config.ApiApplicationReadiness;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final ApiApplicationReadiness readiness;

    public HealthController(ApiApplicationReadiness readiness) {
        this.readiness = readiness;
    }

    @GetMapping("/health")
    @SecurityRequirements
    public ResponseEntity<Map<String, String>> healthCheck() {
        if (!readiness.isReady()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "status", "STARTING",
                    "application", "APIForge",
                    "message", "Application initialization is in progress"));
        }
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "application", "APIForge",
                "message", "APIForge Backend is running successfully"));
    }
}