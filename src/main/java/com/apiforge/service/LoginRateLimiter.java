package com.apiforge.service;

import com.apiforge.exception.RateLimitExceededException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginRateLimiter {

    private static final int IP_REQUEST_LIMIT = 30;
    private static final long IP_WINDOW_NANOS = Duration.ofMinutes(5).toNanos();
    private static final int IP_ACCOUNT_REQUEST_LIMIT = 10;
    private static final long IP_ACCOUNT_WINDOW_NANOS = Duration.ofMinutes(15).toNanos();
    private static final int MAX_TRACKED_KEYS_PER_LIMIT = 10_000;
    private static final long CLEANUP_INTERVAL_NANOS = Duration.ofSeconds(30).toNanos();
    private static final long NANOS_PER_SECOND = Duration.ofSeconds(1).toNanos();

    private final ConcurrentHashMap<String, RequestWindow> ipWindows = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RequestWindow> ipAccountWindows =
            new ConcurrentHashMap<>();
    private final SecretKeySpec accountHashKey;
    private long lastCleanupNanos;

    public LoginRateLimiter() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        accountHashKey = new SecretKeySpec(key, "HmacSHA256");
        lastCleanupNanos = System.nanoTime();
    }

    public synchronized void checkRequest(String clientIp, String email) {
        long now = System.nanoTime();
        cleanupIfDue(now);

        String accountKey = clientIp + "|" + hashNormalizedEmail(email);
        RequestWindow ipWindow = getActiveWindow(
                ipWindows, clientIp, IP_WINDOW_NANOS, now);
        RequestWindow ipAccountWindow = getActiveWindow(
                ipAccountWindows, accountKey, IP_ACCOUNT_WINDOW_NANOS, now);

        long capacityRetryNanos = 0;
        if (ipWindow == null && ipWindows.size() >= MAX_TRACKED_KEYS_PER_LIMIT) {
            capacityRetryNanos = Math.max(
                    capacityRetryNanos,
                    capacityRetryNanos(ipWindows, IP_WINDOW_NANOS, now));
        }
        if (ipAccountWindow == null
                && ipAccountWindows.size() >= MAX_TRACKED_KEYS_PER_LIMIT) {
            capacityRetryNanos = Math.max(
                    capacityRetryNanos,
                    capacityRetryNanos(ipAccountWindows, IP_ACCOUNT_WINDOW_NANOS, now));
        }
        if (capacityRetryNanos > 0) {
            throw new RateLimitExceededException(toRetryAfterSeconds(capacityRetryNanos));
        }

        if (ipWindow == null) {
            ipWindow = new RequestWindow();
            ipWindows.put(clientIp, ipWindow);
        }
        if (ipAccountWindow == null) {
            ipAccountWindow = new RequestWindow();
            ipAccountWindows.put(accountKey, ipAccountWindow);
        }

        boolean withinIpLimit = ipWindow.requestTimes.size() < IP_REQUEST_LIMIT;
        boolean withinIpAccountLimit =
                ipAccountWindow.requestTimes.size() < IP_ACCOUNT_REQUEST_LIMIT;

        if (withinIpLimit) {
            ipWindow.requestTimes.addLast(now);
        }
        if (withinIpAccountLimit) {
            ipAccountWindow.requestTimes.addLast(now);
        }

        if (!withinIpLimit || !withinIpAccountLimit) {
            long retryAfterNanos = 0;
            if (!withinIpLimit) {
                retryAfterNanos = Math.max(
                        retryAfterNanos,
                        nanosUntilWindowOpens(ipWindow, IP_WINDOW_NANOS, now));
            }
            if (!withinIpAccountLimit) {
                retryAfterNanos = Math.max(
                        retryAfterNanos,
                        nanosUntilWindowOpens(
                                ipAccountWindow, IP_ACCOUNT_WINDOW_NANOS, now));
            }
            throw new RateLimitExceededException(toRetryAfterSeconds(retryAfterNanos));
        }
    }

    private void cleanupIfDue(long now) {
        if (now - lastCleanupNanos < CLEANUP_INTERVAL_NANOS) {
            return;
        }

        removeExpiredWindows(ipWindows, IP_WINDOW_NANOS, now);
        removeExpiredWindows(ipAccountWindows, IP_ACCOUNT_WINDOW_NANOS, now);
        lastCleanupNanos = now;
    }

    private RequestWindow getActiveWindow(
            ConcurrentHashMap<String, RequestWindow> windows,
            String key,
            long windowNanos,
            long now) {
        RequestWindow window = windows.get(key);
        if (window != null && window.removeExpiredRequests(windowNanos, now)) {
            windows.remove(key, window);
            return null;
        }
        return window;
    }

    private void removeExpiredWindows(
            ConcurrentHashMap<String, RequestWindow> windows,
            long windowNanos,
            long now) {
        for (Map.Entry<String, RequestWindow> entry : windows.entrySet()) {
            if (entry.getValue().removeExpiredRequests(windowNanos, now)) {
                windows.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private long capacityRetryNanos(
            ConcurrentHashMap<String, RequestWindow> windows,
            long windowNanos,
            long now) {
        long earliestExpiryNanos = Long.MAX_VALUE;
        for (RequestWindow window : windows.values()) {
            Long oldestRequest = window.requestTimes.peekFirst();
            if (oldestRequest != null) {
                earliestExpiryNanos = Math.min(
                        earliestExpiryNanos,
                        Math.max(0, windowNanos - (now - oldestRequest)));
            }
        }

        long untilCleanupNanos = Math.max(
                0, CLEANUP_INTERVAL_NANOS - (now - lastCleanupNanos));
        return Math.max(
                untilCleanupNanos,
                earliestExpiryNanos == Long.MAX_VALUE ? 0 : earliestExpiryNanos);
    }

    private long nanosUntilWindowOpens(
            RequestWindow window, long windowNanos, long now) {
        Long oldestRequest = window.requestTimes.peekFirst();
        return oldestRequest == null
                ? 0
                : Math.max(0, windowNanos - (now - oldestRequest));
    }

    private long toRetryAfterSeconds(long retryAfterNanos) {
        return Math.max(1, (retryAfterNanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    private String hashNormalizedEmail(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(accountHashKey);
            byte[] digest = mac.doFinal(normalizedEmail.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to hash login account identifier", exception);
        }
    }

    private static final class RequestWindow {
        private final ArrayDeque<Long> requestTimes = new ArrayDeque<>();

        private boolean removeExpiredRequests(long windowNanos, long now) {
            while (!requestTimes.isEmpty()
                    && now - requestTimes.peekFirst() >= windowNanos) {
                requestTimes.removeFirst();
            }
            return requestTimes.isEmpty();
        }
    }
}
