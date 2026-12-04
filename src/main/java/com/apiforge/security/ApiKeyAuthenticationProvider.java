package com.apiforge.security;

import com.apiforge.entity.ApiKey;
import com.apiforge.entity.ApiUser;
import com.apiforge.repository.ApiKeyRepository;
import com.apiforge.service.ApiKeyCryptography;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.time.Instant;

@Component
@Transactional(readOnly = true)
public class ApiKeyAuthenticationProvider implements AuthenticationProvider {

    private static final String DEVELOPER_ROLE = "DEVELOPER";
    private static final String INVALID_API_KEY_MESSAGE = "Invalid API key";

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyCryptography apiKeyCryptography;

    public ApiKeyAuthenticationProvider(
            ApiKeyRepository apiKeyRepository,
            ApiKeyCryptography apiKeyCryptography) {
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyCryptography = apiKeyCryptography;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        if (!(authentication instanceof ApiKeyAuthenticationToken apiKeyAuthentication)
                || !(apiKeyAuthentication.getCredentials() instanceof String presentedKey)) {
            throw new BadCredentialsException(INVALID_API_KEY_MESSAGE);
        }

        ApiKeyCryptography.ParsedKey parsedKey;
        try {
            parsedKey = apiKeyCryptography.parse(presentedKey);
        } catch (IllegalArgumentException exception) {
            throw new BadCredentialsException(INVALID_API_KEY_MESSAGE);
        }

        ApiKey storedKey = apiKeyRepository.findByKeyId(parsedKey.keyId())
                .orElseThrow(() -> new BadCredentialsException(INVALID_API_KEY_MESSAGE));
        if (!MessageDigest.isEqual(storedKey.getSecretHash(), parsedKey.secretHash())) {
            throw new BadCredentialsException(INVALID_API_KEY_MESSAGE);
        }

        ApiUser owner = storedKey.getOwner();
        boolean ownerIsDeveloper = owner.getRoles().stream()
                .anyMatch(role -> DEVELOPER_ROLE.equals(role.getName()));
        if (!owner.isEnabled()
                || !ownerIsDeveloper
                || storedKey.getRevokedAt() != null
                || !storedKey.getExpiresAt().isAfter(Instant.now())) {
            throw new BadCredentialsException(INVALID_API_KEY_MESSAGE);
        }

        UserDetails principal = User.withUsername(owner.getEmail())
                .password("")
                .authorities(new SimpleGrantedAuthority("ROLE_DEVELOPER"))
                .build();
        Long rateLimitPolicyVersion = storedKey.getRateLimitPolicy() == null
                ? null
                : storedKey.getRateLimitPolicy().getPolicyVersion();
        return ApiKeyAuthenticationToken.authenticated(
                principal,
                storedKey.getApiKeyId(),
                owner.getUserId(),
                rateLimitPolicyVersion);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return ApiKeyAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
