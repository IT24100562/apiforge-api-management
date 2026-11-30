package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "api_key_rate_limit_policies",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_api_key_rate_limit_policy_key", columnNames = "api_key_id"))
public class ApiKeyRateLimitPolicy {

    public static final int DEFAULT_REQUEST_LIMIT = 60;
    public static final int DEFAULT_WINDOW_SECONDS = 60;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long policyId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "api_key_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_api_key_rate_limit_policy_key"))
    private ApiKey apiKey;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "request_limit", nullable = false)
    private int requestLimit;

    @Column(name = "window_seconds", nullable = false)
    private int windowSeconds;

    @Column(name = "policy_version", nullable = false,
            columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long policyVersion;

    @Column(name = "requests_used", nullable = false)
    private long requestsUsed;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ApiKeyRateLimitPolicy() {
    }

    public ApiKeyRateLimitPolicy(
            ApiKey apiKey,
            boolean enabled,
            int requestLimit,
            int windowSeconds,
            long requestsUsed,
            Instant windowStart) {
        this.apiKey = apiKey;
        this.enabled = enabled;
        this.requestLimit = requestLimit;
        this.windowSeconds = windowSeconds;
        this.requestsUsed = requestsUsed;
        this.windowStart = windowStart;
    }

    @PrePersist
    protected void onCreate() {
        if (windowStart == null) {
            windowStart = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getPolicyId() {
        return policyId;
    }

    public ApiKey getApiKey() {
        return apiKey;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getRequestLimit() {
        return requestLimit;
    }

    public int getWindowSeconds() {
        return windowSeconds;
    }

    public long getPolicyVersion() {
        return policyVersion;
    }

    public long getRequestsUsed() {
        return requestsUsed;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updatePolicy(boolean enabled, int requestLimit, int windowSeconds, Instant now) {
        this.enabled = enabled;
        this.requestLimit = requestLimit;
        this.windowSeconds = windowSeconds;
        policyVersion++;
        resetWindow(now);
        updatedAt = now;
    }

    public void resetWindow(Instant now) {
        long startEpochSecond = Math.floorDiv(now.getEpochSecond(), windowSeconds) * windowSeconds;
        windowStart = Instant.ofEpochSecond(startEpochSecond);
        requestsUsed = 0;
        updatedAt = now;
    }

}
