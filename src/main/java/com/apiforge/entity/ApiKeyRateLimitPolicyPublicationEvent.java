package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@Entity
@Table(
        name = "api_key_rate_limit_policy_outbox",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_api_key_policy_outbox_aggregate_version",
                columnNames = {"aggregate_type", "aggregate_id", "policy_version"}),
        indexes = {
                @Index(
                        name = "idx_api_key_policy_outbox_due",
                        columnList = "status, next_attempt_at, event_id"),
                @Index(
                        name = "idx_api_key_policy_outbox_lease",
                        columnList = "status, lease_until, event_id")
        })
public class ApiKeyRateLimitPolicyPublicationEvent {

    private static final String AGGREGATE_TYPE = "API_KEY_RATE_LIMIT_POLICY";
    private static final String SUBSCRIPTION_AGGREGATE_TYPE =
            "API_SUBSCRIPTION_QUOTA_POLICY";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "aggregate_type", nullable = false, updatable = false, length = 40)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private Long aggregateId;

    @Column(name = "policy_version", nullable = false, updatable = false)
    private long policyVersion;

    @Column(name = "snapshot_payload", nullable = false, updatable = false,
            columnDefinition = "TEXT")
    private String snapshotPayload;

    @Column(name = "payload_hash", nullable = false, updatable = false,
            length = 64, columnDefinition = "CHAR(64)")
    private String payloadHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "last_error_code", length = 100)
    private String lastErrorCode;

    @Column(name = "lease_until")
    private Instant leaseUntil;

    @Column(name = "claim_token", length = 36)
    private String claimToken;

    @Version
    @Column(name = "row_version", nullable = false,
            columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long rowVersion;

    protected ApiKeyRateLimitPolicyPublicationEvent() {
    }

    public ApiKeyRateLimitPolicyPublicationEvent(
            Long apiKeyId,
            Long ownerId,
            long policyVersion,
            boolean enabled,
            int requestLimit,
            int windowSeconds) {
        if (apiKeyId == null || apiKeyId < 1
                || ownerId == null || ownerId < 1
                || policyVersion < 0
                || requestLimit < 1
                || windowSeconds < 1) {
            throw new IllegalArgumentException("Invalid API key rate-limit policy snapshot");
        }

        this.aggregateType = AGGREGATE_TYPE;
        this.aggregateId = apiKeyId;
        this.policyVersion = policyVersion;
        this.snapshotPayload = createSnapshotPayload(
                apiKeyId, ownerId, policyVersion, enabled, requestLimit, windowSeconds);
        this.payloadHash = sha256(snapshotPayload);
        this.nextAttemptAt = Instant.now();
    }

    public ApiKeyRateLimitPolicyPublicationEvent(
            Long subscriptionId,
            Long ownerId,
            Long apiId,
            long policyVersion,
            long dailyRequestLimit) {
        if (subscriptionId == null || subscriptionId < 1
                || ownerId == null || ownerId < 1
                || apiId == null || apiId < 1
                || policyVersion < 0
                || dailyRequestLimit < 1) {
            throw new IllegalArgumentException("Invalid subscription quota policy snapshot");
        }

        this.aggregateType = SUBSCRIPTION_AGGREGATE_TYPE;
        this.aggregateId = subscriptionId;
        this.policyVersion = policyVersion;
        this.snapshotPayload = createSubscriptionSnapshotPayload(
                subscriptionId, ownerId, apiId, policyVersion, dailyRequestLimit);
        this.payloadHash = sha256(snapshotPayload);
        this.nextAttemptAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (nextAttemptAt == null) {
            nextAttemptAt = createdAt;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void claim(String claimToken, Instant claimedAt, Instant leaseUntil) {
        if (claimToken == null || claimToken.isBlank()
                || claimedAt == null
                || leaseUntil == null
                || !leaseUntil.isAfter(claimedAt)) {
            throw new IllegalArgumentException("Invalid outbox claim");
        }
        boolean pendingAndDue = status == Status.PENDING
                && nextAttemptAt != null
                && !nextAttemptAt.isAfter(claimedAt);
        boolean processingLeaseExpired = status == Status.PROCESSING
                && this.leaseUntil != null
                && !this.leaseUntil.isAfter(claimedAt);
        if (!pendingAndDue && !processingLeaseExpired) {
            throw new IllegalStateException("Outbox event is not claimable");
        }

        attemptCount = Math.incrementExact(attemptCount);
        lastAttemptAt = claimedAt;
        nextAttemptAt = null;
        this.claimToken = claimToken;
        this.leaseUntil = leaseUntil;
        status = Status.PROCESSING;
    }

    public boolean scheduleRetry(
            String claimToken, Instant nextAttemptAt, String errorCode) {
        if (!ownsClaim(claimToken)) {
            return false;
        }
        if (nextAttemptAt == null) {
            throw new IllegalArgumentException("nextAttemptAt is required");
        }
        status = Status.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.lastErrorCode = validateErrorCode(errorCode);
        this.claimToken = null;
        leaseUntil = null;
        return true;
    }

    public boolean markPublished(String claimToken, Instant publishedAt) {
        if (!ownsClaim(claimToken)) {
            return false;
        }
        if (publishedAt == null) {
            throw new IllegalArgumentException("publishedAt is required");
        }
        status = Status.PUBLISHED;
        this.publishedAt = publishedAt;
        nextAttemptAt = null;
        lastErrorCode = null;
        this.claimToken = null;
        leaseUntil = null;
        return true;
    }

    public boolean markFailed(String claimToken, Instant failedAt, String errorCode) {
        if (!ownsClaim(claimToken)) {
            return false;
        }
        if (failedAt == null) {
            throw new IllegalArgumentException("failedAt is required");
        }
        status = Status.FAILED;
        lastAttemptAt = failedAt;
        nextAttemptAt = null;
        lastErrorCode = validateErrorCode(errorCode);
        this.claimToken = null;
        leaseUntil = null;
        return true;
    }

    public boolean hasValidPayloadHash() {
        return payloadHash.equals(sha256(snapshotPayload));
    }

    private boolean ownsClaim(String token) {
        return status == Status.PROCESSING
                && claimToken != null
                && claimToken.equals(token);
    }

    public Long getEventId() {
        return eventId;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public Long getAggregateId() {
        return aggregateId;
    }

    public long getPolicyVersion() {
        return policyVersion;
    }

    public String getSnapshotPayload() {
        return snapshotPayload;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public Status getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public Instant getLeaseUntil() {
        return leaseUntil;
    }

    private static String createSnapshotPayload(
            Long apiKeyId,
            Long ownerId,
            long policyVersion,
            boolean enabled,
            int requestLimit,
            int windowSeconds) {
        return "{\"aggregateType\":\"" + AGGREGATE_TYPE
                + "\",\"aggregateId\":" + apiKeyId
                + ",\"ownerId\":" + ownerId
                + ",\"policyVersion\":" + policyVersion
                + ",\"enabled\":" + enabled
                + ",\"requestLimit\":" + requestLimit
                + ",\"windowSeconds\":" + windowSeconds
                + "}";
    }

    private static String createSubscriptionSnapshotPayload(
            Long subscriptionId,
            Long ownerId,
            Long apiId,
            long policyVersion,
            long dailyRequestLimit) {
        return "{\"aggregateType\":\"" + SUBSCRIPTION_AGGREGATE_TYPE
                + "\",\"aggregateId\":" + subscriptionId
                + ",\"subscriptionId\":" + subscriptionId
                + ",\"ownerId\":" + ownerId
                + ",\"apiId\":" + apiId
                + ",\"policyVersion\":" + policyVersion
                + ",\"active\":true"
                + ",\"dailyRequestLimit\":" + dailyRequestLimit
                + "}";
    }

    private static String sha256(String payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String validateErrorCode(String errorCode) {
        if (errorCode == null || !errorCode.matches("[A-Z0-9_]{1,100}")) {
            throw new IllegalArgumentException("errorCode must be an uppercase code");
        }
        return errorCode;
    }

    public enum Status {
        PENDING,
        PROCESSING,
        PUBLISHED,
        FAILED
    }
}
