package com.apiforge.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetails;

public final class ApiKeyAuthenticationToken extends AbstractAuthenticationToken {

    private final Object principal;
    private final Long apiKeyId;
    private final Long ownerId;
    private final Long rateLimitPolicyVersion;
    private String credentials;

    private ApiKeyAuthenticationToken(String credentials) {
        super(AuthorityUtils.NO_AUTHORITIES);
        this.principal = null;
        this.apiKeyId = null;
        this.ownerId = null;
        this.rateLimitPolicyVersion = null;
        this.credentials = credentials;
        super.setAuthenticated(false);
    }

    private ApiKeyAuthenticationToken(
            UserDetails principal,
            Long apiKeyId,
            Long ownerId,
            Long rateLimitPolicyVersion) {
        super(principal.getAuthorities());
        this.principal = principal;
        this.apiKeyId = apiKeyId;
        this.ownerId = ownerId;
        this.rateLimitPolicyVersion = rateLimitPolicyVersion;
        this.credentials = null;
        super.setAuthenticated(true);
    }

    public static ApiKeyAuthenticationToken unauthenticated(String credentials) {
        return new ApiKeyAuthenticationToken(credentials);
    }

    public static ApiKeyAuthenticationToken authenticated(
            UserDetails principal,
            Long apiKeyId,
            Long ownerId,
            Long rateLimitPolicyVersion) {
        return new ApiKeyAuthenticationToken(
                principal, apiKeyId, ownerId, rateLimitPolicyVersion);
    }

    public Long getApiKeyId() {
        return apiKeyId;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public Long getRateLimitPolicyVersion() {
        return rateLimitPolicyVersion;
    }

    @Override
    public Object getCredentials() {
        return credentials;
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public void setAuthenticated(boolean authenticated) {
        if (authenticated) {
            throw new IllegalArgumentException("Use the authenticated token factory");
        }
        super.setAuthenticated(false);
    }

    @Override
    public void eraseCredentials() {
        super.eraseCredentials();
        credentials = null;
    }
}
