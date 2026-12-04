package com.apiforge.service;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class ApiKeyRateLimitCounterStore {

    private static final String POLICY_COUNTER_SCRIPT_TEXT = """
            local function isInteger(value, minimum)
                return type(value) == 'number'
                        and value >= minimum
                        and value <= 9007199254740991
                        and value == math.floor(value)
            end

            local expectedVersion = tonumber(ARGV[1])
            local ownerId = tonumber(ARGV[2])
            local apiKeyId = tonumber(ARGV[3])
            if not isInteger(expectedVersion, 0)
                    or not isInteger(ownerId, 1)
                    or not isInteger(apiKeyId, 1) then
                return redis.error_reply('Invalid API key rate-limit policy identity')
            end

            local versionValue = redis.call('HGET', KEYS[1], 'version')
            local payloadHash = redis.call('HGET', KEYS[1], 'payloadHash')
            local snapshotPayload = redis.call('HGET', KEYS[1], 'snapshotPayload')
            local version = tonumber(versionValue)
            if not versionValue or not payloadHash or not snapshotPayload
                    or not isInteger(version, 0)
                    or string.len(payloadHash) ~= 64
                    or not string.match(payloadHash, '^[0-9a-f]+$') then
                return redis.error_reply('Invalid API key rate-limit policy snapshot')
            end

            local decoded, snapshot = pcall(cjson.decode, snapshotPayload)
            if not decoded or type(snapshot) ~= 'table' then
                return redis.error_reply('Invalid API key rate-limit policy snapshot')
            end
            if snapshot.aggregateType ~= 'API_KEY_RATE_LIMIT_POLICY'
                    or not isInteger(snapshot.aggregateId, 1)
                    or not isInteger(snapshot.ownerId, 1)
                    or not isInteger(snapshot.policyVersion, 0)
                    or type(snapshot.enabled) ~= 'boolean'
                    or not isInteger(snapshot.requestLimit, 1)
                    or snapshot.requestLimit > 2147483647
                    or not isInteger(snapshot.windowSeconds, 1)
                    or snapshot.windowSeconds > 2147483647
                    or snapshot.aggregateId ~= apiKeyId
                    or snapshot.ownerId ~= ownerId
                    or snapshot.policyVersion ~= version
                    or version ~= expectedVersion then
                return redis.error_reply('Stale or invalid API key rate-limit policy snapshot')
            end

            if not snapshot.enabled then
                return 'DISABLED'
            end

            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) + tonumber(redisTime[2]) / 1000000
            local windowSeconds = snapshot.windowSeconds
            local requestLimit = snapshot.requestLimit
            local windowStart = math.floor(now / windowSeconds) * windowSeconds
            local windowEnd = windowStart + windowSeconds
            local storedWindowValue = redis.call('HGET', KEYS[2], 'windowStart')
            local storedCountValue = redis.call('HGET', KEYS[2], 'count')
            local storedWindow = tonumber(storedWindowValue)
            local count = tonumber(storedCountValue)
            if (storedWindowValue and not isInteger(storedWindow, 0))
                    or (storedCountValue and not isInteger(count, 0))
                    or ((storedWindowValue == false) ~= (storedCountValue == false)) then
                return redis.error_reply('Invalid API key rate-limit counter state')
            end
            if not storedWindow or storedWindow ~= windowStart then
                count = 0
            end

            local allowed = 1
            if count < requestLimit then
                count = count + 1
            else
                allowed = 0
            end
            redis.call('HSET', KEYS[2], 'windowStart', windowStart, 'count', count)
            redis.call('PEXPIREAT', KEYS[2], windowEnd * 1000)
            local resetAfter = math.max(1, math.ceil(windowEnd - now))
            return '1:' .. tostring(requestLimit) .. ':' .. tostring(windowSeconds) .. ':'
                    .. tostring(allowed) .. ':' .. tostring(count) .. ':'
                    .. tostring(windowStart) .. ':' .. tostring(windowEnd) .. ':'
                    .. tostring(resetAfter)
            """;

    private static final String COUNTER_SCRIPT_TEXT = """
            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) + tonumber(redisTime[2]) / 1000000
            local windowSeconds = tonumber(ARGV[1])
            local requestLimit = tonumber(ARGV[2])
            local consume = ARGV[3] == '1'
            local windowStart = math.floor(now / windowSeconds) * windowSeconds
            local windowEnd = windowStart + windowSeconds
            local storedWindowValue = redis.call('HGET', KEYS[1], 'windowStart')
            local storedCountValue = redis.call('HGET', KEYS[1], 'count')
            local storedWindow = tonumber(storedWindowValue)
            local count = tonumber(storedCountValue)
            if (storedWindowValue and not storedWindow)
                    or (storedCountValue and not count)
                    or ((storedWindowValue == false) ~= (storedCountValue == false)) then
                return redis.error_reply('Invalid API key rate-limit counter state')
            end
            if not storedWindow or storedWindow ~= windowStart then
                count = 0
            end
            local allowed = 1
            if consume then
                if count < requestLimit then
                    count = count + 1
                else
                    allowed = 0
                end
                redis.call('HSET', KEYS[1], 'windowStart', windowStart, 'count', count)
                redis.call('PEXPIREAT', KEYS[1], windowEnd * 1000)
            end
            local resetAfter = math.max(1, math.ceil(windowEnd - now))
            return tostring(allowed) .. ':' .. tostring(count) .. ':'
                    .. tostring(windowStart) .. ':' .. tostring(windowEnd) .. ':'
                    .. tostring(resetAfter)
            """;

    private static final String COMBINED_COUNTER_SCRIPT_TEXT = """
            local function isInteger(value, minimum)
                return type(value) == 'number'
                        and value >= minimum
                        and value <= 9007199254740991
                        and value == math.floor(value)
            end

            local expectedVersion = tonumber(ARGV[1])
            local ownerId = tonumber(ARGV[2])
            local apiKeyId = tonumber(ARGV[3])
            local dailyRequestLimit = tonumber(ARGV[4])
            local expectedSubscriptionVersion = tonumber(ARGV[5])
            local subscriptionId = tonumber(ARGV[6])
            local apiId = tonumber(ARGV[7])
            if not isInteger(expectedVersion, 0)
                    or not isInteger(ownerId, 1)
                    or not isInteger(apiKeyId, 1)
                    or not isInteger(dailyRequestLimit, 1)
                    or not isInteger(expectedSubscriptionVersion, 0)
                    or not isInteger(subscriptionId, 1)
                    or not isInteger(apiId, 1) then
                return redis.error_reply('Invalid API key quota request')
            end

            local versionValue = redis.call('HGET', KEYS[1], 'version')
            local payloadHash = redis.call('HGET', KEYS[1], 'payloadHash')
            local snapshotPayload = redis.call('HGET', KEYS[1], 'snapshotPayload')
            local version = tonumber(versionValue)
            if not versionValue or not payloadHash or not snapshotPayload
                    or not isInteger(version, 0)
                    or string.len(payloadHash) ~= 64
                    or not string.match(payloadHash, '^[0-9a-f]+$') then
                return redis.error_reply('Invalid API key rate-limit policy snapshot')
            end

            local decoded, snapshot = pcall(cjson.decode, snapshotPayload)
            if not decoded or type(snapshot) ~= 'table' then
                return redis.error_reply('Invalid API key rate-limit policy snapshot')
            end
            if snapshot.aggregateType ~= 'API_KEY_RATE_LIMIT_POLICY'
                    or not isInteger(snapshot.aggregateId, 1)
                    or not isInteger(snapshot.ownerId, 1)
                    or not isInteger(snapshot.policyVersion, 0)
                    or type(snapshot.enabled) ~= 'boolean'
                    or not isInteger(snapshot.requestLimit, 1)
                    or snapshot.requestLimit > 2147483647
                    or not isInteger(snapshot.windowSeconds, 1)
                    or snapshot.windowSeconds > 2147483647
                    or snapshot.aggregateId ~= apiKeyId
                    or snapshot.ownerId ~= ownerId
                    or snapshot.policyVersion ~= version
                    or version ~= expectedVersion then
                return redis.error_reply('Stale or invalid API key rate-limit policy snapshot')
            end

            local subscriptionVersionValue = redis.call('HGET', KEYS[2], 'version')
            local subscriptionPayloadHash = redis.call('HGET', KEYS[2], 'payloadHash')
            local subscriptionPayload = redis.call('HGET', KEYS[2], 'snapshotPayload')
            local subscriptionVersion = tonumber(subscriptionVersionValue)
            if not subscriptionVersionValue
                    or not subscriptionPayloadHash
                    or not subscriptionPayload
                    or not isInteger(subscriptionVersion, 0)
                    or string.len(subscriptionPayloadHash) ~= 64
                    or not string.match(subscriptionPayloadHash, '^[0-9a-f]+$') then
                return redis.error_reply('Invalid subscription quota policy snapshot')
            end

            local subscriptionDecoded, subscriptionSnapshot =
                    pcall(cjson.decode, subscriptionPayload)
            if not subscriptionDecoded or type(subscriptionSnapshot) ~= 'table' then
                return redis.error_reply('Invalid subscription quota policy snapshot')
            end
            if subscriptionSnapshot.aggregateType ~= 'API_SUBSCRIPTION_QUOTA_POLICY'
                    or not isInteger(subscriptionSnapshot.aggregateId, 1)
                    or not isInteger(subscriptionSnapshot.subscriptionId, 1)
                    or not isInteger(subscriptionSnapshot.ownerId, 1)
                    or not isInteger(subscriptionSnapshot.apiId, 1)
                    or not isInteger(subscriptionSnapshot.policyVersion, 0)
                    or type(subscriptionSnapshot.active) ~= 'boolean'
                    or not subscriptionSnapshot.active
                    or not isInteger(subscriptionSnapshot.dailyRequestLimit, 1)
                    or subscriptionSnapshot.aggregateId ~= subscriptionId
                    or subscriptionSnapshot.subscriptionId ~= subscriptionId
                    or subscriptionSnapshot.ownerId ~= ownerId
                    or subscriptionSnapshot.apiId ~= apiId
                    or subscriptionSnapshot.policyVersion ~= subscriptionVersion
                    or subscriptionVersion ~= expectedSubscriptionVersion
                    or subscriptionSnapshot.dailyRequestLimit ~= dailyRequestLimit then
                return redis.error_reply(
                        'Stale or invalid subscription quota policy snapshot')
            end

            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) + tonumber(redisTime[2]) / 1000000
            local windowSeconds = snapshot.windowSeconds
            local requestLimit = snapshot.requestLimit
            local perKeyEnabled = snapshot.enabled
            local windowStart = math.floor(now / windowSeconds) * windowSeconds
            local windowEnd = windowStart + windowSeconds
            local dayStart = math.floor(now / 86400) * 86400
            local dayEnd = dayStart + 86400
            local perKeyCount = 0
            local dailyCount = 0

            if perKeyEnabled then
                local storedWindowValue = redis.call('HGET', KEYS[3], 'windowStart')
                local storedCountValue = redis.call('HGET', KEYS[3], 'count')
                local storedWindow = tonumber(storedWindowValue)
                local storedCount = tonumber(storedCountValue)
                if (storedWindowValue and not isInteger(storedWindow, 0))
                        or (storedCountValue and not isInteger(storedCount, 0))
                        or ((storedWindowValue == false) ~= (storedCountValue == false)) then
                    return redis.error_reply('Invalid API key rate-limit counter state')
                end
                if storedWindow and storedWindow == windowStart then
                    perKeyCount = storedCount
                end
            end

            local storedDayValue = redis.call('HGET', KEYS[4], 'dayStart')
            local storedDailyCountValue = redis.call('HGET', KEYS[4], 'count')
            local storedDay = tonumber(storedDayValue)
            local storedDailyCount = tonumber(storedDailyCountValue)
            if (storedDayValue and not isInteger(storedDay, 0))
                    or (storedDailyCountValue and not isInteger(storedDailyCount, 0))
                    or ((storedDayValue == false) ~= (storedDailyCountValue == false)) then
                return redis.error_reply('Invalid subscription daily quota counter state')
            end
            if storedDay and storedDay == dayStart then
                dailyCount = storedDailyCount
            end

            local perKeyAllowed = 1
            if perKeyEnabled and perKeyCount >= requestLimit then
                perKeyAllowed = 0
            end
            local dailyAllowed = 1
            if dailyCount >= dailyRequestLimit then
                dailyAllowed = 0
            end
            local allowed = perKeyAllowed == 1 and dailyAllowed == 1
            if allowed then
                if perKeyEnabled then
                    perKeyCount = perKeyCount + 1
                    redis.call('HSET', KEYS[3], 'windowStart', windowStart, 'count', perKeyCount)
                    redis.call('PEXPIREAT', KEYS[3], windowEnd * 1000)
                end
                dailyCount = dailyCount + 1
                redis.call('HSET', KEYS[4], 'dayStart', dayStart, 'count', dailyCount)
                redis.call('PEXPIREAT', KEYS[4], dayEnd * 1000)
            end

            local windowResetAfter = math.max(1, math.ceil(windowEnd - now))
            local dailyResetAfter = math.max(1, math.ceil(dayEnd - now))
            return (perKeyEnabled and '1' or '0') .. ':'
                    .. (allowed and '1' or '0') .. ':'
                    .. (perKeyAllowed == 1 and '1' or '0') .. ':'
                    .. (dailyAllowed == 1 and '1' or '0') .. ':'
                    .. tostring(requestLimit) .. ':' .. tostring(windowSeconds) .. ':'
                    .. tostring(perKeyCount) .. ':' .. tostring(windowStart) .. ':'
                    .. tostring(windowEnd) .. ':' .. tostring(windowResetAfter) .. ':'
                    .. tostring(dailyCount) .. ':' .. tostring(dayStart) .. ':'
                    .. tostring(dayEnd) .. ':' .. tostring(dailyResetAfter)
            """;

    private static final DefaultRedisScript<String> POLICY_COUNTER_SCRIPT =
            new DefaultRedisScript<>(POLICY_COUNTER_SCRIPT_TEXT, String.class);
    private static final DefaultRedisScript<String> COUNTER_SCRIPT =
            new DefaultRedisScript<>(COUNTER_SCRIPT_TEXT, String.class);
    private static final DefaultRedisScript<String> COMBINED_COUNTER_SCRIPT =
            new DefaultRedisScript<>(COMBINED_COUNTER_SCRIPT_TEXT, String.class);

    private final StringRedisTemplate redisTemplate;

    public ApiKeyRateLimitCounterStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public CounterSnapshot consume(
            Long apiKeyId, long policyVersion, int requestLimit, int windowSeconds) {
        return execute(apiKeyId, policyVersion, requestLimit, windowSeconds, true);
    }

    public CounterSnapshot current(
            Long apiKeyId, long policyVersion, int requestLimit, int windowSeconds) {
        return execute(apiKeyId, policyVersion, requestLimit, windowSeconds, false);
    }

    public PolicyCounterSnapshot consumeWithActivePolicy(
            Long apiKeyId, Long ownerId, Long expectedPolicyVersion) {
        validateIdentity(apiKeyId, ownerId, expectedPolicyVersion);
        String result;
        try {
            result = redisTemplate.execute(
                    POLICY_COUNTER_SCRIPT,
                    List.of(
                            policyRedisKey(apiKeyId, ownerId),
                            counterRedisKey(apiKeyId, expectedPolicyVersion)),
                    Long.toString(expectedPolicyVersion),
                    Long.toString(ownerId),
                    Long.toString(apiKeyId));
        } catch (DataAccessException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis rate-limit counter storage is unavailable", exception);
        }

        if ("DISABLED".equals(result)) {
            return new PolicyCounterSnapshot(false, 0, 0, null);
        }
        String[] values = result == null ? new String[0] : result.split(":", -1);
        if (values.length != 8 || !"1".equals(values[0])) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid policy rate-limit result");
        }

        try {
            int requestLimit = Integer.parseInt(values[1]);
            int windowSeconds = Integer.parseInt(values[2]);
            boolean allowed = parseAllowance(values[3]);
            long requestsUsed = Long.parseLong(values[4]);
            long windowStart = Long.parseLong(values[5]);
            long windowEnd = Long.parseLong(values[6]);
            long resetAfterSeconds = Long.parseLong(values[7]);
            validateCounterWindow(
                    requestLimit, windowSeconds, requestsUsed,
                    windowStart, windowEnd, resetAfterSeconds);
            return new PolicyCounterSnapshot(
                    true,
                    requestLimit,
                    windowSeconds,
                    new CounterSnapshot(
                            allowed,
                            requestsUsed,
                            Instant.ofEpochSecond(windowStart),
                            Instant.ofEpochSecond(windowEnd),
                            resetAfterSeconds));
        } catch (NumberFormatException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid policy rate-limit result", exception);
        }
    }

    public CombinedCounterSnapshot consumeWithSubscriptionQuota(
            Long apiKeyId,
            Long ownerId,
            Long expectedPolicyVersion,
            Long apiId,
            Long subscriptionId,
            Long expectedSubscriptionPolicyVersion,
            long dailyRequestLimit) {
        validateIdentity(apiKeyId, ownerId, expectedPolicyVersion);
        if (apiId == null || apiId < 1
                || subscriptionId == null || subscriptionId < 1
                || expectedSubscriptionPolicyVersion == null
                || expectedSubscriptionPolicyVersion < 0
                || dailyRequestLimit < 1) {
            throw new ApiKeyRateLimitStorageException(
                    "An API subscription quota is unavailable");
        }
        String policyKey = policyRedisKey(apiKeyId, ownerId);
        String subscriptionPolicyKey =
                "apiforge:{dev:" + ownerId
                        + "}:subscription-quota-policy:v1:" + subscriptionId;
        String perKeyRedisKey = counterRedisKey(apiKeyId, expectedPolicyVersion);
        String dailyRedisKey = "apiforge:subscription-quota:v1:" + subscriptionId;
        String result;
        try {
            result = redisTemplate.execute(
                    COMBINED_COUNTER_SCRIPT,
                    List.of(
                            policyKey,
                            subscriptionPolicyKey,
                            perKeyRedisKey,
                            dailyRedisKey),
                    Long.toString(expectedPolicyVersion),
                    Long.toString(ownerId),
                    Long.toString(apiKeyId),
                    Long.toString(dailyRequestLimit),
                    Long.toString(expectedSubscriptionPolicyVersion),
                    Long.toString(subscriptionId),
                    Long.toString(apiId));
        } catch (DataAccessException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis rate-limit counter storage is unavailable", exception);
        }

        String[] values = result == null ? new String[0] : result.split(":", -1);
        if (values.length != 14) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid combined rate-limit counter result");
        }

        try {
            boolean policyEnabled = parseAllowance(values[0]);
            boolean allowed = parseAllowance(values[1]);
            boolean perKeyAllowed = parseAllowance(values[2]);
            boolean dailyAllowed = parseAllowance(values[3]);
            int requestLimit = Integer.parseInt(values[4]);
            int windowSeconds = Integer.parseInt(values[5]);
            long requestsUsed = Long.parseLong(values[6]);
            long windowStart = Long.parseLong(values[7]);
            long windowEnd = Long.parseLong(values[8]);
            long windowResetAfterSeconds = Long.parseLong(values[9]);
            long dailyRequestsUsed = Long.parseLong(values[10]);
            long dayStart = Long.parseLong(values[11]);
            long dayEnd = Long.parseLong(values[12]);
            long dailyResetAfterSeconds = Long.parseLong(values[13]);
            if (allowed != (perKeyAllowed && dailyAllowed)
                    || (!policyEnabled && !perKeyAllowed)
                    || requestLimit < 1
                    || windowSeconds < 1
                    || requestsUsed < 0
                    || windowEnd - windowStart != windowSeconds
                    || windowStart < 0
                    || windowResetAfterSeconds < 1
                    || windowResetAfterSeconds > windowSeconds
                    || dailyRequestsUsed < 0
                    || dayEnd - dayStart != 86400
                    || dayStart < 0
                    || dailyResetAfterSeconds < 1
                    || dailyResetAfterSeconds > 86400) {
                throw new NumberFormatException("Invalid combined counter values");
            }
            return new CombinedCounterSnapshot(
                    policyEnabled,
                    allowed,
                    perKeyAllowed,
                    dailyAllowed,
                    requestLimit,
                    windowSeconds,
                    requestsUsed,
                    Instant.ofEpochSecond(windowStart),
                    Instant.ofEpochSecond(windowEnd),
                    windowResetAfterSeconds,
                    dailyRequestsUsed,
                    Instant.ofEpochSecond(dayStart),
                    Instant.ofEpochSecond(dayEnd),
                    dailyResetAfterSeconds);
        } catch (NumberFormatException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid combined rate-limit counter result", exception);
        }
    }

    private CounterSnapshot execute(
            Long apiKeyId,
            long policyVersion,
            int requestLimit,
            int windowSeconds,
            boolean consume) {
        String redisKey = "apiforge:rate-limit:v1:" + apiKeyId + ":" + policyVersion;
        String result;
        try {
            result = redisTemplate.execute(
                    COUNTER_SCRIPT,
                    List.of(redisKey),
                    Integer.toString(windowSeconds),
                    Integer.toString(requestLimit),
                    consume ? "1" : "0");
        } catch (DataAccessException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis rate-limit counter storage is unavailable", exception);
        }

        if (result == null) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned no rate-limit counter result");
        }
        String[] values = result.split(":", -1);
        if (values.length != 5) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid rate-limit counter result");
        }

        try {
            boolean allowed = switch (values[0]) {
                case "1" -> true;
                case "0" -> false;
                default -> throw new NumberFormatException("Invalid allowance value");
            };
            long requestsUsed = Long.parseLong(values[1]);
            long windowStart = Long.parseLong(values[2]);
            long windowEnd = Long.parseLong(values[3]);
            long resetAfterSeconds = Long.parseLong(values[4]);
            if (requestsUsed < 0
                    || windowEnd - windowStart != windowSeconds
                    || windowStart < 0
                    || resetAfterSeconds < 1
                    || resetAfterSeconds > windowSeconds) {
                throw new NumberFormatException("Invalid counter values");
            }
            return new CounterSnapshot(
                    allowed,
                    requestsUsed,
                    Instant.ofEpochSecond(windowStart),
                    Instant.ofEpochSecond(windowEnd),
                    resetAfterSeconds);
        } catch (NumberFormatException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid rate-limit counter result", exception);
        }
    }

    private String policyRedisKey(Long apiKeyId, Long ownerId) {
        return "apiforge:{dev:" + ownerId + "}:rate-limit-policy:v1:" + apiKeyId;
    }

    private String counterRedisKey(Long apiKeyId, Long policyVersion) {
        return "apiforge:rate-limit:v1:" + apiKeyId + ":" + policyVersion;
    }

    private void validateIdentity(
            Long apiKeyId, Long ownerId, Long expectedPolicyVersion) {
        if (apiKeyId == null
                || apiKeyId < 1
                || ownerId == null
                || ownerId < 1
                || expectedPolicyVersion == null
                || expectedPolicyVersion < 0) {
            throw new ApiKeyRateLimitStorageException(
                    "An API key rate-limit policy version is unavailable");
        }
    }

    private void validateCounterWindow(
            int requestLimit,
            int windowSeconds,
            long requestsUsed,
            long windowStart,
            long windowEnd,
            long resetAfterSeconds) {
        if (requestLimit < 1
                || windowSeconds < 1
                || requestsUsed < 0
                || windowEnd - windowStart != windowSeconds
                || windowStart < 0
                || resetAfterSeconds < 1
                || resetAfterSeconds > windowSeconds) {
            throw new NumberFormatException("Invalid policy counter values");
        }
    }

    public record CounterSnapshot(
            boolean allowed,
            long requestsUsed,
            Instant windowStart,
            Instant windowEnd,
            long resetAfterSeconds) {
    }

    public record PolicyCounterSnapshot(
            boolean enabled,
            int requestLimit,
            int windowSeconds,
            CounterSnapshot counter) {
    }

    public record CombinedCounterSnapshot(
            boolean policyEnabled,
            boolean allowed,
            boolean perKeyAllowed,
            boolean dailyAllowed,
            int requestLimit,
            int windowSeconds,
            long requestsUsed,
            Instant windowStart,
            Instant windowEnd,
            long resetAfterSeconds,
            long dailyRequestsUsed,
            Instant dailyWindowStart,
            Instant dailyWindowEnd,
            long dailyResetAfterSeconds) {
    }

    private static boolean parseAllowance(String value) {
        return switch (value) {
            case "1" -> true;
            case "0" -> false;
            default -> throw new NumberFormatException("Invalid allowance value");
        };
    }
}
