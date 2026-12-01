package com.apiforge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ApiVersionCreateRequest(
        @NotBlank @Size(max = 50) String version,
        @Size(max = 2000) String releaseNotes,
        @Size(max = 100)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank")
        String name,
        @Size(max = 500) String description,
        @Size(max = 255)
        @Pattern(
                regexp = "(?i)^https?://(?![^/?#]*@)[^\\s]+$",
                message = "must be an HTTP or HTTPS URL without embedded credentials")
        String baseUrl,
        @Size(max = 100)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank")
        String endpoint,
        @Size(max = 10)
        @Pattern(regexp = "(?i)^(GET|POST|PUT|PATCH|DELETE|OPTIONS|HEAD)$",
                message = "must be a supported HTTP method")
        String httpMethod) {
}
