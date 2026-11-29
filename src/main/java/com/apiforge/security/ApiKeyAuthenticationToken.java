package com.apiforge.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetails;

public final class ApiKeyAuthenticationToken extends AbstractAuthenticationToken {

    private final Object principal;
    private final Long apiKeyId;
    private final Long ownerId;
    private String credentials;

    private ApiKeyAuthenticationToken(String credentials) {
        super(AuthorityUtils.NO_AUTHORITIES);
        this.principal = null;
        this.apiKeyId = null;
        this.ownerId = null;
        this.credentials = credentials;
        super.setAuthenticated(false);
    }

    private ApiKeyAuthenticationToken(UserDetails principal, Long apiKeyId, Long ownerId) {
        super(principal.getAuthorities());
        this.principal = principal;
        this.apiKeyId = apiKeyId;
        this.ownerId = ownerId;
        this.credentials = null;
        super.setAuthenticated(true);
    }

    public static ApiKeyAuthenticationToken unauthenticated(String credentials) {
        return new ApiKeyAuthenticationToken(credentials);
    }

    public static ApiKeyAuthenticationToken authenticated(
            UserDetails principal, Long apiKeyId, Long ownerId) {
        return new ApiKeyAuthenticationToken(principal, apiKeyId, ownerId);
    }

    public Long getApiKeyId() {
        return apiKeyId;
    }

    public Long getOwnerId() {
        return ownerId;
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
