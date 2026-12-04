package com.apiforge.security;

import com.apiforge.config.ApiApplicationReadiness;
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
import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

public class ApiKeyRateLimitFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(ApiKeyRateLimitFilter.class);
    private static final Pattern API_CATALOG_READ_PATH =
            Pattern.compile("/api/apis(?:/[0-9]+)?");
    private static final Pattern API_DETAIL_READ_PATH =
            Pattern.compile("/api/apis/([0-9]+)");

    private final ApiKeyRateLimitService rateLimitService;
    private final ObjectMapper objectMapper;
    private final ApiApplicationReadiness readiness;

    public ApiKeyRateLimitFilter(
            ApiKeyRateLimitService rateLimitService,
            ObjectMapper objectMapper,
            ApiApplicationReadiness readiness) {
        this.rateLimitService = rateLimitService;
        this.objectMapper = objectMapper;
        this.readiness = readiness;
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

        if (!readiness.isReady()) {
            writeError(
                    response,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Rate-limit enforcement is temporarily unavailable");
            return;
        }

        ApiKeyRateLimitService.RateLimitDecision decision;
        Long apiId = apiIdForDetailRead(request);
        try {
            if (apiKeyAuthentication.getOwnerId() == null) {
                throw new ApiKeyRateLimitStorageException(
                        "API key owner is unavailable for rate-limit enforcement");
            }
            if (apiId == null) {
                decision = rateLimitService.consume(
                        apiKeyAuthentication.getApiKeyId(),
                        apiKeyAuthentication.getOwnerId(),
                        apiKeyAuthentication.getRateLimitPolicyVersion());
            } else {
                decision = rateLimitService.consumeForApi(
                        apiKeyAuthentication.getApiKeyId(),
                        apiKeyAuthentication.getOwnerId(),
                        apiId,
                        apiKeyAuthentication.getRateLimitPolicyVersion());
            }
        } catch (ApiKeyRateLimitStorageException
                 | DataAccessException
                 | TransactionException
                 | PersistenceException exception) {
            logger.warn("API key rate-limit storage failed: {}",
                    exception.getClass().getSimpleName());
            writeError(
                    response,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Rate-limit enforcement is temporarily unavailable");
            return;
        }

        if (decision.enabled()) {
            long resetAfterSeconds = decision.quota().resetAfterSeconds();
            writeRateLimitHeaders(response, decision.quota(), resetAfterSeconds);
        }
        if (decision.subscriptionQuota() != null) {
            writeSubscriptionRateLimitHeaders(response, decision.subscriptionQuota());
        }
        if (!decision.allowed()) {
            long retryAfterSeconds = 0;
            if (decision.perKeyLimitExceeded()) {
                retryAfterSeconds = decision.quota().resetAfterSeconds();
            }
            if (decision.subscriptionLimitExceeded()) {
                retryAfterSeconds = Math.max(
                        retryAfterSeconds,
                        decision.subscriptionQuota().resetAfterSeconds());
            }
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds));
            String message = decision.perKeyLimitExceeded()
                    ? decision.subscriptionLimitExceeded()
                            ? "API key rate limit and API subscription daily quota exceeded"
                            : "API key rate limit exceeded"
                    : "API subscription daily quota exceeded";
            writeError(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    message);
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

    private Long apiIdForDetailRead(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        String path = request.getRequestURI().substring(contextPath.length());
        var matcher = API_DETAIL_READ_PATH.matcher(path);
        if (!"GET".equals(request.getMethod()) || !matcher.matches()) {
            return null;
        }
        try {
            return Long.valueOf(matcher.group(1));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void writeRateLimitHeaders(
            HttpServletResponse response,
            ApiKeyRateLimitResponse quota,
            long resetAfterSeconds) {
        response.setHeader("RateLimit-Limit", Integer.toString(quota.requestLimit()));
        response.setHeader("RateLimit-Remaining", Long.toString(quota.remainingRequests()));
        response.setHeader("RateLimit-Reset", Long.toString(resetAfterSeconds));
    }

    private void writeSubscriptionRateLimitHeaders(
            HttpServletResponse response,
            ApiKeyRateLimitService.SubscriptionQuota quota) {
        response.setHeader(
                "Subscription-RateLimit-Limit", Long.toString(quota.requestLimit()));
        response.setHeader(
                "Subscription-RateLimit-Remaining", Long.toString(quota.remainingRequests()));
        response.setHeader(
                "Subscription-RateLimit-Reset", Long.toString(quota.resetAfterSeconds()));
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
