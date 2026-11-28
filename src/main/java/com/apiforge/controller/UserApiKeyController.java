package com.apiforge.controller;

import com.apiforge.dto.ApiKeyResponse;
import com.apiforge.service.ApiKeyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
}
