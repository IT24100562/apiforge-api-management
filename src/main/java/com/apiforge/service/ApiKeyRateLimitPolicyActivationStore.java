package com.apiforge.service;

import com.apiforge.service.ApiKeyRateLimitPolicyOutboxService.ClaimedEvent;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Service
public class ApiKeyRateLimitPolicyActivationStore {

    private static final String ACTIVATION_SCRIPT_TEXT = """
            local incomingVersion = tonumber(ARGV[1])
            if not incomingVersion or incomingVersion < 0
                    or incomingVersion ~= math.floor(incomingVersion) then
                return 'INVALID_EVENT'
            end

            local currentVersionValue = redis.call('HGET', KEYS[1], 'version')
            local currentHash = redis.call('HGET', KEYS[1], 'payloadHash')
            local currentPayload = redis.call('HGET', KEYS[1], 'snapshotPayload')
            if currentVersionValue == false then
                if currentHash ~= false or currentPayload ~= false then
                    return 'INVALID_STATE'
                end
            else
                local currentVersion = tonumber(currentVersionValue)
                if not currentVersion or currentVersion < 0
                        or currentVersion ~= math.floor(currentVersion)
                        or currentHash == false or currentPayload == false then
                    return 'INVALID_STATE'
                end
                if currentVersion > incomingVersion then
                    return 'SUPERSEDED:' .. tostring(currentVersion)
                end
                if currentVersion == incomingVersion then
                    if currentHash == ARGV[2] and currentPayload == ARGV[3] then
                        return 'ACTIVE:' .. tostring(currentVersion)
                    end
                    return 'VERSION_CONFLICT'
                end
            end

            redis.call(
                'HSET',
                KEYS[1],
                'version', ARGV[1],
                'payloadHash', ARGV[2],
                'snapshotPayload', ARGV[3])
            return 'ACTIVE:' .. ARGV[1]
            """;

    private static final DefaultRedisScript<String> ACTIVATION_SCRIPT =
            new DefaultRedisScript<>(ACTIVATION_SCRIPT_TEXT, String.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public ApiKeyRateLimitPolicyActivationStore(
            StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public boolean activate(ClaimedEvent event) {
        if (!event.hasValidPayloadHash()) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "INVALID_EVENT", false, null);
        }

        SnapshotTarget target = targetFromSnapshot(event);
        String redisKey = target.redisKey();
        String result;
        try {
            result = redisTemplate.execute(
                    ACTIVATION_SCRIPT,
                    List.of(redisKey),
                    Long.toString(event.policyVersion()),
                    event.payloadHash(),
                    event.snapshotPayload());
        } catch (DataAccessException exception) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "REDIS_UNAVAILABLE", true, exception);
        }

        if (result == null) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "EMPTY_REDIS_RESPONSE", true, null);
        }
        if ("INVALID_EVENT".equals(result)
                || "INVALID_STATE".equals(result)
                || "VERSION_CONFLICT".equals(result)) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    result, false, null);
        }

        String[] parts = result.split(":", -1);
        if (parts.length != 2) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "INVALID_REDIS_RESPONSE", false, null);
        }

        long activeVersion;
        try {
            activeVersion = Long.parseLong(parts[1]);
        } catch (NumberFormatException exception) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "INVALID_REDIS_RESPONSE", false, exception);
        }

        if ("ACTIVE".equals(parts[0]) && activeVersion == event.policyVersion()) {
            return true;
        }
        if ("SUPERSEDED".equals(parts[0]) && activeVersion > event.policyVersion()) {
            return false;
        }
        throw new ApiKeyRateLimitPolicyActivationException(
                "INVALID_REDIS_RESPONSE", false, null);
    }

    private SnapshotTarget targetFromSnapshot(ClaimedEvent event) {
        PolicySnapshot snapshot;
        try {
            snapshot = objectMapper.readValue(
                    event.snapshotPayload(), PolicySnapshot.class);
        } catch (JacksonException exception) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "INVALID_EVENT", false, exception);
        }

        if (snapshot.aggregateType() == null
                || !snapshot.aggregateType().equals(event.aggregateType())
                || snapshot.aggregateId() == null
                || snapshot.aggregateId().longValue() != event.aggregateId().longValue()
                || snapshot.ownerId() == null || snapshot.ownerId() < 1
                || snapshot.policyVersion() == null
                || snapshot.policyVersion() != event.policyVersion()) {
            throw new ApiKeyRateLimitPolicyActivationException(
                    "INVALID_EVENT", false, null);
        }

        if ("API_KEY_RATE_LIMIT_POLICY".equals(event.aggregateType())) {
            if (snapshot.enabled() == null
                    || snapshot.requestLimit() == null || snapshot.requestLimit() < 1
                    || snapshot.windowSeconds() == null || snapshot.windowSeconds() < 1) {
                throw new ApiKeyRateLimitPolicyActivationException(
                        "INVALID_EVENT", false, null);
            }
            return new SnapshotTarget(
                    snapshot.ownerId(),
                    "apiforge:{dev:" + snapshot.ownerId()
                            + "}:rate-limit-policy:v1:" + event.aggregateId());
        }

        if ("API_SUBSCRIPTION_QUOTA_POLICY".equals(event.aggregateType())
                && snapshot.subscriptionId() != null
                && snapshot.subscriptionId().longValue() == event.aggregateId().longValue()
                && snapshot.apiId() != null && snapshot.apiId() > 0
                && Boolean.TRUE.equals(snapshot.active())
                && snapshot.dailyRequestLimit() != null
                && snapshot.dailyRequestLimit() > 0) {
            return new SnapshotTarget(
                    snapshot.ownerId(),
                    "apiforge:{dev:" + snapshot.ownerId()
                            + "}:subscription-quota-policy:v1:" + event.aggregateId());
        }
        throw new ApiKeyRateLimitPolicyActivationException(
                "INVALID_EVENT", false, null);
    }

    private record PolicySnapshot(
            String aggregateType,
            Long aggregateId,
            Long ownerId,
            Long policyVersion,
            Boolean enabled,
            Integer requestLimit,
            Integer windowSeconds,
            Long subscriptionId,
            Long apiId,
            Boolean active,
            Long dailyRequestLimit) {
    }

    private record SnapshotTarget(long ownerId, String redisKey) {
    }

}
