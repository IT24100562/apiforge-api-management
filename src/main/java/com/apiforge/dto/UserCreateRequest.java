package com.apiforge.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record UserCreateRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 190) String email,
        @NotBlank @Size(min = 12, max = 72) String password,
        @Size(max = 20) Set<@NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_-]{0,49}$") String> roleNames) {
}
