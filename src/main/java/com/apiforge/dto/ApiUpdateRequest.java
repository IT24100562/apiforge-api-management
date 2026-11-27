package com.apiforge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ApiUpdateRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @NotBlank
        @Size(max = 255)
        @Pattern(
                regexp = "(?i)^https?://(?![^/?#]*@)[^\\s]+$",
                message = "must be an HTTP or HTTPS URL without embedded credentials")
        String baseUrl,
        @NotBlank @Size(max = 100) String endpoint,
        @NotBlank
        @Size(max = 10)
        @Pattern(regexp = "(?i)^(GET|POST|PUT|PATCH|DELETE|OPTIONS|HEAD)$",
                message = "must be a supported HTTP method")
        String httpMethod,
        @NotBlank
        @Size(max = 20)
        @Pattern(regexp = "(?i)^[A-Z][A-Z0-9_-]{0,19}$",
                message = "must be a valid status identifier")
        String status) {
}
