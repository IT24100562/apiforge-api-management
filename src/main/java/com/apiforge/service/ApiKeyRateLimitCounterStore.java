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

    private static final DefaultRedisScript<String> COUNTER_SCRIPT =
            new DefaultRedisScript<>(COUNTER_SCRIPT_TEXT, String.class);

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
}
