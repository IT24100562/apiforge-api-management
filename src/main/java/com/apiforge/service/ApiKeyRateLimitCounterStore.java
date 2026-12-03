package com.apiforge.service;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class ApiKeyRateLimitCounterStore {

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
            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) + tonumber(redisTime[2]) / 1000000
            local windowSeconds = tonumber(ARGV[1])
            local requestLimit = tonumber(ARGV[2])
            local dailyRequestLimit = tonumber(ARGV[3])
            local perKeyEnabled = ARGV[4] == '1'
            local windowStart = math.floor(now / windowSeconds) * windowSeconds
            local windowEnd = windowStart + windowSeconds
            local dayStart = math.floor(now / 86400) * 86400
            local dayEnd = dayStart + 86400
            local perKeyCount = 0
            local dailyCount = 0

            if perKeyEnabled then
                local storedWindowValue = redis.call('HGET', KEYS[1], 'windowStart')
                local storedCountValue = redis.call('HGET', KEYS[1], 'count')
                local storedWindow = tonumber(storedWindowValue)
                local storedCount = tonumber(storedCountValue)
                if (storedWindowValue and (not storedWindow or storedWindow < 0
                        or storedWindow ~= math.floor(storedWindow)))
                        or (storedCountValue and (not storedCount or storedCount < 0
                        or storedCount ~= math.floor(storedCount)))
                        or ((storedWindowValue == false) ~= (storedCountValue == false)) then
                    return redis.error_reply('Invalid API key rate-limit counter state')
                end
                if storedWindow and storedWindow == windowStart then
                    perKeyCount = storedCount
                end
            end

            local storedDayValue = redis.call('HGET', KEYS[2], 'dayStart')
            local storedDailyCountValue = redis.call('HGET', KEYS[2], 'count')
            local storedDay = tonumber(storedDayValue)
            local storedDailyCount = tonumber(storedDailyCountValue)
            if (storedDayValue and (not storedDay or storedDay < 0
                    or storedDay ~= math.floor(storedDay)))
                    or (storedDailyCountValue and (not storedDailyCount or storedDailyCount < 0
                    or storedDailyCount ~= math.floor(storedDailyCount)))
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
                    redis.call('HSET', KEYS[1], 'windowStart', windowStart, 'count', perKeyCount)
                    redis.call('PEXPIREAT', KEYS[1], windowEnd * 1000)
                end
                dailyCount = dailyCount + 1
                redis.call('HSET', KEYS[2], 'dayStart', dayStart, 'count', dailyCount)
                redis.call('PEXPIREAT', KEYS[2], dayEnd * 1000)
            end

            local windowResetAfter = math.max(1, math.ceil(windowEnd - now))
            local dailyResetAfter = math.max(1, math.ceil(dayEnd - now))
            return (allowed and '1' or '0') .. ':'
                    .. (perKeyAllowed == 1 and '1' or '0') .. ':'
                    .. (dailyAllowed == 1 and '1' or '0') .. ':'
                    .. tostring(perKeyCount) .. ':' .. tostring(windowStart) .. ':'
                    .. tostring(windowEnd) .. ':' .. tostring(windowResetAfter) .. ':'
                    .. tostring(dailyCount) .. ':' .. tostring(dayStart) .. ':'
                    .. tostring(dayEnd) .. ':' .. tostring(dailyResetAfter)
            """;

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

    public CombinedCounterSnapshot consumeWithSubscriptionQuota(
            Long apiKeyId,
            long policyVersion,
            int requestLimit,
            int windowSeconds,
            boolean perKeyEnabled,
            Long subscriptionId,
            long dailyRequestLimit) {
        String perKeyRedisKey = "apiforge:rate-limit:v1:" + apiKeyId + ":" + policyVersion;
        String dailyRedisKey = "apiforge:subscription-quota:v1:" + subscriptionId;
        String result;
        try {
            result = redisTemplate.execute(
                    COMBINED_COUNTER_SCRIPT,
                    List.of(perKeyRedisKey, dailyRedisKey),
                    Integer.toString(windowSeconds),
                    Integer.toString(requestLimit),
                    Long.toString(dailyRequestLimit),
                    perKeyEnabled ? "1" : "0");
        } catch (DataAccessException exception) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis rate-limit counter storage is unavailable", exception);
        }

        if (result == null) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned no combined rate-limit counter result");
        }
        String[] values = result.split(":", -1);
        if (values.length != 11) {
            throw new ApiKeyRateLimitStorageException(
                    "Redis returned an invalid combined rate-limit counter result");
        }

        try {
            boolean allowed = parseAllowance(values[0]);
            boolean perKeyAllowed = parseAllowance(values[1]);
            boolean dailyAllowed = parseAllowance(values[2]);
            long requestsUsed = Long.parseLong(values[3]);
            long windowStart = Long.parseLong(values[4]);
            long windowEnd = Long.parseLong(values[5]);
            long windowResetAfterSeconds = Long.parseLong(values[6]);
            long dailyRequestsUsed = Long.parseLong(values[7]);
            long dayStart = Long.parseLong(values[8]);
            long dayEnd = Long.parseLong(values[9]);
            long dailyResetAfterSeconds = Long.parseLong(values[10]);
            if (allowed != (perKeyAllowed && dailyAllowed)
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
                    allowed,
                    perKeyAllowed,
                    dailyAllowed,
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

    public record CounterSnapshot(
            boolean allowed,
            long requestsUsed,
            Instant windowStart,
            Instant windowEnd,
            long resetAfterSeconds) {
    }

    public record CombinedCounterSnapshot(
            boolean allowed,
            boolean perKeyAllowed,
            boolean dailyAllowed,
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
