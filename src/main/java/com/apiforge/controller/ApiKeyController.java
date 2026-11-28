package com.apiforge.controller;

import com.apiforge.dto.ApiKeyCreateRequest;
import com.apiforge.dto.ApiKeyCreatedResponse;
import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.service.ApiKeyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    public ResponseEntity<ApiKeyCreatedResponse> create(
            @Valid @RequestBody ApiKeyCreateRequest request) {
        return ResponseEntity.status(201)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(apiKeyService.createForCurrentUser(request));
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
}
