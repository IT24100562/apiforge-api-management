package com.apiforge.security;

import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.dto.ApiKeyRateLimitResponse;
import com.apiforge.service.ApiKeyRateLimitService;
import com.apiforge.service.ApiKeyRateLimitStorageException;
import jakarta.persistence.PersistenceException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

public class ApiKeyRateLimitFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(ApiKeyRateLimitFilter.class);
    private static final Pattern API_CATALOG_READ_PATH =
            Pattern.compile("/api/apis(?:/[0-9]+)?");

    private final ApiKeyRateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    public ApiKeyRateLimitFilter(
            ApiKeyRateLimitService rateLimitService, ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof ApiKeyAuthenticationToken apiKeyAuthentication)
                || !authentication.isAuthenticated()
                || apiKeyAuthentication.getApiKeyId() == null
                || !isCatalogRead(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        ApiKeyRateLimitService.RateLimitDecision decision;
        try {
            decision = rateLimitService.consume(apiKeyAuthentication.getApiKeyId());
        } catch (ApiKeyRateLimitStorageException
                 | DataAccessException
                 | TransactionException
                 | PersistenceException exception) {
            logger.warn("API key rate-limit storage failed for key id {}: {}",
                    apiKeyAuthentication.getApiKeyId(),
                    exception.getClass().getSimpleName());
            writeError(
                    response,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Rate-limit enforcement is temporarily unavailable");
            return;
        }

        if (decision.enabled()) {
            long resetAfterSeconds = secondsUntilReset(decision.quota().windowEnd());
            writeRateLimitHeaders(response, decision.quota(), resetAfterSeconds);
            if (!decision.allowed()) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(resetAfterSeconds));
            }
        }
        if (!decision.allowed()) {
            writeError(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "API key rate limit exceeded");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isCatalogRead(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        String path = request.getRequestURI().substring(contextPath.length());
        return "GET".equals(request.getMethod())
                && API_CATALOG_READ_PATH.matcher(path).matches();
    }

    private void writeRateLimitHeaders(
            HttpServletResponse response,
            ApiKeyRateLimitResponse quota,
            long resetAfterSeconds) {
        response.setHeader("RateLimit-Limit", Integer.toString(quota.requestLimit()));
        response.setHeader("RateLimit-Remaining", Long.toString(quota.remainingRequests()));
        response.setHeader("RateLimit-Reset", Long.toString(resetAfterSeconds));
    }

    private long secondsUntilReset(Instant windowEnd) {
        Duration remaining = Duration.between(Instant.now(), windowEnd);
        if (remaining.isNegative() || remaining.isZero()) {
            return 1;
        }
        long seconds = remaining.getSeconds();
        return Math.max(1, remaining.getNano() == 0 ? seconds : seconds + 1);
    }

    private void writeError(
            HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        objectMapper.writeValue(response.getOutputStream(), new ApiErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                Map.of()));
    }
}
