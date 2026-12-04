package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "api_keys", indexes = {
        @Index(name = "idx_api_keys_owner_created", columnList = "owner_id, created_at"),
        @Index(name = "idx_api_keys_expires_at", columnList = "expires_at")
})
public class ApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long apiKeyId;

    @Column(name = "key_id", nullable = false, unique = true, length = 16)
    private String keyId;

    @Column(name = "secret_hash", nullable = false, length = 32, columnDefinition = "BINARY(32)")
    private byte[] secretHash;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "owner_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_api_keys_owner"))
    private ApiUser owner;

    @OneToOne(mappedBy = "apiKey", fetch = FetchType.LAZY)
    private ApiKeyRateLimitPolicy rateLimitPolicy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public ApiKey() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getApiKeyId() {
        return apiKeyId;
    }

    public String getKeyId() {
        return keyId;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }

    public byte[] getSecretHash() {
        return secretHash == null ? null : secretHash.clone();
    }

    public void setSecretHash(byte[] secretHash) {
        this.secretHash = secretHash == null ? null : secretHash.clone();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ApiUser getOwner() {
        return owner;
    }

    public ApiKeyRateLimitPolicy getRateLimitPolicy() {
        return rateLimitPolicy;
    }

    public void setOwner(ApiUser owner) {
        this.owner = owner;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }
}
